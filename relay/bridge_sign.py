"""HMAC signing shared by the phone app and the relay.

signature = hex(HMAC_SHA256(secret, f"{unix_seconds}.{body}"))
Headers: X-Bridge-Timestamp, X-Bridge-Signature. Max clock skew: 300 s.
Must stay byte-for-byte compatible with app/.../Signer.kt.
"""
from __future__ import annotations

import hashlib
import hmac
import time

MAX_SKEW_SECONDS = 300


def sign(secret: str, timestamp: int, body: str) -> str:
    msg = f"{timestamp}.{body}".encode("utf-8")
    return hmac.new(secret.encode("utf-8"), msg, hashlib.sha256).hexdigest()


def verify(secret: str, timestamp: int, body: str, signature: str, now: int | None = None) -> bool:
    if not secret or not signature:
        return False
    now = int(time.time()) if now is None else now
    if abs(now - int(timestamp)) > MAX_SKEW_SECONDS:
        return False
    return hmac.compare_digest(sign(secret, int(timestamp), body), signature.lower())


def headers(secret: str, body: str, now: int | None = None) -> dict[str, str]:
    ts = int(time.time()) if now is None else now
    return {"X-Bridge-Timestamp": str(ts), "X-Bridge-Signature": sign(secret, ts, body)}
