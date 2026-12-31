"""Loopback-only prototype for pairing issuance; no public admin or provisioning route.
Run behind an authenticated/abuse-limited TLS reverse proxy, after security review.
This service does not grant VPN access. Do not expose port 8765 publicly.
"""
import argparse
import collections
import http.server
import json
import os
import sqlite3
import time
from activation_codes import initialize, issue, consume_for_authorized_admin

class PairingHandler(http.server.BaseHTTPRequestHandler):
    def setup(self):
        super().setup()
        self.connection.settimeout(5)
    def log_message(self, fmt, *args):
        pass  # do not log key or code
    def reply(self, status, value):
        data = json.dumps(value).encode("utf-8")
        self.send_response(status)
        self.send_header("Content-Type", "application/json")
        self.send_header("Cache-Control", "no-store")
        self.send_header("Content-Length", str(len(data)))
        self.end_headers()
        self.wfile.write(data)
    def do_POST(self):
        if self.path != "/v1/pair":
            return self.reply(404, {"error":"not found"})
        now = time.monotonic()
        requests = self.server.requests
        while requests and now - requests[0] >= 60:
            requests.popleft()
        if len(requests) >= 30:
            return self.reply(429, {"error":"try later"})
        requests.append(now)
        try:
            if self.headers.get("Transfer-Encoding"):
                return self.reply(400, {"error":"invalid request"})
            size = int(self.headers.get("Content-Length", "0"))
            if not 1 <= size <= 512 or self.headers.get_content_type() != "application/json":
                return self.reply(400, {"error":"invalid request"})
            data = json.loads(self.rfile.read(size))
            if not isinstance(data, dict) or set(data) != {"public_key"}:
                return self.reply(400, {"error":"invalid request"})
            with sqlite3.connect(self.server.database) as db:
                code, expiry = issue(db, data["public_key"])
            return self.reply(200, {"code":code, "expires":expiry})
        except (ValueError, TypeError, RuntimeError, sqlite3.Error):
            return self.reply(400, {"error":"request rejected"})
    def do_GET(self):
        return self.reply(404, {"error":"not found"})

def make_server(database, port=8765):
    with sqlite3.connect(database) as db:
        initialize(db)
    server = http.server.HTTPServer(("127.0.0.1", port), PairingHandler)
    server.database = database
    server.requests = collections.deque()
    return server

def main():
    parser = argparse.ArgumentParser(description="Loopback pairing prototype (not VPN provisioning)")
    parser.add_argument("--db", required=True, help="private local SQLite file")
    sub = parser.add_subparsers(dest="action", required=True)
    serve = sub.add_parser("serve")
    serve.add_argument("--port", type=int, default=8765)
    claim = sub.add_parser("claim", help="local trusted administrator only; consumes code, prints public key")
    claim.add_argument("code")
    args = parser.parse_args()
    os.umask(0o077)
    if args.action == "serve":
        with make_server(args.db, args.port) as httpd:
            httpd.serve_forever()
    else:
        with sqlite3.connect(args.db) as db:
            initialize(db)
            key = consume_for_authorized_admin(db, args.code)
        if key is None:
            parser.exit(1, "Code missing or expired\n")
        print(key)  # public key only; does not register peer

if __name__ == "__main__":
    main()
