import json
import os
import sys
import tempfile
import threading
import unittest
import urllib.request
from http.server import ThreadingHTTPServer
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import bridge_sign  # noqa: E402

SECRET = "test-secret-0123456789"


class SignTests(unittest.TestCase):
    def test_known_vector(self):
        # Same vector is checked against Signer.kt (see docs/verification.md).
        self.assertEqual(
            bridge_sign.sign(SECRET, 1796464800, '{"a":1}'),
            "1413e83f995e9dc89e007417ea47ff181401c210a3d13786e4cf250aa7023d46",
        )
        self.assertEqual(len(bridge_sign.sign(SECRET, 1, "")), 64)

    def test_verify_ok_and_tamper(self):
        sig = bridge_sign.sign(SECRET, 1000, "body")
        self.assertTrue(bridge_sign.verify(SECRET, 1000, "body", sig, now=1000))
        self.assertFalse(bridge_sign.verify(SECRET, 1000, "body!", sig, now=1000))
        self.assertFalse(bridge_sign.verify("other-secret-xxxxxx", 1000, "body", sig, now=1000))

    def test_skew_rejected(self):
        sig = bridge_sign.sign(SECRET, 1000, "b")
        self.assertFalse(bridge_sign.verify(SECRET, 1000, "b", sig, now=1000 + 301))
        self.assertTrue(bridge_sign.verify(SECRET, 1000, "b", sig, now=1000 + 300))


class RelayServerTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.tmp = tempfile.TemporaryDirectory()
        os.environ["BRIDGE_DIR"] = cls.tmp.name
        os.environ["BRIDGE_SECRET"] = SECRET
        os.environ.pop("FORWARD_URL", None)
        import bridge_relay
        cls.relay = bridge_relay
        cls.server = ThreadingHTTPServer(("127.0.0.1", 0), bridge_relay.Handler)
        cls.port = cls.server.server_address[1]
        threading.Thread(target=cls.server.serve_forever, daemon=True).start()

    @classmethod
    def tearDownClass(cls):
        cls.server.shutdown()
        cls.tmp.cleanup()

    def _req(self, method, path, body="", signed=True):
        h = bridge_sign.headers(SECRET, body) if signed else {}
        req = urllib.request.Request(f"http://127.0.0.1:{self.port}{path}", method=method,
                                     data=body.encode() if method == "POST" else None, headers=h)
        try:
            with urllib.request.urlopen(req) as r:
                return r.status, r.read().decode(), dict(r.headers)
        except urllib.error.HTTPError as e:
            return e.code, "", {}

    def test_unsigned_event_rejected(self):
        self.assertEqual(self._req("POST", "/events", '{"x":1}', signed=False)[0], 401)

    def test_signed_event_stored(self):
        self.assertEqual(self._req("POST", "/events", '{"type":"sms.received"}')[0], 204)
        self.assertIn("sms.received", (Path(self.tmp.name) / "events.jsonl").read_text())

    def test_commands_signed_and_drained(self):
        cid = self.relay.enqueue({"action": "read_screen"})
        code, body, headers = self._req("GET", "/commands")
        self.assertEqual(code, 200)
        self.assertEqual(json.loads(body)["commands"][0]["id"], cid)
        self.assertTrue(bridge_sign.verify(SECRET, int(headers["X-Bridge-Timestamp"]), body,
                                           headers["X-Bridge-Signature"]))
        self.assertEqual(json.loads(self._req("GET", "/commands")[1])["commands"], [])

    def test_recipes_are_valid_json(self):
        for f in (Path(__file__).resolve().parents[2] / "recipes").glob("*.json"):
            r = json.loads(f.read_text(encoding="utf-8"))
            self.assertIn("steps", r, f.name)
            self.assertIn("package", r, f.name)


if __name__ == "__main__":
    unittest.main()
