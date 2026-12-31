"""Only the separate test interface can be managed. Never touches wg0.
The interface and routes must be configured by the administrator beforehand.
SQLite is desired-state storage; use reconciliation after reboot and periodically.
"""
import ipaddress
import subprocess
from activation_codes import _validate_key

class TestWireGuard:
    interface = "wg-radar-test"
    def __init__(self, server_public_key):
        _validate_key(server_public_key)
        self.server_public_key = server_public_key
    def run(self, *args):
        return subprocess.run(["wg", *args], check=True, capture_output=True,
                              text=True, timeout=5).stdout.strip()
    def peers(self):
        if self.run("show", self.interface, "public-key") != self.server_public_key:
            raise RuntimeError("Unexpected test interface identity")
        result = {}
        for line in self.run("show", self.interface, "allowed-ips").splitlines():
            key, *ips = line.split()
            result[key] = {str(ipaddress.ip_network(ip.rstrip(","))) for ip in ips if ip != "(none)"}
        return result
    def ensure(self, key, addresses):
        _validate_key(key)
        peers = self.peers()
        if key in peers:
            if peers[key] != addresses:
                raise RuntimeError("Existing peer differs; no overwrite")
            return
        if any(ipaddress.ip_network(a).overlaps(ipaddress.ip_network(b))
               for a in addresses for ips in peers.values() for b in ips):
            raise RuntimeError("Peer address overlap; no overwrite")
        self.run("set", self.interface, "peer", key, "allowed-ips", ",".join(sorted(addresses)))
        if self.peers().get(key) != addresses:
            raise RuntimeError("Peer verification failed")
    def remove(self, key, addresses):
        _validate_key(key)
        peers = self.peers()
        if key not in peers:
            return
        if peers[key] != addresses:
            raise RuntimeError("Existing peer differs; no removal")
        self.run("set", self.interface, "peer", key, "remove")
        if key in self.peers():
            raise RuntimeError("Peer removal verification failed")
