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
        "--time-limit", "178", path,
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
    adb("install", "trial/artifacts/curiosity-B.apk")
    with recording():
        exercise_reader()


def exercise_reader():
    start("B")
    find("试刊 B")
    tap("值为 None")
    find("None")
    tap("收藏")
    find("取消收藏")
    tap("对照两次结果")
    find("结果对照")
    capture("01-B-saved")
    shell("am", "force-stop", PACKAGE)
    check_offline("before-upgrade")
    adb("install", "-r", "trial/artifacts/curiosity-P1.apk")
    start("P1")
    find("第 01 期")
    find("取消收藏")
    find("结果对照")
    capture("02-migrated")
    tap("回到实验")
    find('user = {"name": None}')
    capture("03-dict")
    check_offline("after-upgrade")
    # A short gesture still advances, and the page must settle flush with the header.
    initial = find("目录  01 / 12").get("bounds")
    swipe(fraction=0.20)
    following = find("目录  02 / 12").get("bounds")
    if re.findall(r"\d+", initial)[1] != re.findall(r"\d+", following)[1]:
        raise AssertionError("Misaligned page after short drag")
    swipe(fraction=-0.48)
    if find("目录  01 / 12").get("bounds") != initial:
        raise AssertionError("Misaligned page after reverse drag")
    swipe()
    tap("删掉第 2 行")
    find("[1, 2]")
    tap("对照删改前后")
    find("少一行，改的是哪份列表？")
    capture("04-copy")
    tap("回到实验")
    swipe()
    find("故事与发现")
    capture("05-beacon")
    tap("揭开答案与出处")
    find("那块布本身就能传话")
    tap("回到插图")
    swipe()
    tap("修复后")
    tap("下一步  ·  甲")
    tap("下一步  ·  乙")
    find("第 2 / 6 步")
    tap("收藏")
    capture("06-seats")
    shell("am", "force-stop", PACKAGE)
    start("P1-reopened")
    find("第 2 / 6 步")
    find("取消收藏")
    tap("第 01 期")
    find("关于好奇心")
    shell("input", "keyevent", "KEYCODE_BACK")
    find("第 2 / 6 步")
    tap("收藏夹")
    find("Java · 修复后 · 第 2 步")
    capture("07-bookmarks")
    tap("名字是空的，怎么没用「匿名」？")
    find("None")
    find("目录  01 / 12")
    shell("settings", "put", "system", "font_scale", "1.15")
    time.sleep(2)
    capture("08-after-resize")
    find("目录  01 / 12")
    find("None")
    tap("缺少键")
    find('"匿名"')
    capture("09-large")
    tap("第 01 期")
    find("1.15 ×")
    shell("input", "keyevent", "KEYCODE_BACK")
    find("目录  01 / 12")
    check_offline("after-reopen")
    print("PASS: old state, swipe, all three templates, multiple bookmarks, reopen and enlarged font.")


def swipe(fraction=0.62):
    width, height = map(int, re.findall(r"\d+", shell("wm", "size"))[-2:])
    start_y = int(height * (0.8 if fraction > 0 else 0.25))
    end_y = start_y - round(height * fraction)
    shell("input", "swipe", str(width // 2), str(start_y), str(width // 2), str(end_y), "390")
    time.sleep(0.65)


if __name__ == "__main__":
    if os.getenv("GITHUB_ACTIONS") != "true" or shell("getprop", "ro.kernel.qemu") != "1":
        raise SystemExit("Requires an isolated CI emulator")
    try:
        scenario()
    except Exception:
        capture("failure")
        print(shell("logcat", "-b", "crash", "-d", "-t", "50"))
        raise
