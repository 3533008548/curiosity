"""An ephemeral CI-only peer, with no provider credential or external network call."""
import os
import uvicorn

from .api import create_app
from .setup_local import HOME


async def fixture(q):
    if (q.card, q.example, q.line) != ("python.dict-get", "none", 2):
        raise ValueError("Wrong selection")
    yield {"delta": "模拟答复 · "}
    yield {"delta": "同一行的续问" if q.history else "键存在，结果为 None"}
    yield {"model": "fixture", "usage": {"prompt_tokens": 12, "completion_tokens": 4}}


if __name__ == "__main__":
    if os.environ.get("GITHUB_ACTIONS") != "true":
        raise SystemExit("Only for isolated runners")
    uvicorn.run(create_app(HOME, fixture), host="127.0.0.1", port=18763, log_level="critical", access_log=False,
                ssl_certfile=str(HOME/"tls.crt"), ssl_keyfile=str(HOME/"tls.key"))
