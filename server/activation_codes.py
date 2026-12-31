"""One-time six-character pairing codes. Internal storage primitive, NOT a public API.

The caller must authenticate and authorize administrators/accounts, rate-limit
requests and use HTTPS. A code is a lookup handle, NEVER account authentication.
No WireGuard private key, command execution or automatic peer provisioning here.
"""
import base64
import binascii
import re
import secrets
import sqlite3
import time

ALPHABET = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ"
TTL = 600
MAX_PENDING = 1000

def initialize(db):
    db.execute("""CREATE TABLE IF NOT EXISTS pairing (
        code TEXT PRIMARY KEY, public_key TEXT NOT NULL UNIQUE,
        expires INTEGER NOT NULL
    )""")
    db.commit()

def _validate_key(key):
    if not isinstance(key, str) or not re.fullmatch(r"[A-Za-z0-9+/]{43}=", key):
        raise ValueError("Invalid WireGuard public key")
    try:
        raw = base64.b64decode(key, validate=True)
    except (ValueError, binascii.Error) as e:
        raise ValueError("Invalid WireGuard public key") from e
    if len(raw) != 32 or not any(raw) or base64.b64encode(raw).decode() != key:
        raise ValueError("Invalid WireGuard public key")

def issue(db, public_key, now=None):
    """Call only from the rate-limited enrollment route; return code and expiry."""
    _validate_key(public_key)
    now = int(time.time()) if now is None else int(now)
    db.execute("BEGIN IMMEDIATE")
    try:
        db.execute("DELETE FROM pairing WHERE expires <= ?", (now,))
        existing = db.execute("SELECT code, expires FROM pairing WHERE public_key=?", (public_key,)).fetchone()
        if existing:
            db.commit()
            return existing
        count = db.execute("SELECT count(*) FROM pairing").fetchone()[0]
        if count >= MAX_PENDING:
            raise RuntimeError("Pairing capacity reached")
        for _ in range(32):
            code = "".join(secrets.choice(ALPHABET) for _ in range(6))
            try:
                db.execute("INSERT INTO pairing VALUES (?,?,?)", (code, public_key, now + TTL))
                db.commit()
                return code, now + TTL
            except sqlite3.IntegrityError:
                continue
        raise RuntimeError("Pairing code allocation failed")
    except Exception:
        db.rollback()
        raise

def consume_for_authorized_admin(db, code, now=None):
    """Atomically return public key once. Caller MUST verify administrator/account,
    entitlement and explicit user intent BEFORE calling; perform no network actions here.
    If provisioning fails, device must request a fresh code.
    """
    if not isinstance(code, str) or len(code) != 6 or any(c not in ALPHABET for c in code):
        return None
    now = int(time.time()) if now is None else int(now)
    db.execute("BEGIN IMMEDIATE")
    try:
        row = db.execute("SELECT public_key FROM pairing WHERE code=? AND expires>?", (code, now)).fetchone()
        if row:
            db.execute("DELETE FROM pairing WHERE code=?", (code,))
        db.commit()
        return row[0] if row else None
    except Exception:
        db.rollback()
        raise
