"""Build one signed phone-only pilot. The public artifacts contain no developer credentials."""
import argparse
from hashlib import sha256
import json
import os
from pathlib import Path
import secrets
import subprocess
from zipfile import ZipFile

from verify_pair import inspect

ROOT = Path(__file__).resolve().parents[1]
ANDROID = ROOT / "android"
LOCAL = ROOT / ".tools" / "p2"
ID = "io.github.u3533008548.curiosity.pilot"
VERSION = "0.2.2"
CODE = 9
OUT = ROOT / "artifacts" / VERSION


def pilot_key(home: Path):
    # Use a different application ID and keystore for the update exercise. Never replace an existing pair.
    password, store = home / "password", home / "pilot.p12"
    if store.exists():
        if not password.is_file():
            raise RuntimeError("Restore the original pilot password")
        return
    if password.exists():
        raise RuntimeError("Restore the original pilot keystore")
    with password.open("x", encoding="ascii") as f:
        os.chmod(password, 0o600)
        f.write(secrets.token_hex(24))
    subprocess.run(["keytool", "-genkeypair", "-keystore", str(store), "-storetype", "PKCS12",
                    "-storepass:file", str(password), "-alias", "pilot", "-keyalg", "RSA",
                    "-keysize", "3072", "-validity", "10000", "-dname", "CN=Curiosity Pilot"], check=True)
    os.chmod(store, 0o600)


def verify(tools, apk):
    item = inspect(tools, apk, online=True)
    if (item["applicationId"], item["versionCode"], item["versionName"]) != (ID, CODE, VERSION):
        raise ValueError("Wrong pilot identity")
    with ZipFile(apk) as bundle:
        for folder in ("cards", "editor"):
            for path in (ROOT / "content" / folder).iterdir():
                if not path.is_file():
                    continue
                if bundle.read("assets/"+path.name).replace(b"\r\n", b"\n") != path.read_bytes().replace(b"\r\n", b"\n"):
                    raise ValueError("Changed asset " + path.name)
        forbidden = [b"DEEPSEEK_API_KEY", b"127.0.0.1:18763", b"/v1/editor", "电脑配对码".encode()]
        for name in ("pairing","password","tls.key","pilot.p12"):
            if (LOCAL/name).is_file():
                forbidden.append((LOCAL/name).read_bytes().strip())
        for entry in bundle.namelist():
            data = bundle.read(entry)
            if any(value in data for value in forbidden):
                raise ValueError("Private build input or legacy bridge in APK")
    return item


def build(offline, previous):
    env = {k: v for k, v in os.environ.items() if k.upper() != "DEEPSEEK_API_KEY"}
    LOCAL.mkdir(parents=True, exist_ok=True, mode=0o700)
    pilot_key(LOCAL)
    tools = Path(env["ANDROID_HOME"]) / "build-tools" / "36.0.0"
    OUT.mkdir(exist_ok=True, parents=True)
    wrapper = ANDROID / ("gradlew.bat" if os.name == "nt" else "gradlew")
    args = [str(wrapper), ":app:assembleRelease", "-Ppilot=true"]
    subprocess.run(args + (["--offline"] if offline else []), cwd=ANDROID, check=True, env=env)
    built = ANDROID / "app/build/outputs/apk/release/app-release.apk"
    item = verify(tools, built)
    if previous:
        prior = inspect(tools, previous, online=True)
        if prior["applicationId"] != ID or prior["versionCode"] >= CODE or prior["certificateSha256"] != item["certificateSha256"]:
            raise ValueError("Cannot update the previous pilot in place")
    apk = OUT / f"curiosity-{VERSION}.apk"
    apk.write_bytes(built.read_bytes())
    item["file"] = apk.name
    if sha256(apk.read_bytes()).hexdigest() != item["sha256"]:
        raise ValueError("Unexpected output")
    (OUT/"verified.json").write_text(json.dumps(item, indent=2), encoding="utf-8")
    update = dict(schemaVersion=1, channel="stable", applicationId=ID, versionCode=CODE,
                  versionName=VERSION, minSdk=item["minSdk"], assetName=apk.name,
                  sizeBytes=apk.stat().st_size, sha256=item["sha256"], dataMigration=False,
                  notes=["手机直连 DeepSeek，密钥只在本机加密保存。", "移除电脑配对，改为从 GitHub 检查更新。"])
    (OUT/"update.json").write_text(json.dumps(update, ensure_ascii=False, indent=2), "utf-8")
    print(json.dumps(item, indent=2))


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--offline", action="store_true")
    parser.add_argument("--previous", type=Path)
    args = parser.parse_args()
    build(args.offline, args.previous)
