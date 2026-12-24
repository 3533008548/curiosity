"""Verify a signed, non-debuggable P1 trial and its exact offline payload."""
import argparse
import json
from pathlib import Path
import subprocess
import sys
from zipfile import ZipFile

from verify_pair import inspect

ASSETS = Path(__file__).resolve().parents[1] / "content" / "cards"


def verify(tools: Path, apk: Path, previous: Path | None):
    item = inspect(tools, apk)
    if (item["applicationId"], item["versionName"], item["versionCode"]) != (
            "io.github.u3533008548.curiosity.debug", "0.1.2", 5):
        raise ValueError("Unexpected issue identity")
    aapt = tools / ("aapt.exe" if sys.platform == "win32" else "aapt")
    if b"application-debuggable" in subprocess.check_output([aapt, "dump", "badging", apk]):
        raise ValueError("Performance testing requires a non-debuggable build")
    with ZipFile(apk) as bundle:
        names = json.loads(bundle.read("assets/issue.json"))["files"]
        if len(names) != 12 or set(names + ["issue.json"]) != {p.name for p in ASSETS.glob("*.json")}:
            raise ValueError("Wrong set of cards")
        for name in names + ["issue.json"]:
            actual = bundle.read("assets/" + name).replace(b"\r\n", b"\n")
            if actual != (ASSETS / name).read_bytes().replace(b"\r\n", b"\n"):
                raise ValueError(f"Unexpected asset {name}")
        item["cards"] = len(names)
        item["debuggable"] = False
        if previous:
            old = inspect(tools, previous)
            if old["applicationId"] != item["applicationId"] or old["versionCode"] != 2:
                raise ValueError("Expected P0 B as the upgrade baseline")
            if old["certificateSha256"] != item["certificateSha256"]:
                raise ValueError("Signing certificates differ")
            with ZipFile(previous) as baseline:
                name = "assets/dict-get.json"
                if baseline.read(name).replace(b"\r\n", b"\n").strip() != bundle.read(name).replace(b"\r\n", b"\n").strip():
                    raise ValueError("P0 content changed at the same revision")
            item["previousSha256"] = old["sha256"]
    result = json.dumps(item, indent=2)
    print(result)
    apk.with_suffix(".json").write_text(result + "\n", encoding="utf-8")
    return item


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("tools", type=Path)
    parser.add_argument("apk", type=Path)
    parser.add_argument("--previous", type=Path)
    args = parser.parse_args()
    verify(args.tools, args.apk, args.previous)
