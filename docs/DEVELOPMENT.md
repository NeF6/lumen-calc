# 开发说明（Development）

## 标准环境

- JDK 17（`JAVA_HOME` 指向 JDK 17）
- Android SDK：Platform 36、Build-Tools 36.0.0、Platform-Tools
- Gradle 9.1.0（仓库自带 wrapper）、AGP 9.0.1、Kotlin 2.3.20
- Compose BOM 2026.03.01 / Material3 1.4.0

```bash
./gradlew :app:assembleDebug
# 或
./gradlew :app:assembleRelease
```

`app/build.gradle.kts` 中 release 目前复用 debug 签名，方便直接安装；上架请换成自己的 keystore。

## 在 ARM64 手机 / Termux 上构建

AGP 从 Maven 拉取的 `aapt2` 是 x86_64 二进制，在 aarch64 设备上会报 `Exec format error`。仓库中构建所用的可行做法（需要自行准备）：

1. 从 Termux 仓库下载 arm64 的 `aapt2`（例如 `aapt2_16.0.0.4-4_aarch64.deb`），并准备其依赖（libfmt、libprotobuf、libabseil、libc++_shared 等）。
2. 因为它是 Android bionic 二进制，在本机通过 `/system/bin/linker64` 启动：
   ```bash
   export LD_LIBRARY_PATH=/opt/termux-prefix/data/data/com.termux/files/usr/lib
   exec /opt/termux-prefix/data/data/com.termux/files/usr/bin/aapt2 "$@"
   ```
   把这段写成名为 `aapt2` 的包装脚本（例如 `/usr/local/lib/android-aapt2/aapt2`）。
3. 在 `~/.gradle/gradle.properties` 中设置：
   ```properties
   android.aapt2FromMavenOverride=/usr/local/lib/android-aapt2/aapt2
   ```
4. 构建时忽略链接器关于 `ld.config.txt` 的 warning 即可。

其他注意：

- 手机内存有限，建议 `--no-daemon` 并在 `gradle.properties` 使用 `org.gradle.jvmargs=-Xmx1536m`。
- 首次构建会下载 ML Kit 等依赖；未内置 Gradle 发行版时不要用 `./gradlew`（会从外网下载 Gradle），可直接使用本机已安装的 `gradle` 命令。

## 发布检查清单

- [ ] `./gradlew :app:assembleDebug` 通过
- [ ] 手动验证：计算器（含科学）、预设与单位换算、草稿纸（缩放 / 多页 / 导出）、背单词（卡片 / 测验 / 导入）
- [ ] 更新 `versionName` / `versionCode`
- [ ] 更新 `docs/功能表.md` 与 `docs/宣传页.html`

## 数据存储位置（应用私有）

- `lumen_prefs`：语言、字体、主题、配色、风格、字号、π 精度、震动、提醒开关、每日目标等
- `lumen_words`：单词 JSON、学习日志、每日目标、XP、测验统计
- `lumen_scratch`：草稿页、便利贴 JSON
- `lumen_history`：计算历史
- 导出的草稿 PNG/PDF 位于应用 cache 的 `shared/`（通过 FileProvider 分享）
