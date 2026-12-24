"""Build and validate the two P2 update exercise APKs. Never install anything."""
import argparse
from hashlib import sha256
import json
import os
from pathlib import Path
import shutil
import subprocess
import sys
from zipfile import ZipFile

from verify_pair import inspect

ROOT = Path(__file__).resolve().parents[1]
ANDROID = ROOT / "android"
OUT = ROOT / "artifacts" / "p2"
LOCAL = ROOT / ".tools" / "p2"
ID = "io.github.u3533008548.curiosity.pilot"


def verify(tools, apk, number):
    item = inspect(tools, apk, online=True)
    if (item["applicationId"], item["versionCode"], item["versionName"]) != (ID, number, f"0.2.{number-7}"):
        raise ValueError("Wrong pilot identity")
    with ZipFile(apk) as bundle:
        assets = ROOT / "content" / "cards"
        for path in assets.glob("*.json"):
            if bundle.read("assets/"+path.name).replace(b"\r\n", b"\n") != path.read_bytes().replace(b"\r\n", b"\n"):
                raise ValueError("Changed asset " + path.name)
        forbidden = [(LOCAL/name).read_bytes().strip() for name in ("pairing", "password", "tls.key", "pilot.p12")]
        for entry in bundle.namelist():
            data = bundle.read(entry)
            if any(value in data for value in forbidden) or b"DEEPSEEK_API_KEY" in data:
                raise ValueError("Private build input in APK")
    return item


def build(offline):
    env = {k: v for k, v in os.environ.items() if k.upper() != "DEEPSEEK_API_KEY"}
    subprocess.run([sys.executable, "-m", "server.setup_local"], cwd=ROOT, env=env, check=True)
    tools = Path(env["ANDROID_HOME"]) / "build-tools" / "36.0.0"
    OUT.mkdir(exist_ok=True, parents=True)
    wrapper = ANDROID / ("gradlew.bat" if os.name == "nt" else "gradlew")
    pair = []
    for number in (7, 8):
        args = [str(wrapper), ":app:assembleRelease", "-Ppilot=true", "-Pnext=" + str(number == 8).lower()]
        subprocess.run(args + (["--offline"] if offline else []), cwd=ANDROID, check=True, env=env)
        apk = OUT / ("curiosity-0.2.0.apk" if number == 7 else "next.apk")
        shutil.copyfile(ANDROID / "app/build/outputs/apk/release/app-release.apk", apk)
        pair.append(verify(tools, apk, number))
    a, b = pair
    if a["certificateSha256"] != b["certificateSha256"]:
        raise ValueError("Pilot signers differ")
    (OUT/"verified.json").write_text(json.dumps(pair, indent=2), encoding="utf-8")
    release = LOCAL / "release"
    release.mkdir(exist_ok=True)
    target = OUT/"next.apk"
    data = dict(schemaVersion=1, channel="stable", applicationId=ID, versionCode=b["versionCode"],
                versionName=b["versionName"], minSdk=b["minSdk"], assetName=target.name,
                sizeBytes=target.stat().st_size, sha256=b["sha256"], dataMigration=False,
                notes=["试用版升级演练。保留原有阅读记录、收藏和追问。"])
    (OUT/"update.json").write_text(json.dumps(data, ensure_ascii=False, indent=2), "utf-8")
    for name in ("next.apk", "update.json"):
        temp = release/(name+".part")
        shutil.copyfile(OUT/name, temp)
        temp.replace(release/name)
    published = json.loads((release/"update.json").read_text("utf-8"))
    if sha256((release/"next.apk").read_bytes()).hexdigest() != published["sha256"]:
        raise ValueError("Mismatched release")
    print(json.dumps(pair, indent=2))


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--offline", action="store_true")
    build(parser.parse_args().offline)
