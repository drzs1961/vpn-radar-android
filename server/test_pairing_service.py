import base64
import http.client
import json
import sqlite3
import tempfile
import threading
import unittest
from activation_codes import consume_for_authorized_admin
from pairing_service import make_server

class PairingServiceTest(unittest.TestCase):
    def test_issue_over_loopback_and_local_claim(self):
        with tempfile.TemporaryDirectory() as d:
            db_path = d + "/pair.db"
            with make_server(db_path, 0) as server:
                thread = threading.Thread(target=server.serve_forever, daemon=True)
                thread.start()
                try:
                    key = base64.b64encode(bytes(range(1,33))).decode()
                    conn = http.client.HTTPConnection("127.0.0.1", server.server_port, timeout=3)
                    conn.request("POST", "/v1/pair", json.dumps({"public_key":key}), {"Content-Type":"application/json"})
                    r = conn.getresponse()
                    self.assertEqual(r.status, 200)
                    body = json.loads(r.read())
                    self.assertEqual(len(body["code"]), 6)
                    conn.close()
                    with sqlite3.connect(db_path) as db:
                        self.assertEqual(consume_for_authorized_admin(db, body["code"]), key)
                        self.assertIsNone(consume_for_authorized_admin(db, body["code"]))
                    conn = http.client.HTTPConnection("127.0.0.1", server.server_port, timeout=3)
                    conn.request("POST", "/admin/claim", "{}")
                    r = conn.getresponse()
                    self.assertEqual(r.status, 404)
                    r.read()
                    conn.close()
                finally:
                    server.shutdown()
                    thread.join(3)
