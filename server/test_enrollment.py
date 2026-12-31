import base64
import secrets
import sqlite3
import unittest
import enrollment as e
from wireguard_test_adapter import TestWireGuard

def key(n): return base64.b64encode(bytes([n])*32).decode()
class Fake:
    def __init__(self): self.peers={}; self.fail=False
    def ensure(self,key,addresses):
        if self.fail: raise RuntimeError("simulated failure")
        if key in self.peers and self.peers[key]!=addresses: raise RuntimeError()
        self.peers[key]=addresses
    def remove(self,key,addresses):
        if self.fail: raise RuntimeError("simulated failure")
        if key in self.peers and self.peers[key]!=addresses: raise RuntimeError()
        self.peers.pop(key,None)

class TestEnrollment(unittest.TestCase):
    def setUp(self):
        self.db=e.connect(":memory:"); e.initialize(self.db)
        self.adapter=Fake()
        self.t=100
        e.grant(self.db,"test",2,1000,self.t)
    def tearDown(self): self.db.close()
    def enroll(self,n,kind="tv"):
        token=secrets.token_urlsafe(32)
        r=e.request(self.db,key(n),kind,token,self.t)
        return token,r["code"]
    def test_end_to_end_and_revocation(self):
        token,code=self.enroll(1)
        self.assertEqual(len(code),6)
        self.assertEqual(e.status(self.db,secrets.token_urlsafe(32),100)["state"],"unknown")
        self.assertEqual(e.request(self.db,key(1),"tv",token,100)["code"],code)
        e.approve(self.db,"test",code,101,["10.78.0.2/32"])
        self.assertEqual(e.status(self.db,token,101)["state"],"provisioning")
        with self.assertRaises(ValueError): e.approve(self.db,"test",code,101)
        self.adapter.fail=True
        with self.assertRaises(RuntimeError): e.reconcile(self.db,self.adapter,102)
        self.assertEqual(e.status(self.db,token,102)["state"],"provisioning")
        self.adapter.fail=False
        e.reconcile(self.db,self.adapter,103)
        self.assertEqual(e.status(self.db,token,103)["addresses"],["10.78.0.3/32","fd77:78::3/128"])
        e.reconcile(self.db,self.adapter,104)
        self.assertEqual(len(self.adapter.peers),1)
        e.revoke(self.db,"test",key(1))
        self.adapter.fail=True
        with self.assertRaises(RuntimeError): e.reconcile(self.db,self.adapter,105)
        self.assertEqual(e.status(self.db,token,105)["state"],"revoking")
        self.adapter.fail=False
        e.reconcile(self.db,self.adapter,106)
        self.assertEqual(e.status(self.db,token,106)["state"],"revoked")
        self.assertEqual(self.adapter.peers,{})
    def test_quota_and_expiry(self):
        t,c=self.enroll(1,"mobile"); e.approve(self.db,"test",c,101)
        _,c=self.enroll(2,"mobile")
        with self.assertRaises(ValueError): e.approve(self.db,"test",c,101)
        t2,c=self.enroll(3); e.approve(self.db,"test",c,101)
        _,c=self.enroll(4)
        with self.assertRaises(ValueError): e.approve(self.db,"test",c,101)
        e.reconcile(self.db,self.adapter,102)
        self.assertNotEqual(e.status(self.db,t,102)["addresses"],e.status(self.db,t2,102)["addresses"])
        self.assertEqual(e.status(self.db,t,1000)["state"],"revoking")
        e.reconcile(self.db,self.adapter,1000)
        self.assertFalse(self.adapter.peers)
    def test_expired_code_and_missing_grant(self):
        t,c=self.enroll(1)
        with self.assertRaises(ValueError): e.approve(self.db,"missing",c,101)
        with self.assertRaises(ValueError): e.approve(self.db,"test",c,700)
        self.assertEqual(e.status(self.db,t,700)["state"],"expired")
    def test_reject_token_conflict(self):
        t,c=self.enroll(1)
        with self.assertRaises(ValueError): e.request(self.db,key(2),"tv",t,101)
        with self.assertRaises(ValueError): e.request(self.db,key(1),"tv",secrets.token_urlsafe(32),101)

class TestHttp(unittest.TestCase):
    def test_api_round_trip(self):
        import http.client, json, tempfile, threading, time
        from enrollment_service import make_server
        with tempfile.TemporaryDirectory() as d:
            path=d+"/test.db"
            with make_server(path,key(9),"test.example:51821",0) as server:
                thread=threading.Thread(target=server.serve_forever,daemon=True); thread.start()
                def post(route,data):
                    conn=http.client.HTTPConnection("127.0.0.1",server.server_port,timeout=3)
                    try:
                        conn.request("POST",route,json.dumps(data),{"Content-Type":"application/json"})
                        response=conn.getresponse(); return response.status,json.loads(response.read())
                    finally: conn.close()
                try:
                    token=secrets.token_urlsafe(32)
                    payload={"public_key":key(1),"kind":"tv","token":token}
                    status,body=post("/v2/enroll",payload)
                    self.assertEqual(status,200)
                    self.assertEqual(body["state"],"waiting")
                    self.assertEqual(post("/admin/approve",{})[0],404)
                    self.assertEqual(post("/v2/status",{"token":body["code"]})[0],400)
                    with e.connect(path) as db:
                        now=int(time.time())
                        e.grant(db,"test",2,now+600,now)
                        with self.assertRaises(ValueError):
                            e.approve(db,"test",body["code"],now,expected_kind="mobile")
                        e.approve(db,"test",body["code"],now,expected_kind="tv")
                        e.reconcile(db,Fake(),now)
                    status,body=post("/v2/enroll",payload)
                    self.assertEqual(status,200)
                    self.assertEqual(body["state"],"active")
                    self.assertEqual(body["endpoint"],"test.example:51821")
                    self.assertEqual(body["addresses"],["10.78.0.2/32","fd77:78::2/128"])
                    self.assertNotIn("token",body)
                finally:
                    server.shutdown(); thread.join(3)

class TestAdapter(unittest.TestCase):
    def test_conflicts_never_write(self):
        from unittest.mock import patch
        a=TestWireGuard(key(9))
        with patch.object(a,"peers",return_value={key(1):{"10.78.0.2/32"}}), patch.object(a,"run") as run:
            with self.assertRaises(RuntimeError): a.ensure(key(2),{"10.78.0.2/32"})
            with self.assertRaises(RuntimeError): a.ensure(key(1),{"10.78.0.3/32"})
            with self.assertRaises(RuntimeError): a.remove(key(1),{"10.78.0.3/32"})
            run.assert_not_called()
        self.assertEqual(a.interface,"wg-radar-test")
