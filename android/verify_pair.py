"""Check two final debug APKs using the SDK, without touching a device."""
from hashlib import sha256
import json
from pathlib import Path
import re
import subprocess
import sys


def inspect(tools, apk, *, online=False):
    def run(name, *args):
        command = tools / name
        if sys.platform == "win32":
            command = command.with_suffix(".bat" if name == "apksigner" else ".exe")
        return subprocess.check_output([str(command), *args, str(apk)]).decode("utf-8", "replace")

    signing = run("apksigner", "verify", "--verbose", "--print-certs")
    fingerprints = re.findall(r"Signer #\d+ certificate SHA-256 digest: ([0-9a-fA-F]{64})", signing)
    if len(fingerprints) != 1:
        raise ValueError(f"Expected one signer on {apk}")
    manifest = run("aapt", "dump", "badging")
    match = re.search(r"package: name='([^']+)' versionCode='(\d+)' versionName='([^']+)'", manifest)
    if not match or "sdkVersion:'26'" not in manifest or "targetSdkVersion:'37'" not in manifest:
        raise ValueError(f"Unexpected manifest on {apk}")
    for permission in ("android.permission.INTERNET", "android.permission.REQUEST_INSTALL_PACKAGES"):
        if (permission in manifest) != online:
            raise ValueError("Unexpected permission set")
    if online and "application-debuggable" in manifest:
        raise ValueError("Debugging enabled on pilot")
    return dict(file=apk.name, applicationId=match[1], versionCode=int(match[2]), versionName=match[3],
                minSdk=26, targetSdk=37, certificateSha256=fingerprints[0], sha256=sha256(apk.read_bytes()).hexdigest())


def main():
    tools, folder = map(Path, sys.argv[1:])
    a, b = [inspect(tools, folder / f"curiosity-{name}.apk") for name in ("A", "B")]
    for index, item in enumerate((a, b), start=1):
        if (item["applicationId"] != "io.github.u3533008548.curiosity.debug"
                or item["versionCode"] != index or item["versionName"] != ("0.0.1-A", "0.0.1-B")[index - 1]):
            raise ValueError(f"Unexpected trial identity on {item['file']}")
    if a["certificateSha256"] != b["certificateSha256"]:
        raise ValueError("Signing certificates differ")
    result = json.dumps([a, b], indent=2)
    print(result)
    (folder / "verification.json").write_text(result + "\n", encoding="utf-8")


if __name__ == "__main__":
    main()
