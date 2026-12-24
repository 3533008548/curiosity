# 好奇心

一份可以动手试的中文口袋杂志。首张卡片从一个 Python 小问题开始。两个人都没填姓名，为什么只有一个人会被叫作「匿名」？

**P0 已通过，P1 首张卡已完成。** NOP-AN00 已验证安装、离线读写、覆盖升级和拔线启动。离线试刊包含一张卡，分实验和对照两页。手机只显示已核对的输入和输出，没有 Python 解释器、模型调用或服务端依赖。测试记录只存在本机。

<img src="docs/p0/01-experiment.png" alt="切换输入的实验页" width="245"> <img src="docs/p0/05-B-upgraded.png" alt="升级后保留收藏的对照页" width="245">

以上为 API 35 模拟器实测截图。[自动化测试](https://github.com/3533008548/curiosity/actions/runs/51576129845)和[断网升级演练](https://github.com/3533008548/curiosity/actions/runs/51578830252)分别运行。

## 试读

1. 从同一次 [Android offline trial 构建](https://github.com/3533008548/curiosity/actions/workflows/android.yml)下载 `offline-trial`，从解压后的 `artifacts/` 取出 A、B 和 `verification.json`。这是临时调试包，只用测试数据。
2. 安装 A，点顶栏的「试刊 A」查看版本和设备信息。回到卡片，试试「缺少键」和「值为 None」，点代码里的 `get` 查看解释。
3. 点书签，向上滑到对照页，关闭进程后再打开。保留数据覆盖安装 B，点「收藏夹 → 继续阅读」，检查对照页和刚才选中的输入。

同一构建的两份 APK 共用调试证书。不同构建的证书可能不同，请成对保存。APK 不在 Git 历史中，CI 产物只保留 5 天。操作步骤和结果分别见[真机手册](docs/环境与真机验收.md)和[首轮验收记录](docs/P0验收记录.md)。

## 从源码构建

使用 JDK 21、Python 3.10+ 和提供 API 37.0 的 Android SDK。安装 Platform-Tools、Build-Tools 36.0.0，并设置 `ANDROID_HOME`。Gradle 版本、发行包校验和与依赖版本已写入工程。首次同步需要网络。

在项目根目录用 PowerShell 执行下列命令。如果这台机器使用项目本地的 `.tools/sdk`，先指定同一套缓存和调试签名目录。

```powershell
if (Test-Path .\.tools\sdk) {
    $env:ANDROID_HOME = "$PWD\.tools\sdk"
    $env:ANDROID_USER_HOME = "$PWD\.tools\android-user"
    $env:GRADLE_USER_HOME = "$PWD\.tools\gradle-home"
}
python -m unittest discover -s content -v
.\android\gradlew.bat -p android check
python android/gradle/test_boundaries.py
.\android\build_pair.ps1 -Sdk $env:ANDROID_HOME
```

`build_pair.ps1` 在 `artifacts/` 生成 A（1）和 B（2）。B 使用 Gradle 离线模式。脚本用 `apksigner` 和 `aapt` 检查签名、包名、版本、SDK 和权限，再生成两份包的 SHA-256。其他平台可参照 [CI 构建步骤](.github/workflows/android.yml)。单独测试刷卡模块可在 `android/` 下运行 `./gradlew :feature:feed:testDebugUnitTest`。

## 工程分工

| 目录 | 内容 |
| --- | --- |
| `android/app` | 装配业务入口、版本页、调试应用 ID |
| `android/core` | 内容与进度模型、读写接口、发行源接口、纸张样式 |
| `android/feature/feed` | 切换输入、函数解释、纵向翻页、收藏夹 |
| `android/data/local` | 内置卡片解析、Room 持久化、事件事务、版本 1 数据库结构 |
| `content` | 卡片 JSON 和直接运行 Python 的样题测试 |
| `docs` | [开发路线图](docs/开发路线图.md)、[模块与更新](docs/模块与更新.md)、设计参考和验收记录 |

修改已入库的卡片时须提高 `revision`。首轮只加载内置版本，不覆盖旧版本的收藏。下一阶段按路线图扩充离线内容包，测试跨卡切换与进度恢复。
