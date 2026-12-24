"""Exercise only a disposable CI emulator. Never change a connected phone."""
from pathlib import Path
from contextlib import contextmanager
import os
import re
import subprocess
import time
import xml.etree.ElementTree as ET

PACKAGE = "io.github.u3533008548.curiosity.debug"
ADB = ["adb", "-s", "emulator-5554"]
OUT = Path("evidence")


def adb(*args):
    return subprocess.check_output([*ADB, *args], timeout=60).decode().strip()


def shell(*args):
    return adb("shell", *args)


def capture(name):
    (OUT / f"{name}.png").write_bytes(subprocess.check_output([*ADB, "exec-out", "screencap", "-p"], timeout=20))


@contextmanager
def recording():
    # Only the isolated test emulator is in scope. Stop our recorder cleanly to finalize MP4.
    path = "/sdcard/curiosity.mp4"
    recorder = subprocess.Popen([
        *ADB, "shell", "screenrecord", "--size", "720x1600", "--bit-rate", "2500000",
        "--time-limit", "150", path,
    ])
    try:
        time.sleep(1)
        yield
    finally:
        if recorder.poll() is None:
            pid = shell("pidof", "-s", "screenrecord")
            if pid.isdecimal():
                shell("kill", "-2", pid)
        if recorder.wait(timeout=20) == 0:
            adb("pull", path, str(OUT / "upgrade.mp4"))


def find(label):
    for _ in range(6):
        time.sleep(0.45)
        result = shell("uiautomator", "dump", "/sdcard/p0.xml")
        if "dumped" not in result:
            continue
        tree = ET.fromstring(shell("cat", "/sdcard/p0.xml"))
        for node in tree.iter("node"):
            if label in (node.get("text"), node.get("content-desc")):
                print("Found", label, flush=True)
                return node
    raise RuntimeError(f"Expected visible control {label!r}")


def tap(label):
    bounds = find(label).get("bounds")
    x1, y1, x2, y2 = map(int, re.findall(r"\d+", bounds))
    shell("input", "tap", str((x1 + x2) // 2), str((y1 + y2) // 2))


def start(phase):
    result = shell("am", "start", "-W", "-n", PACKAGE + "/io.github.curiosity.app.MainActivity")
    if "Status: ok" not in result:
        raise RuntimeError(result)
    with (OUT / "launch.txt").open("a", encoding="utf-8") as file:
        print(phase, result, file=file)


def network_state():
    airplane = shell("settings", "get", "global", "airplane_mode_on")
    wifi = shell("cmd", "wifi", "status").splitlines()[0].strip()
    # All routing tables include Android's dummy network. Record their interfaces
    # separately from the default network actually selected by ConnectivityService.
    active = re.search(r"Active default network:\s*(\S+)", shell("dumpsys", "connectivity"))
    if not active:
        raise RuntimeError("Cannot determine active default network")
    routes = [shell("ip", family, "route", "show", "table", "all") for family in ("-4", "-6")]
    devices = [re.findall(r"(?m)^default .*?\bdev (\S+)", route) for route in routes]
    return airplane, wifi, active[1], devices


def check_offline(phase):
    airplane, wifi, active, devices = network_state()
    summary = f"{phase} airplane={airplane} {wifi} default={active} IPv4={devices[0]} IPv6={devices[1]}"
    print(summary, flush=True)
    with (OUT / "network.txt").open("a", encoding="utf-8") as file:
        print(summary, file=file)
    if airplane != "1" or "disabled" not in wifi.lower() or active != "none":
        raise RuntimeError("Expected airplane mode, disabled Wi-Fi and no active default network")


def scenario():
    for _ in range(120):
        if shell("getprop", "sys.boot_completed") == "1":
            break
        time.sleep(1)
    else:
        raise RuntimeError("Android boot timed out")
    shell("input", "keyevent", "KEYCODE_WAKEUP")
    shell("wm", "dismiss-keyguard")
    shell("settings", "put", "global", "wifi_wakeup_enabled", "0")
    # First-boot services can re-enable the adapter after sys.boot_completed.
    # Wait for a stable isolated state before launching the trial.
    adb("emu", "gsm", "data", "unregistered")
    time.sleep(10)
    for _ in range(12):
        shell("cmd", "connectivity", "airplane-mode", "enable")
        shell("svc", "data", "disable")
        shell("cmd", "wifi", "set-wifi-enabled", "disabled")
        time.sleep(4)
        airplane, wifi, active, devices = network_state()
        print("Waiting for offline mode", airplane, wifi, active, devices, flush=True)
        if airplane == "1" and "disabled" in wifi.lower() and active == "none":
            break
    check_offline("before-install")
    adb("install", "trial/artifacts/curiosity-A.apk")
    with recording():
        exercise_reader()


def exercise_reader():
    start("A")
    find("试刊 A")
    find('"匿名"')
    capture("01-experiment")
    tap("值为 None")
    find("None")
    tap('user.get("name", "匿名")')
    find("dict.get(key, default=None)")
    capture("02-explanation")
    shell("input", "keyevent", "KEYCODE_BACK")
    tap("收藏")
    find("取消收藏")
    width, height = map(int, re.findall(r"\d+", shell("wm", "size"))[-2:])
    shell("input", "swipe", str(width // 2), str(height * 3 // 4), str(width // 2), str(height // 5), "320")
    find("结果对照")
    capture("03-A-saved")
    shell("am", "force-stop", PACKAGE)
    check_offline("before-reopen")
    start("A-reopened")
    find("结果对照")
    find("取消收藏")
    capture("04-A-reopened")
    check_offline("before-upgrade")
    adb("install", "-r", "trial/artifacts/curiosity-B.apk")
    start("B-upgraded")
    find("试刊 B")
    find("取消收藏")
    find("结果对照")
    capture("05-B-upgraded")
    tap("收藏夹")
    tap("继续阅读")
    tap("回到实验")
    find("None")
    find('user = {"name": None}')
    capture("06-B-restored")
    tap("试刊 B")
    find("关于好奇心")
    capture("07-version")
    shell("input", "keyevent", "KEYCODE_BACK")
    shell("settings", "put", "system", "font_scale", "1.15")
    time.sleep(1)
    find("值为 None")
    find("取消收藏")
    capture("08-font-115")
    tap("缺少键")
    find('"匿名"')
    check_offline("after-upgrade")
    print("PASS: B retained the favorite, comparison page and selected None input.")


if __name__ == "__main__":
    if os.getenv("GITHUB_ACTIONS") != "true" or shell("getprop", "ro.kernel.qemu") != "1":
        raise SystemExit("Requires an isolated CI emulator")
    try:
        scenario()
    except Exception:
        capture("failure")
        print(shell("logcat", "-b", "crash", "-d", "-t", "50"))
        raise
