import asyncio
from pathlib import Path
import tempfile
import unittest
from uuid import uuid4

import httpx

from server.api import create_app
from server.editorial import context, messages
from server.evaluate import CASES, sample

TOKEN = "f" * 16


class EditorApiTest(unittest.IsolatedAsyncioTestCase):
    async def asyncSetUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.home = Path(folder.name)
        (self.home/"pairing").write_text(TOKEN)
        self.calls = []
        self.client = self.build(self.provider)

    def build(self, provider, daily=20):
        client = httpx.AsyncClient(transport=httpx.ASGITransport(app=create_app(self.home, provider, daily)),
                                   base_url="https://127.0.0.1")
        self.addAsyncCleanup(client.aclose)
        return client

    async def provider(self, question):
        self.calls.append(question)
        yield {"delta": "示例"}
        yield {"delta": "回答"}
        yield {"usage": {"prompt_tokens": 4, "completion_tokens": 2}, "model": "fixture"}

    async def submit(self, payload, client=None):
        return await (client or self.client).post("/v1/editor", json=payload,
                                                 headers={"Authorization": "Bearer " + TOKEN})

    async def test_all_public_fixtures_have_an_unambiguous_line(self):
        self.assertEqual(len(CASES), 12)
        for i in range(12):
            q = sample(i)
            self.assertIn(f"第 {q.line} 行", context(q))
            self.assertIn(q.question, messages(q)[-1]["content"])
            response = await self.submit(q.model_dump(mode="json"))
            self.assertIn(str(q.id), response.text)
        self.assertIn("2（已删）", context(sample(4)))
        self.assertNotIn("（已删）", context(sample(0)))

    async def test_revocation_precedes_cache_and_does_not_echo_input(self):
        data = sample(0).model_dump(mode="json")
        self.assertEqual(200, (await self.submit(data)).status_code)
        (self.home/"pairing").write_text("a"*16)
        result = await self.submit(data)
        self.assertEqual((401, b"", 1), (result.status_code, result.content, len(self.calls)))

    async def test_quota_and_replay_survive_restart_without_user_content(self):
        data = sample(1).model_dump(mode="json")
        result = await self.submit(data)
        self.assertIn('"done":', result.text)
        self.assertIn("示例回答", (await self.submit(data)).text)
        self.assertEqual(409, (await self.submit(dict(data, line=1))).status_code)
        fresh = self.build(self.provider, daily=1)
        self.assertEqual(409, (await self.submit(data, fresh)).status_code)
        self.assertEqual(429, (await self.submit(dict(data, id=str(uuid4())), fresh)).status_code)
        self.assertEqual(1, len(self.calls))
        on_disk = (self.home/"usage.sqlite").read_bytes()
        for value in [data["question"], "示例回答", TOKEN, "cart.append"]:
            self.assertNotIn(value.encode(), on_disk)

    async def test_concurrent_double_submission(self):
        started, release = asyncio.Event(), asyncio.Event()

        async def wait(q):
            started.set()
            await release.wait()
            async for item in self.provider(q):
                yield item

        client = self.build(wait)
        data = sample(3).model_dump(mode="json")
        pending = asyncio.create_task(self.submit(data, client))
        await asyncio.wait_for(started.wait(), timeout=2)
        try:
            self.assertEqual(409, (await self.submit(data, client)).status_code)
        finally:
            release.set()
        self.assertEqual(200, (await pending).status_code)
        self.assertEqual(len(self.calls), 1)

    async def test_malformed_unknown_and_excessive_context(self):
        data = sample(1).model_dump(mode="json")
        for edit in [dict(card="no"), dict(line=5), dict(example="x"), dict(step=2),
                     dict(revision=2), dict(question=" "), dict(question="x"*601),
                     dict(rawCode="SHOULD NOT APPEAR"), dict(history=[{}]*3)]:
            result = await self.submit(dict(data, **edit))
            self.assertEqual((422, b""), (result.status_code, result.content))
        self.assertEqual(413, (await self.submit(dict(data, question="x"*33000))).status_code)
        self.assertEqual([], self.calls)

    async def test_broken_stream_does_not_complete_or_reveal_exception(self):
        async def broken(q):
            yield {"delta": "半句"}
            raise httpx.ReadTimeout(TOKEN + q.question)

        data = sample(2).model_dump(mode="json")
        result = await self.submit(data, self.build(broken))
        self.assertIn("timeout", result.text)
        for value in ["done", TOKEN, data["question"]]:
            self.assertNotIn(value, result.text)
        self.assertIn("done", (await self.submit(data)).text)

    async def test_fixed_app_download_cannot_read_pairing_or_invoke_model(self):
        folder = self.home/"release"
        folder.mkdir()
        (folder/"next.apk").write_bytes(b"apk")
        self.assertEqual(404, (await self.client.get("/v1/releases/stable")).status_code)
        self.assertEqual(404, (await self.client.get("/v1/releases/assets/pairing")).status_code)
        result = await self.client.get("/v1/releases/assets/next.apk")
        self.assertEqual(result.content, b"apk")
        self.assertEqual([], self.calls)
