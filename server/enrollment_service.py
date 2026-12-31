"""Loopback HTTP test service and local trusted admin CLI.
Use TLS reverse proxy, no public administrative endpoint. Never run HTTP as root.
"""
import argparse
import collections
from contextlib import closing
import http.server
import json
import os
import time
import sqlite3
import enrollment as e
from wireguard_test_adapter import TestWireGuard

class Handler(http.server.BaseHTTPRequestHandler):
    def setup(self):
        super().setup()
        self.connection.settimeout(4)
    def log_message(self, *args):
        pass
    def reply(self, status, value):
        body=json.dumps(value).encode()
        self.send_response(status)
        self.send_header("Content-Type","application/json")
        self.send_header("Cache-Control","no-store")
        self.send_header("Content-Length",str(len(body)))
        self.end_headers()
        self.wfile.write(body)
    def do_GET(self):
        self.reply(404,{"error":"not found"})
    def do_POST(self):
        if self.path not in ("/v2/enroll","/v2/status"):
            return self.reply(404,{"error":"not found"})
        now=time.monotonic()
        q=self.server.requests[self.path]
        while q and now-q[0]>=60:
            q.popleft()
        if len(q)>=120:
            return self.reply(429,{"error":"try later"})
        q.append(now)
        try:
            if self.headers.get("Transfer-Encoding") or self.headers.get_content_type()!="application/json":
                raise ValueError()
            size=int(self.headers.get("Content-Length","0"))
            if not 0<size<=1024:
                raise ValueError()
            data=json.loads(self.rfile.read(size))
            if not isinstance(data,dict):
                raise ValueError()
            with closing(e.connect(self.server.database)) as db:
                if self.path=="/v2/enroll" and set(data)=={"public_key","kind","token"}:
                    result=e.request(db,data["public_key"],data["kind"],data["token"],int(time.time()))
                elif self.path=="/v2/status" and set(data)=={"token"}:
                    result=e.status(db,data["token"],int(time.time()))
                else:
                    raise ValueError()
            if result["state"]=="active":
                result.update(self.server.profile)
            return self.reply(200,result)
        except (ValueError,TypeError,sqlite3.Error,RuntimeError,TimeoutError):
            return self.reply(400,{"error":"request rejected"})

def make_server(database, server_key, endpoint, port=8766):
    from activation_codes import _validate_key
    _validate_key(server_key)
    import re
    match=re.fullmatch(r"[a-zA-Z0-9.-]+:([0-9]{1,5})",endpoint)
    if not match or not 1<=int(match[1])<=65535:
        raise ValueError("Invalid test endpoint")
    with closing(e.connect(database)) as db:
        e.initialize(db)
    server=http.server.HTTPServer(("127.0.0.1",port),Handler)
    server.database=database
    server.requests={path:collections.deque() for path in ("/v2/enroll","/v2/status")}
    server.profile={"server_public_key":server_key,"endpoint":endpoint,"dns":["1.1.1.1"],"allowed_ips":["0.0.0.0/0","::/0"]}
    return server

def main():
    os.umask(0o077)
    parser=argparse.ArgumentParser()
    parser.add_argument("--db",required=True)
    sub=parser.add_subparsers(dest="action",required=True)
    p=sub.add_parser("serve"); p.add_argument("--server-key",required=True); p.add_argument("--endpoint",required=True); p.add_argument("--port",type=int,default=8766)
    p=sub.add_parser("grant"); p.add_argument("account"); p.add_argument("slots",type=int); p.add_argument("expires",type=int)
    p=sub.add_parser("approve"); p.add_argument("account"); p.add_argument("code"); p.add_argument("--server-key",required=True); p.add_argument("--kind", choices=("tv","mobile"),required=True)
    p=sub.add_parser("revoke"); p.add_argument("account"); p.add_argument("public_key")
    p=sub.add_parser("reconcile"); p.add_argument("--server-key",required=True)
    p=sub.add_parser("list"); p.add_argument("account")
    args=parser.parse_args()
    if args.action=="serve":
        if os.geteuid()==0:
            parser.exit(1,"HTTP service must not run as root\n")
        with make_server(args.db,args.server_key,args.endpoint,args.port) as httpd:
            httpd.serve_forever()
        return
    now=int(time.time())
    with closing(e.connect(args.db)) as db:
        e.initialize(db)
        if args.action=="grant":
            e.grant(db,args.account,args.slots,args.expires,now)
        elif args.action=="approve":
            adapter=TestWireGuard(args.server_key)
            peers=adapter.peers()
            e.approve(db,args.account,args.code,now,[ip for ips in peers.values() for ip in ips],expected_kind=args.kind)
            print("Approved; reconciliation required before device receives profile")
        elif args.action=="revoke":
            e.revoke(db,args.account,args.public_key)
        elif args.action=="reconcile":
            e.reconcile(db,TestWireGuard(args.server_key),now)
        elif args.action=="list":
            for row in db.execute("SELECT public_key,kind,state,ip4,ip6 FROM enrollments WHERE account=?",(args.account,)):
                print(json.dumps(dict(row)))
if __name__=="__main__":
    main()
