#!/usr/bin/env python3
"""Tiny reference relay between the phone and a bot. Standard library only.

  serve                 run the HTTP server (put it behind an HTTPS tunnel)
  enqueue <file.json>   queue a command (or a recipe wrapped in run_recipe)
  events [-n N]         print the last N events received from the phone

Endpoints
  POST /events    phone -> relay. Signature verified, stored in events.jsonl,
                  optionally forwarded to FORWARD_URL (e.g. a Grok Bot routine webhook)
  GET  /commands  phone <- relay. Returns queued commands, signed, then clears the queue

Env: BRIDGE_SECRET (required), BRIDGE_DIR (default ./bridge-data), PORT (default 8787),
     FORWARD_URL, FORWARD_HEADER ("Header: value", optional).
"""
from __future__ import annotations

import argparse
import json
import os
import sys
import threading
import urllib.request
import uuid
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import bridge_sign  # noqa: E402

LOCK = threading.Lock()


def data_dir() -> Path:
    d = Path(os.environ.get("BRIDGE_DIR", "bridge-data"))
    d.mkdir(parents=True, exist_ok=True)
    return d


def secret() -> str:
    s = os.environ.get("BRIDGE_SECRET", "")
    if len(s) < 16:
        sys.exit("BRIDGE_SECRET must be set (16+ characters)")
    return s


def enqueue(command: dict) -> str:
    command.setdefault("id", uuid.uuid4().hex[:12])
    with LOCK:
        with open(data_dir() / "queue.jsonl", "a", encoding="utf-8") as f:
            f.write(json.dumps(command, ensure_ascii=False) + "\n")
    return command["id"]


def drain() -> list[dict]:
    q = data_dir() / "queue.jsonl"
    with LOCK:
        if not q.exists():
            return []
        items = [json.loads(line) for line in q.read_text(encoding="utf-8").splitlines() if line.strip()]
        q.unlink()
    return items


def forward(body: str) -> None:
    url = os.environ.get("FORWARD_URL")
    if not url:
        return
    req = urllib.request.Request(url, data=body.encode("utf-8"), method="POST",
                                 headers={"Content-Type": "application/json"})
    h = os.environ.get("FORWARD_HEADER", "")
    if ":" in h:
        k, v = h.split(":", 1)
        req.add_header(k.strip(), v.strip())
    try:
        urllib.request.urlopen(req, timeout=10).close()
    except Exception as exc:  # keep serving even if the bot is unreachable
        print(f"forward failed: {exc}", file=sys.stderr)


class Handler(BaseHTTPRequestHandler):
    def _verified_body(self) -> str | None:
        n = int(self.headers.get("Content-Length") or 0)
        body = self.rfile.read(n).decode("utf-8") if n else ""
        ts = self.headers.get("X-Bridge-Timestamp", "0")
        sig = self.headers.get("X-Bridge-Signature", "")
        if not ts.isdigit() or not bridge_sign.verify(secret(), int(ts), body, sig):
            self.send_response(401)
            self.end_headers()
            return None
        return body

    def do_POST(self):  # noqa: N802
        if self.path != "/events":
            self.send_response(404); self.end_headers(); return
        body = self._verified_body()
        if body is None:
            return
        with LOCK:
            with open(data_dir() / "events.jsonl", "a", encoding="utf-8") as f:
                f.write(body.replace("\n", " ") + "\n")
        forward(body)
        self.send_response(204)
        self.end_headers()

    def do_GET(self):  # noqa: N802
        if self.path != "/commands":
            self.send_response(404); self.end_headers(); return
        if self._verified_body() is None:
            return
        body = json.dumps({"commands": drain()}, ensure_ascii=False)
        raw = body.encode("utf-8")
        self.send_response(200)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        for k, v in bridge_sign.headers(secret(), body).items():
            self.send_header(k, v)
        self.send_header("Content-Length", str(len(raw)))
        self.end_headers()
        self.wfile.write(raw)

    def log_message(self, fmt, *args):  # quieter, and never logs bodies
        sys.stderr.write("%s %s\n" % (self.command, self.path))


def main() -> int:
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    sub = p.add_subparsers(dest="cmd", required=True)
    sub.add_parser("serve")
    e = sub.add_parser("enqueue"); e.add_argument("file", type=Path)
    ev = sub.add_parser("events"); ev.add_argument("-n", type=int, default=20)
    a = p.parse_args()

    if a.cmd == "serve":
        secret()
        port = int(os.environ.get("PORT", "8787"))
        print(f"relay listening on 127.0.0.1:{port}")
        ThreadingHTTPServer(("127.0.0.1", port), Handler).serve_forever()
    elif a.cmd == "enqueue":
        obj = json.loads(a.file.read_text(encoding="utf-8"))
        if "steps" in obj:  # a bare recipe file
            obj = {"action": "run_recipe", "recipe": obj}
        print(enqueue(obj))
    elif a.cmd == "events":
        f = data_dir() / "events.jsonl"
        for line in (f.read_text(encoding="utf-8").splitlines()[-a.n:] if f.exists() else []):
            print(line)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
