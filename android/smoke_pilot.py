"""Test the phone-only editor on an isolated, disconnected emulator. No provider secrets."""
import os
import re
import secrets
import time
import xml.etree.ElementTree as ET

import smoke_emulator as device

PACKAGE = "io.github.u3533008548.curiosity.pilot"
device.PACKAGE = PACKAGE
adb, shell, tap, find, capture = device.adb, device.shell, device.tap, device.find, device.capture


def fill_dummy():
    tree = None
    for _ in range(5):
        shell("uiautomator", "dump", "/sdcard/key.xml")
        tree = ET.fromstring(shell("cat", "/sdcard/key.xml"))
        fields = [n for n in tree.iter("node") if n.get("package") == PACKAGE and
                  n.get("class") == "android.widget.EditText" and n.get("password") == "true"]
        if len(fields) == 1:
            break
        time.sleep(1)
    assert len(fields) == 1
    x, y, r, b = map(int, re.findall(r"\d+", fields[0].get("bounds")))
    shell("input", "tap", str((x+r)//2), str((y+b)//2))
    time.sleep(1)
    shell("input", "text", "sk-" + secrets.token_hex(16))
    time.sleep(1)
    if "mInputShown=true" in shell("dumpsys", "input_method"):
        shell("input", "keyevent", "KEYCODE_BACK")
    tap("保存并返回")


def test():
    for _ in range(120):
        if shell("getprop", "sys.boot_completed") == "1":
            break
        time.sleep(1)
    shell("input", "keyevent", "KEYCODE_WAKEUP")
    shell("wm", "dismiss-keyguard")
    # Android's first-boot Wi-Fi banner can intercept a tap on the bookmark.
    # This script only runs against a disposable GitHub Actions emulator.
    shell("settings", "put", "global", "heads_up_notifications_enabled", "0")
    shell("settings", "put", "global", "wifi_wakeup_enabled", "0")
    adb("emu", "gsm", "data", "unregistered")
    time.sleep(10)
    for _ in range(12):
        shell("cmd", "wifi", "set-wifi-enabled", "disabled")
        time.sleep(2)
        shell("cmd", "connectivity", "airplane-mode", "enable")
        shell("svc", "data", "disable")
        shell("cmd", "wifi", "set-wifi-enabled", "disabled")
        time.sleep(4)
        air, wifi, active, _ = device.network_state()
        if air == "1" and "disabled" in wifi.lower() and active == "none":
            break
    device.check_offline("before")
    adb("install", "artifacts/0.2.2/curiosity-0.2.2.apk")
    device.start("pilot-9")
    tap("值为 None")
    find("None")
    tap("收藏")
    find("取消收藏")
    tap('user.get("name", "匿名")')
    tap("带我走一遍")
    find("这一句干吗的？")
    tap("设置 API Key")
    find("保存并返回")
    fill_dummy()
    find("查看将发送的内容")
    shell("am", "force-stop", PACKAGE)
    device.start("reopen")
    find("取消收藏")
    find("None")
    tap("问主编")
    find("这一句干吗的？")
    tap("查看将发送的内容")
    find("发送前核对")
    capture("preview")
    device.check_offline("before-offline-test")
    tap("确认发送")
    find("核对并重试")
    find("这一句干吗的？")
    capture("offline")
    tap("回到原文")
    tap("第 01 期")
    tap("设置  ·  API Key、更新和备份  →")
    find("已在本机保存密钥")
    find("本机今日尝试 1 / 20 次 · 北京时间零点重置")
    capture("settings")
    tap("删除密钥")
    tap("确认删除")
    find("保存并返回")
    shell("am", "force-stop", PACKAGE)
    device.start("removed")
    tap("问主编")
    find("设置 API Key")
    find("这一句干吗的？")
    print("PASS: protected field, store, process restart, decrypt, offline retry, retained draft and removal")


if __name__ == "__main__":
    if os.getenv("GITHUB_ACTIONS") != "true" or shell("getprop", "ro.kernel.qemu") != "1":
        raise SystemExit("Requires an isolated emulator")
    try:
        test()
    except Exception:
        capture("failure")
        print(shell("logcat", "-b", "crash", "-d", "-t", "40"))
        raise
