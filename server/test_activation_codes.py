import base64
import sqlite3
import unittest
from activation_codes import initialize, issue, consume_for_authorized_admin, ALPHABET, TTL

class ActivationCodes(unittest.TestCase):
    def setUp(self):
        self.db = sqlite3.connect(":memory:")
        initialize(self.db)
        self.key = base64.b64encode(bytes(range(1, 33))).decode()
    def tearDown(self):
        self.db.close()
    def test_six_chars_and_one_time(self):
        code, expiry = issue(self.db, self.key, 100)
        self.assertEqual(len(code), 6)
        self.assertTrue(all(c in ALPHABET for c in code))
        self.assertEqual(expiry, 100 + TTL)
        self.assertEqual(issue(self.db, self.key, 101), (code, expiry))
        self.assertEqual(consume_for_authorized_admin(self.db, code, 102), self.key)
        self.assertIsNone(consume_for_authorized_admin(self.db, code, 102))
    def test_expiry(self):
        code, expiry = issue(self.db, self.key, 100)
        self.assertIsNone(consume_for_authorized_admin(self.db, code, expiry))
        self.assertEqual(issue(self.db, self.key, expiry)[1], expiry + TTL)
    def test_invalid_key(self):
        with self.assertRaises(ValueError):
            issue(self.db, "ABC123", 100)
    def test_bad_code(self):
        self.assertIsNone(consume_for_authorized_admin(self.db, "ABC!", 100))
