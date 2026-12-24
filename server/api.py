"""Single-process P2 service. Bind only to the development machine's loopback."""
import argparse
import asyncio
from contextlib import closing
from datetime import datetime, timedelta, timezone
import hmac
import json
from pathlib import Path
import secrets
import sqlite3
import time

from fastapi import FastAPI, Request, Response
from fastapi.responses import FileResponse, StreamingResponse
import httpx
import uvicorn

from .editorial import Question, Unavailable, context, deepseek
from .setup_local import HOME

DAILY = 20
MAX_REQUEST = 32_768


def reserve(path, request_id, daily):
    day = datetime.now(timezone(timedelta(hours=8))).date().isoformat()
    with closing(sqlite3.connect(path, timeout=1)) as db, db:
        db.execute("CREATE TABLE IF NOT EXISTS calls(id TEXT PRIMARY KEY, day TEXT, done INTEGER)")
        db.execute("BEGIN IMMEDIATE")
        row = db.execute("SELECT done FROM calls WHERE id=?", (request_id,)).fetchone()
        if row and row[0]:
            return 409
        if db.execute("SELECT COUNT(*) FROM calls WHERE day=?", (day,)).fetchone()[0] >= daily:
            return 429
        # One reservation per provider attempt including cancellations. Keep retry attempts separate.
        if row:
            db.execute("UPDATE calls SET id=? WHERE id=?", (secrets.token_hex(20), request_id))
        db.execute("INSERT INTO calls VALUES (?,?,0)", (request_id, day))
        return 200


def complete(path, request_id):
    with closing(sqlite3.connect(path, timeout=1)) as db, db:
        db.execute("UPDATE calls SET done=1 WHERE id=?", (request_id,))


def line(value):
    return json.dumps(value, ensure_ascii=False, separators=(",", ":")) + "\n"


def create_app(home: Path, provider=deepseek, daily=DAILY):
    service = FastAPI(openapi_url=None, docs_url=None, redoc_url=None)
    ledger = home / "usage.sqlite"
    busy = set()
    cache = {}
    salt = secrets.token_bytes(32)

    @service.post("/v1/editor")
    async def ask(request: Request):
        try:
            token = (home / "pairing").read_text("ascii").strip()
        except OSError:
            return Response(status_code=503)
        if len(token) < 16 or not hmac.compare_digest(
                request.headers.get("authorization", "").encode(), ("Bearer " + token).encode()):
            return Response(status_code=401)
        data = bytearray()
        async for chunk in request.stream():
            if len(data) + len(chunk) > MAX_REQUEST:
                return Response(status_code=413)
            data.extend(chunk)
        try:
            q = Question.model_validate_json(data)
            context(q)
        except ValueError:
            return Response(status_code=422)
        rid = str(q.id)
        digest = hmac.digest(salt, token.encode() + q.model_dump_json().encode(), "sha256")
        for key, (until, _, _) in list(cache.items()):
            if until <= time.monotonic():
                del cache[key]
        if rid in cache:
            _, old, value = cache[rid]
            if not hmac.compare_digest(digest, old):
                return Response(status_code=409)
            return Response(value, media_type="application/x-ndjson", headers={"Cache-Control": "no-store"})
        if rid in busy:
            return Response(status_code=409)
        if len(busy) >= 2:
            return Response(status_code=429)
        busy.add(rid)
        try:
            status = reserve(ledger, rid, daily)
        except sqlite3.Error:
            status = 503
        if status != 200:
            busy.discard(rid)
            return Response(status_code=status)

        async def events():
            answer = ""
            try:
                async with asyncio.timeout(45):
                    async for part in provider(q):
                        if "delta" in part:
                            answer += part["delta"]
                            if len(answer) > 2800:
                                raise Unavailable("incomplete")
                            yield line(part)
                        elif "usage" in part and answer.strip():
                            end = line({"done": rid, **part})
                            complete(ledger, rid)
                            # Only in process memory for response recovery after a lost final frame.
                            cache[rid] = (time.monotonic()+300, digest, line({"delta": answer}) + end)
                            yield end
                            return
                yield line({"error": "incomplete"})
            except (TimeoutError, httpx.TimeoutException):
                yield line({"error": "timeout"})
            except Unavailable as exc:
                yield line({"error": str(exc)})
            except Exception:
                # Never return or log HTTP exception text, model output or the submitted body.
                yield line({"error": "unavailable"})
            finally:
                busy.discard(rid)

        return StreamingResponse(events(), media_type="application/x-ndjson", headers={"Cache-Control": "no-store"})

    # Fixed filenames. No access to the model, pairing code or store from these routes.
    @service.get("/v1/releases/stable")
    async def release():
        path = home / "release/update.json"
        if not path.is_file():
            return Response(status_code=404)
        return FileResponse(path, media_type="application/json", headers={"Cache-Control": "no-store"})

    @service.get("/v1/releases/assets/next.apk")
    async def package():
        path = home / "release/next.apk"
        return FileResponse(path) if path.is_file() else Response(status_code=404)

    return service


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--daily", type=int, default=DAILY, choices=range(0, 101))
    args = parser.parse_args()
    uvicorn.run(create_app(HOME, daily=args.daily), host="127.0.0.1", port=18763,
                access_log=False, log_level="critical", ssl_keyfile=str(HOME/"tls.key"),
                ssl_certfile=str(HOME/"tls.crt"))
