"""Test-only enrollment store. Device-held token authorizes status, never a short code.
Administrator grants and approval run locally; no public admin/payment endpoints.
Persist intent before touching WireGuard, reconcile independently of HTTP.
"""
import hashlib
import ipaddress
import re
import secrets
import sqlite3
import time
from contextlib import contextmanager, closing
from activation_codes import ALPHABET, TTL, _validate_key
from device_policy import PLANS

TOKEN_RE = re.compile(r"[A-Za-z0-9_-]{43}")
ACCOUNT_RE = re.compile(r"[A-Za-z0-9_.-]{1,64}")
MAX_PENDING = 1000

def connect(path):
    db = sqlite3.connect(path, timeout=10)
    db.row_factory = sqlite3.Row
    db.execute("PRAGMA foreign_keys=ON")
    return db

def initialize(db):
    db.executescript("""
    CREATE TABLE IF NOT EXISTS grants (
      account TEXT PRIMARY KEY, slots INTEGER NOT NULL, expires INTEGER NOT NULL);
    CREATE TABLE IF NOT EXISTS enrollments (
      token_hash TEXT PRIMARY KEY, public_key TEXT NOT NULL, kind TEXT NOT NULL,
      code TEXT UNIQUE, code_expires INTEGER NOT NULL, state TEXT NOT NULL,
      account TEXT REFERENCES grants(account), ip4 TEXT, ip6 TEXT);
    CREATE UNIQUE INDEX IF NOT EXISTS live_public_key ON enrollments(public_key)
      WHERE state IN ('waiting','provisioning','active','revoking');
    CREATE UNIQUE INDEX IF NOT EXISTS live_ip4 ON enrollments(ip4)
      WHERE state IN ('provisioning','active','revoking');
    CREATE UNIQUE INDEX IF NOT EXISTS live_ip6 ON enrollments(ip6)
      WHERE state IN ('provisioning','active','revoking');
    """)

@contextmanager
def transaction(db):
    db.execute("BEGIN IMMEDIATE")
    try:
        yield
        db.commit()
    except Exception:
        db.rollback()
        raise

def token_hash(token):
    if not isinstance(token, str) or not TOKEN_RE.fullmatch(token):
        raise ValueError("Invalid token")
    return hashlib.sha256(token.encode("ascii")).hexdigest()

def cleanup(db, now):
    db.execute("UPDATE enrollments SET state='expired', code=NULL WHERE state='waiting' AND code_expires<=?", (now,))
    db.execute("UPDATE enrollments SET state='revoking' WHERE state IN ('active','provisioning') AND account IN (SELECT account FROM grants WHERE expires<=?)", (now,))

def request(db, key, kind, token, now):
    _validate_key(key)
    digest = token_hash(token)
    if kind not in ("tv", "mobile"):
        raise ValueError("Invalid device kind")
    with transaction(db):
        cleanup(db, now)
        old = db.execute("SELECT * FROM enrollments WHERE token_hash=?", (digest,)).fetchone()
        if old:
            if old["public_key"] != key or old["kind"] != kind:
                raise ValueError("Token conflict")
            return public_status(db, old, now)
        if db.execute("SELECT 1 FROM enrollments WHERE public_key=? AND state IN ('waiting','provisioning','active','revoking')", (key,)).fetchone():
            raise ValueError("Device already enrolled or pending")
        if db.execute("SELECT count(*) FROM enrollments WHERE state='waiting'").fetchone()[0] >= MAX_PENDING:
            raise ValueError("Enrollment capacity")
        for _ in range(32):
            code = "".join(secrets.choice(ALPHABET) for _ in range(6))
            if not db.execute("SELECT 1 FROM enrollments WHERE code=?", (code,)).fetchone():
                db.execute("INSERT INTO enrollments(token_hash,public_key,kind,code,code_expires,state) VALUES(?,?,?,?,?,'waiting')", (digest,key,kind,code,now+TTL))
                return {"state":"waiting","code":code,"expires":now+TTL}
        raise RuntimeError("Code allocation failed")

