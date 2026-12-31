"""Account-side quota primitives. Not a public HTTP API or payment service.
Call only after authenticating the account and validating its paid plan.
Device type must come from the trusted registration workflow, not a price claim.
"""
import sqlite3

PLANS = {2: (299, 1), 3: (404, 1), 4: (508, 2), 5: (658, 3)}

RU_PLANS = {2: 14900, 3: 20100, 4: 25300, 5: 32800}  # kopecks, fixed RUB

def price_minor(slots, currency, months=1):
    if slots not in PLANS or currency not in ("CAD", "RUB") or months not in (1, 12):
        raise ValueError("Invalid price selection")
    monthly = RU_PLANS[slots] if currency == "RUB" else PLANS[slots][0]
    if months == 1:
        return monthly
    quantum = 100 if currency == "RUB" else 1
    return ((monthly * 12 * 85 + 50 * quantum) // (100 * quantum)) * quantum

def initialize(db):
    db.execute("""CREATE TABLE IF NOT EXISTS device (
        account TEXT NOT NULL, device_id TEXT NOT NULL,
        kind TEXT NOT NULL CHECK(kind IN ('mobile','tv')),
        PRIMARY KEY(account, device_id))""")
    db.commit()

def register(db, account, device_id, kind, paid_slots):
    """Atomic quota check; returns whether registration is accepted.
    The caller must provision unique peer IP/key only after acceptance.
    """
    if paid_slots not in PLANS or kind not in ('mobile', 'tv') or not account or not device_id:
        raise ValueError("Invalid entitlement or device")
    db.execute("BEGIN IMMEDIATE")
    try:
        existing = db.execute("SELECT kind FROM device WHERE account=? AND device_id=?",
                              (account, device_id)).fetchone()
        total, mobile = db.execute(
            "SELECT count(*), coalesce(sum(kind='mobile'),0) FROM device WHERE account=?",
            (account,)).fetchone()
        if existing:
            accepted = existing[0] == kind and total <= paid_slots and mobile <= PLANS[paid_slots][1]
        else:
            accepted = total < paid_slots and mobile + (kind == 'mobile') <= PLANS[paid_slots][1]
            if accepted:
                db.execute("INSERT INTO device VALUES (?,?,?)", (account, device_id, kind))
        db.commit()
        return accepted
    except Exception:
        db.rollback()
        raise

def list_devices(db, account):
    return db.execute("SELECT device_id, kind FROM device WHERE account=? ORDER BY device_id",
                      (account,)).fetchall()

def remove_after_peer_revocation(db, account, device_id):
    """Caller must successfully revoke the WireGuard peer before releasing its slot."""
    with db:
        return bool(db.execute("DELETE FROM device WHERE account=? AND device_id=?",
                               (account, device_id)).rowcount)

