# 好奇心

一份可以动手试的中文口袋杂志。第 01 期有 12 篇。可以删掉购物车里的一行代码，看愿望单会不会跟着变。也可以当一回汉代边塞的守卒，猜远处那块布在传什么信号。

**P1 · 0.1.3 离线测试版**　慢拖约八分之一页即可换篇，松手后卡片自动贴齐。从试刊 B 升级时保留第一张卡、已选输入和收藏。应用在本机保存阅读记录，不申请联网权限。所有实验按预先核对的结果播放。

<img src="docs/p1/04-copy.png" alt="删行对照" width="234"> <img src="docs/p1/05-beacon.png" alt="烽燧故事" width="234"> <img src="docs/p1/06-seats.png" alt="最后一张票" width="234">

以上为 API 35 模拟器实测画面。可查阅 [P1 验收记录](docs/P1验收记录.md)、[首轮设备记录](docs/P0验收记录.md)和[开发路线图](docs/开发路线图.md)。

## 怎么读

- 竖滑换篇，点右上方的「目录」直接跳转。长文会先滚动正文，回到这一篇时从标题开始显示。点书签保存当前卡片。「收藏夹」会显示上次的输入、步骤或展开状态。
- 代码区可以横滑、长按选词。点下划线看函数或运算符，点「看上下文」查看输入和关键代码。第 2 篇可以试删第 2 行，再并排对照结果。
- 第 4 篇用甲、乙两人的购票顺序演示重复出票。选「修复前」或「修复后」，向前或向后走一步，也可以直接看代码和结论。
- 三篇故事附有示意图。揭开答案后，可以长按出处复制网址。顶栏的「第 01 期」可以查看版本和设备信息。

## 试装和升级

本地交付物为 `artifacts/curiosity-P1.apk` 和同名 JSON 校验清单。安装前确认版本为 0.1.3（6）、应用 ID 为 `io.github.u3533008548.curiosity.debug`。这是独立的测试应用「好奇心 · 测试」，用测试签名构建，不存放正式私人档案。

手机已装试刊 B 或较早的 P1 测试版时，选择同一台开发机上同一测试证书签出的新包覆盖安装。**保留原应用及数据。** 签名不一致时停止，找回原测试证书。不要卸载来绕开冲突。

[GitHub 构建](https://github.com/3533008548/curiosity/actions/workflows/android.yml)中每次成功的主分支构建都会生成 `offline-trial`，保留 5 天。取出其中的 `artifacts/` 即可。在空白测试设备上可直接安装 P1，或先安装同一批次的 B 验证升级。各次 CI 与本地的测试证书可能不同。

## 从源码构建

使用 JDK 21、Python 3.10+、Node.js 24、Android SDK Platform 37.0、Platform-Tools 和 Build-Tools 36.0.0。设置 `ANDROID_HOME`。首次同步需要网络。项目已提交 Gradle Wrapper、锁文件和 Room 两版结构。

在项目根目录用 PowerShell 执行下列命令。使用本地 `.tools/sdk` 的开发机需要继续使用原来的 Android 用户目录，以保留测试签名。

```powershell
if (Test-Path .\.tools\sdk) {
    $env:ANDROID_HOME = "$PWD\.tools\sdk"
    $env:ANDROID_USER_HOME = "$PWD\.tools\android-user"
    $env:GRADLE_USER_HOME = "$PWD\.tools\gradle-home"
}
python -m unittest discover -s content -v
.\android\gradlew.bat -p android check
python android/gradle/test_boundaries.py
.\android\build_issue.ps1 -Sdk $env:ANDROID_HOME
```

已有本地 B 包时，给最后一条命令加上 `-Previous .\artifacts\curiosity-B.apk` 核对升级路径。依赖缓存就绪后可再加 `-Offline`。构建脚本用 Release 构建类型和显式的 `-PdeviceTrial=true` 生成不可调试的测试包，再核对签名、版本、权限及全部 12 篇正文。常规 Release 不会沿用这套调试签名。其他平台参见 [CI 步骤](.github/workflows/android.yml)。

## 工程分工

| 目录 | 内容 |
| --- | --- |
| `android/app` | 组装入口、版本页、测试应用 ID |
| `android/core` | 内容与进度模型、读写接口、发行源接口和视觉样式 |
| `android/feature/feed` | 纵向阅读、代码实验、售票推演、故事插图、目录和收藏夹 |
| `android/data/local` | 离线包解析、Room 迁移、每篇进度和操作记录 |
| [content](content/) | 目录、稿件、来源和三种语言的独立校验 |
| [docs](docs/) | [模块边界](docs/模块与更新.md)、[真机手册](docs/环境与真机验收.md)、设计参考和验收记录 |

单独测试刷卡模块可在 `android/` 执行 `./gradlew :feature:feed:testDebugUnitTest`。首期保留试刊 B 的原始 JSON。修改已入库的正文时须提高 `revision`，在发行新修订前需先处理旧版收藏的访问路径。