def public_status(db, row, now):
    state = row["state"]
    if state == "waiting":
        if row["code_expires"] <= now:
            return {"state":"expired"}
        return {"state":state,"code":row["code"],"expires":row["code_expires"]}
    if state == "active":
        grant = db.execute("SELECT expires FROM grants WHERE account=?", (row["account"],)).fetchone()
        if not grant or grant[0] <= now:
            return {"state":"revoking"}
        return {"state":state,"addresses":[row["ip4"],row["ip6"]],"entitlement_expires":grant[0]}
    return {"state":state}

def status(db, token, now):
    row = db.execute("SELECT * FROM enrollments WHERE token_hash=?", (token_hash(token),)).fetchone()
    return public_status(db,row,now) if row else {"state":"unknown"}

def grant(db, account, slots, expires, now):
    if not ACCOUNT_RE.fullmatch(account) or slots not in PLANS or expires <= now:
        raise ValueError("Invalid grant")
    with transaction(db):
        cleanup(db, now)
        rows = db.execute("SELECT kind FROM enrollments WHERE account=? AND state IN ('active','provisioning','revoking')",(account,)).fetchall()
        if len(rows)>slots or sum(r[0]=="mobile" for r in rows)>PLANS[slots][1]:
            raise ValueError("Revoke excess devices before reducing plan")
        db.execute("INSERT INTO grants VALUES(?,?,?) ON CONFLICT(account) DO UPDATE SET slots=excluded.slots,expires=excluded.expires",(account,slots,expires))

def approve(db, account, code, now, occupied=(), expected_kind=None):
    if len(code)!=6 or any(c not in ALPHABET for c in code):
        raise ValueError("Invalid code")
    networks = [ipaddress.ip_network(x) for x in occupied]
    with transaction(db):
        cleanup(db,now)
        g=db.execute("SELECT * FROM grants WHERE account=? AND expires>?",(account,now)).fetchone()
        r=db.execute("SELECT * FROM enrollments WHERE code=? AND state='waiting' AND code_expires>?",(code,now)).fetchone()
        if not g or not r:
            raise ValueError("No current grant or code")
        if expected_kind is not None and r["kind"] != expected_kind:
            raise ValueError("Device kind not confirmed")
        rows=db.execute("SELECT * FROM enrollments WHERE state IN ('active','provisioning','revoking')").fetchall()
        owned=[x for x in rows if x["account"]==account]
        if len(owned)>=g["slots"] or sum(x["kind"]=="mobile" for x in owned)+(r["kind"]=="mobile")>PLANS[g["slots"]][1]:
            raise ValueError("Device quota reached")
        used={x[k] for x in rows for k in ("ip4","ip6")}
        for i in range(2,255):
            ip4=f"10.78.0.{i}/32"; ip6=f"fd77:78::{i:x}/128"
            if ip4 in used or ip6 in used or any(ipaddress.ip_network(a).overlaps(n) for a in (ip4,ip6) for n in networks):
                continue
            db.execute("UPDATE enrollments SET account=?,code=NULL,state='provisioning',ip4=?,ip6=? WHERE token_hash=?",(account,ip4,ip6,r["token_hash"]))
            return r["public_key"]
        raise ValueError("Address pool exhausted")

def revoke(db, account, key):
    with transaction(db):
        if not db.execute("UPDATE enrollments SET state='revoking' WHERE account=? AND public_key=? AND state IN ('active','provisioning')",(account,key)).rowcount:
            raise ValueError("Device not found")

def reconcile(db, adapter, now):
    # A committed provisioning/revocation intent survives process death.
    with transaction(db):
        cleanup(db, now)
    rows=db.execute("SELECT token_hash FROM enrollments WHERE state IN ('provisioning','active','revoking') ORDER BY state='revoking' DESC").fetchall()
    for ref in rows:
        with transaction(db):
            row=db.execute("SELECT * FROM enrollments WHERE token_hash=?",(ref[0],)).fetchone()
            if row["state"] not in ('provisioning','active','revoking'):
                continue
            addresses={row["ip4"],row["ip6"]}
            key=row["public_key"]
            if row["state"]=="revoking":
                adapter.remove(key, addresses)
                db.execute("UPDATE enrollments SET state='revoked' WHERE token_hash=?",(ref[0],))
            else:
                adapter.ensure(key, addresses)
                db.execute("UPDATE enrollments SET state='active' WHERE token_hash=?",(ref[0],))
