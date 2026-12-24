"""End to end with system dialogs on a disposable API 35 emulator only."""
import os
from pathlib import Path
import re
import time
import xml.etree.ElementTree as ET

import smoke_emulator as device

PACKAGE = "io.github.u3533008548.curiosity.pilot"
device.PACKAGE = PACKAGE
adb, shell, tap, find, capture = device.adb, device.shell, device.tap, device.find, device.capture
SETTINGS = "设置  ·  检查更新、主编和备份  →"


def nodes():
    shell("uiautomator", "dump", "/sdcard/ui.xml")
    return list(ET.fromstring(shell("cat", "/sdcard/ui.xml")).iter("node"))


def press(node):
    x1, y1, x2, y2 = map(int, re.findall(r"\d+", node.get("bounds")))
    shell("input", "tap", str((x1+x2)//2), str((y1+y2)//2))
    time.sleep(.6)


def system_button(*labels):
    for _ in range(4):
        for n in nodes():
            if (n.get("package") in {"com.google.android.packageinstaller", "com.android.packageinstaller",
                                    "com.android.permissioncontroller", "com.google.android.permissioncontroller"}
                    and n.get("text", "").lower() in labels and n.get("enabled") == "true"):
                press(n)
                return
        time.sleep(1)
    raise RuntimeError("Expected installer confirmation")


def settings():
    tap("第 01 期")
    tap(SETTINGS)


def ask(label):
    tap(label)
    tap("查看将发送的内容")
    find("发送前核对")
    tap("确认发送")


def version():
    return int(re.search(r"versionCode=(\d+)", shell("dumpsys", "package", PACKAGE))[1])


def test():
    for _ in range(120):
        if shell("getprop", "sys.boot_completed") == "1":
            break
        time.sleep(1)
    shell("input", "keyevent", "KEYCODE_WAKEUP")
    shell("wm", "dismiss-keyguard")
    adb("reverse", "tcp:18763", "tcp:18763")
    adb("install", "artifacts/p2/curiosity-0.2.0.apk")
    device.start("pilot-7")
    tap("值为 None")
    tap("收藏")
    settings()
    fields = [n for n in nodes() if n.get("class") == "android.widget.EditText"]
    press(fields[0])
    # A fresh, CI-only random value. No credentials or hierarchy captured.
    shell("input", "text", Path(".tools/p2/pairing").read_text().strip())
    time.sleep(.7)
    if "mInputShown=true" in shell("dumpsys", "input_method"):
        shell("input", "keyevent", "KEYCODE_BACK")
    tap("使用配对码")
    tap("←  返回")
    tap("←  返回阅读")
    tap('user.get("name", "匿名")')
    ask("带我走一遍")
    find("模拟答复 · 键存在，结果为 None")
    ask("只提示一点")
    find("模拟答复 · 同一行的续问")
    capture("01-thread")
    tap("回到原文")
    settings()
    tap("检查更新")
    tap("下载更新")
    find("查看来源权限")
    capture("02-permission")
    tap("取消")
    assert version() == 7
    # Consent is scoped to this disposable emulator. The following system package prompts
    # are still mandatory. First cancel, then try again and confirm.
    shell("appops", "set", PACKAGE, "REQUEST_INSTALL_PACKAGES", "allow")
    for accept in (False, True):
        tap("检查更新")
        tap("下载更新")
        find("包名、版本、摘要和签名均已核对")
        tap("安装更新")
        time.sleep(2)
        capture("04-confirm" if accept else "03-cancel")
        if accept:
            system_button("update", "install")
        else:
            system_button("cancel")
            time.sleep(1)
            assert version() == 7
            find("检查更新")
    for _ in range(20):
        if version() == 8:
            break
        time.sleep(1)
    assert version() == 8
    # PackageManager reports the new version while the installer may still be closing the old
    # process. Exercise the same cold open the reader performs after leaving that dialog.
    time.sleep(5)
    shell("am", "force-stop", PACKAGE)
    device.start("pilot-8")
    time.sleep(2)
    if not any(n.get("package") == PACKAGE for n in nodes()):
        raise RuntimeError("New application not in foreground following cold open")
    find("取消收藏")
    find("None")
    tap("问主编")
    find("模拟答复 · 同一行的续问")
    tap("回到原文")
    settings()
    find("升级已完成 · 版本和记录复核通过")
    capture("05-upgraded")
    print("PASS: two turns, missing permission, cancel, system install 7 -> 8, preserved history and postcheck")


if __name__ == "__main__":
    if os.getenv("GITHUB_ACTIONS") != "true" or shell("getprop", "ro.kernel.qemu") != "1":
        raise SystemExit("Requires an isolated emulator")
    try:
        test()
    except Exception:
        capture("failure")
        print(shell("logcat", "-b", "crash", "-d", "-t", "40"))
        raise
