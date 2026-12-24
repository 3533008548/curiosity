# 好奇心

一份可以动手试的中文口袋杂志。第 01 期有 12 篇。可以删掉购物车里的一行代码，看愿望单会不会跟着变。也可以当一回汉代边塞的守卒，猜远处那块布在传什么信号。

**P2 · 0.2.2 试用版**　[用手机下载 APK](https://github.com/3533008548/curiosity/releases/download/v0.2.2/curiosity-0.2.2.apk) · [发行说明与文件校验](https://github.com/3533008548/curiosity/releases/tag/v0.2.2) · [P2 验收记录](docs/P2验收记录.md)

手机可以独立阅读、追问和检查更新。12 篇内容和实验都可以离线使用。只有确认发送追问时，才用你在手机上填写的 API Key 联系 DeepSeek。

<img src="docs/p1/04-copy.png" alt="删行对照" width="234"> <img src="docs/p1/05-beacon.png" alt="烽燧故事" width="234"> <img src="docs/p1/06-seats.png" alt="最后一张票" width="234">

以上是 P1 阅读界面在 API 35 模拟器上的画面。参见 [P1 验收记录](docs/P1验收记录.md)、[首轮设备记录](docs/P0验收记录.md)和[开发路线图](docs/开发路线图.md)。

## 手机上安装和更新

<img src="docs/p2/download-0.2.2.png" alt="扫码下载 GitHub Releases 的 0.2.2 APK" width="188">

扫码直接下载 0.2.2。若应用内检查更新遇到 GitHub 限流，可稍后再试，或从手机浏览器进入[最新发行页](https://github.com/3533008548/curiosity/releases/latest)下载 APK。

1. 手机浏览器打开上面的 APK 链接。Android 8.0 及以上可试用。已经装了 0.2.0 或 0.2.1 时，点「更新」覆盖「好奇心 · 试用」，**保留原应用和数据**。签名冲突时停止安装。P1「好奇心 · 测试」使用独立包名。
2. 这次跨到 0.2.2 要从浏览器打开 APK。系统如询问安装来源，核对发起安装的应用和文件。无需关闭全局安全防护。
3. 今后在「第 01 期 → 设置 → 检查更新」从 GitHub 获取新版本。应用检查包名、版本、文件大小、摘要和签名，安装还需本人确认。
4. 在设置中可导出和恢复阅读备份。明文 JSON 包含阅读记录、收藏、对话和草稿，请保存在可信位置。恢复会替换现有记录。API Key 单独保存在本机，不在导出范围内。

## 问主编

- 点一行代码或「问主编」，点「设置 API Key」，粘贴你自己的 [DeepSeek API Key](https://platform.deepseek.com/api_keys) 后点「保存并返回」。只填密钥本身。可以在设置里更换或删除。
- 保存时只做格式检查和本机加密。选择一种讲法或输入问题，点「查看将发送的内容」。核对当前实验、问题和最多两轮前文后，再点「确认发送」。首次发送才验证密钥。
- 追问走手机网络，按个人 API 账户计费。本机按北京时间每天最多尝试 20 次，失败和重试也记次数。次数限制无法保证账单金额。请勿在提问框中填写密钥或私人资料。[DeepSeek 开放平台隐私政策](https://cdn.deepseek.com/policies/zh-CN/deepseek-open-platform-privacy-policy.html)
- 试试第 2 篇的第 2 行。先问「这一句干吗的」，再问「删了会怎样」。切换输入、步骤或行号会分开保存对话。离线或中断时可以保留草稿，回到原文。

## 怎么读

- 竖滑换篇，点右上方的「目录」直接跳转。长文会先滚动正文，回到这一篇时从标题开始显示。点书签保存当前卡片。「收藏夹」会显示上次的输入、步骤或展开状态。
- 代码区可以横滑、长按选词。点下划线看函数或运算符，点「看上下文」查看输入和关键代码。第 2 篇可以试删第 2 行，再并排对照结果。
- 第 4 篇用甲、乙两人的购票顺序演示重复出票。选「修复前」或「修复后」，向前或向后走一步，也可以直接看代码和结论。
- 三篇故事附有示意图。揭开答案后，可以长按出处复制网址。顶栏的「第 01 期」可以查看版本和设备信息。

## 从源码构建

使用 JDK 21、Python 3.10+、Node.js 24、Android SDK Platform 37.0、Platform-Tools 和 Build-Tools 36.0.0。设置 `ANDROID_HOME`。首次同步需要网络。项目已提交 Gradle Wrapper、锁文件和 Room 三版结构。

在项目根目录用 PowerShell 执行下列命令。构建、测试和签名均无需 DeepSeek 密钥。

```powershell
if (Test-Path .\.tools\sdk) {
    $env:ANDROID_HOME = "$PWD\.tools\sdk"
    $env:ANDROID_USER_HOME = "$PWD\.tools\android-user"
    $env:GRADLE_USER_HOME = "$PWD\.tools\gradle-home"
}
python -m unittest discover -s content -v
.\android\gradlew.bat -p android check
python android/gradle/test_boundaries.py
python android/build_pilot.py
```

首次本地构建在 Git 忽略的 `.tools/p2/` 生成独立试用签名。请私下妥善备份签名与口令。新生成的签名无法覆盖 GitHub 发行版。已有 0.2.1 安装包时，可在最后一条命令加 `--previous artifacts/p2/next.apk` 验证同签升级条件。依赖已缓存时可加 `--offline`。

输出在 `artifacts/0.2.2/`。首发文件只有 `curiosity-0.2.2.apk` 和 `update.json`，本地校验记录为 `verified.json`。应用 ID 为 `io.github.u3533008548.curiosity.pilot`，版本号为 9。[GitHub Actions](.github/workflows/android.yml) 使用临时签名和断网模拟器，保留测试证据。日常安装请从 Releases 下载同签名 APK。

## 工程分工

| 目录 | 内容 |
| --- | --- |
| `android/app` | 组装入口、版本页、密钥设置和阅读备份 |
| `android/core` | 内容、进度和会话模型，读写与更新接口，视觉样式 |
| `android/feature/feed` | 纵向阅读、代码实验、售票推演、故事插图、目录和收藏夹 |
| `android/feature/editor`、`android/feature/update` | 追问与预览，检查版本、下载和安装 |
| `android/data/local` | 离线包解析、Room 迁移、阅读进度、会话和备份 |
| `android/data/remote`、`android/data/release` | 设备密钥、DeepSeek 流式回答和限次，GitHub 发行附件、签名校验及系统安装器 |
| [content](content/) | 稿件、来源、三种语言的独立校验、主编提示与 12 个追问样题 |
| [docs](docs/) | [模块边界](docs/模块与更新.md)、[真机手册](docs/环境与真机验收.md)、设计参考和验收记录 |

单独测试刷卡模块可在 `android/` 执行 `./gradlew :feature:feed:testDebugUnitTest`。首期保留试刊 B 的原始 JSON。修改已入库的正文时须提高 `revision`，在发行新修订前需先处理旧版收藏的访问路径。
