# Lumen Calc

**一个安静、顺手、什么都能算的计算器 / 草稿白板 / 背单词应用。**

A calm, offline calculator with formula presets, a handwriting scratchpad and a spaced-repetition vocabulary trainer — built with Kotlin and Jetpack Compose (Material 3).

[![Android](https://img.shields.io/badge/Android-7.0%2B-3ddc84?logo=android&logoColor=white)](https://developer.android.com)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.3-7f52ff?logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285f4)](https://developer.android.com/jetpack/compose)
[![License](https://img.shields.io/badge/License-MIT-1e5b46)](LICENSE)

## ✨ 特性

- **计算器**：标准 / 科学模式、实时预览、历史记录（回填 / 删除）、内存键 MC/MR/M+/M−、复制粘贴、分数与 π 倍数备选结果、拍照识别算式（离线 OCR）
- **预设与工具**：25 个几何 / 实用公式（圆、圆柱、球、圆锥、长方体、勾股、扇形、折扣、单利、BMI、小费分账、单价……），π 精度 8 档可选；单位换算（长度 / 面积 / 体积 / 质量 / 温度 / 数据大小）；文本计算器；函数图像；程序员模式（进制 / 位运算）
- **草稿纸 / 白板**：单指书写、双指缩放平移、多页与无限画布、橡皮擦、笔粗、图形自动摆正、框选移动 / 复制 / 删除、场景书签、便利贴、OCR 识字、PNG / PDF 导出
- **背单词**：自建词库、间隔重复（Again / Hard / Good / Easy）、填空卡、例句、TTS 发音、跟读练习、选择 / 拼写 / 听音三种测验、分组 / 收藏 / 错词、每日目标 / 连续打卡 / XP 成就、Anki `.apkg` 与 CSV 导入导出、桌面小组件
- **时钟与待办**：时钟中心含番茄钟、计时器（秒表 + 计次）、倒计时（30 秒–30 分钟预设）、世界时钟、纪念日倒数；支持专注背景声（白噪音 / 节拍器）、后台完成通知、今日统计（番茄 / 专注分钟 / 完成待办 / 复习单词）；待办清单支持从待办一键带入番茄钟并累计专注时长
- **个性化**：圆润 / 方正两种 UI 风格（可单独开关按键描边）、5 套配色（含 Material You 跟随壁纸）、3 档字号、深 / 浅 / 跟随系统主题、25 款可切换字体（含像素字与中文像素字），带粗细的字体可用滑条调字重
- **系统整合**：桌面快捷方式、快捷设置磁贴、每日提醒、桌面小组件、JSON 备份 / 恢复、横屏 / 平板双栏

> 应用**不申请网络权限**，所有数据保存在本机。OCR / 朗读 / 跟读使用系统或内置的离线能力。

功能总表见 [docs/功能表.md](docs/功能表.md)，可视化宣传页见 [docs/宣传页.html](docs/宣传页.html)。

## 📱 下载

- **Release**：在仓库的 Releases 页面下载最新 APK（`app-debug.apk` 或签名的 release 包）。
- 也可以自行构建（见下）。

环境要求：Android 7.0（API 24）及以上；targetSdk 36。

## 🛠 构建

需要 JDK 17、Android SDK（Platform 36、Build-Tools 36.0.0）。

```bash
git clone https://github.com/NeF6/lumen-calc.git
cd lumen-calc
./gradlew :app:assembleDebug
# 产物：app/build/outputs/apk/debug/app-debug.apk
```

或使用 Android Studio（Ladybug 及以上，AGP 9.0.1 / Gradle 9.1.0）。

> 在 ARM64（aarch64）Linux / Termux 上构建时，AGP 自带的 x86_64 `aapt2` 无法运行，可参考 [docs/DEVELOPMENT.md](docs/DEVELOPMENT.md) 的替换说明。

## 🧱 技术栈

- Kotlin 2.3 · Jetpack Compose · Material 3（Compose BOM 2026.03.01）
- 单 Activity + Compose 状态驱动界面，`AnimatedContent` 页面转场
- 自研递归下降表达式解析器（标准 / 科学计算）
- 简化 SM-2 间隔重复调度；`SharedPreferences` + JSON 本地存储
- ML Kit Text Recognition（离线 OCR，内置模型）
- Android `TextToSpeech` 与 `RecognizerIntent`（发音 / 跟读）
- AlarmManager 提醒（可选）、AppWidget、FileProvider、Quick Settings Tile

## 🗂 项目结构

```
app/src/main/kotlin/com/lumen/calc/
  MainActivity.kt   入口，启用 edge-to-edge，读取快捷方式参数
  Theme.kt          配色（5 套）、字号、圆润 / 方正形状令牌、字体
  Fonts.kt          25 款字体的资源映射与 FontFamily 缓存
  Calc.kt           表达式解析、公式预设、单位换算、文本计算、函数求值
  App.kt            引导、主界面（悬浮底栏 / 双栏）、计算器、预设、草稿纸、设置
  Words.kt          背单词（SM-2、卡片 / 测验 / 词库、CSV / Anki 导入、TTS、跟读）
  Scratch.kt        草稿纸与便利贴的 JSON 存储
  Ocr.kt            ML Kit 文字识别封装
  Reminder.kt       提醒 AlarmManager、开机接收器、桌面小组件
  Backup.kt         JSON 备份 / 恢复
  Tile.kt           快捷设置磁贴
  Words.kt / ...
app/src/main/res/font/    打包的 25 款字体
docs/                     功能表、宣传页、开发说明
licenses/fonts/           各字体原始许可证（OFL / CC0 / MIT）
```

## 🔤 字体与第三方许可

随应用打包的 25 款开源字体（Abel、Kelly Slab、Stalinist One、Nova Mono、Rationale、Kode Mono、Poiret One、Wire One、Turret Road、Josefin Sans、Jost、League Spartan、Dosis、Italiana、F1.8、F5.6、FA-1、Hooskai Chamfered Square、Source Code Pro、Z Labs Pixel 12px、Z Labs RoundPix 16px / 12px、Terrarum Sans Bitmap、Mno16、Micro 5）遵循各自原始许可，许可证全文见 [licenses/fonts/](licenses/fonts/)。

其他第三方组件（Jetpack Compose、ML Kit 等）说明见 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)。

## 📄 License

代码以 [MIT License](LICENSE) 发布。字体与第三方依赖按各自许可使用（见上）。

## 🤝 参与

欢迎 Issue 和 PR：可以提交 bug、新的公式预设、单位类别、语言翻译或 UI 细节改进。请保持代码风格与现有 Compose 设计令牌一致；提交前至少保证 `./gradlew :app:assembleDebug` 通过。


## v2.1 字体更新

- 新增 5 款字体：F1.8、F5.6、FA-1（Sora Sagano）、Hooskai Chamfered Square（可变字重 100–900）、Source Code Pro（7 个静态字重）。
- 原有可变字重字体 Josefin Sans / Jost / League Spartan / Dosis 也支持粗细滑条；Kode Mono、Turret Road 扩展为多字重静态家族。
- 设置 → 字体：当前字体支持粗细时显示字重滑条，每个字体独立记忆所选字重；字体选择页显示“粗细 100–900”之类标签。
- 字体总数 25 款；许可文件在 `licenses/fonts/`。


## v2.2 更新

- 新增「专注」番茄钟：专注/短休/长休、可调时长、圆环进度、开始/暂停/重置、结束提示音、今日完成番茄数、实时时钟。
- 新增「待办」清单：添加/编辑/删除/勾选、全部/未完成/已完成筛选、清除已完成、进度条；数据纳入 JSON 备份。
- 界面风格新增「按键描边」开关：圆润/方正之外可独立选择按键带描边或无描边。
- 修复与加固智能功能：拍照识别算式新增**拍照 / 相册**两个入口、结果行筛选与校验、失败/识别中状态提示；ML Kit 识别失败会显示原因；TTS 发音与跟读在引擎/服务不可用时给出明确提示，并自动回退到英式英语。
- 底部导航改为 7 个自适应图标（新增专注、待办）。


## v2.3 更新

- 时钟中心：底栏时钟图标内新增「计时器（秒表）」与「倒计时」，与番茄钟并列切换；顶部实时时钟。
  - 秒表：开始 / 暂停 / 重置 / 计次，分:秒.百分秒精度，计次列表（差值 + 累计）。
  - 倒计时：30 秒 / 1 / 3 / 5 / 10 / 15 / 30 分钟预设，暂停 / 继续 / 重置，结束提示音与提示语。
- 番茄钟、秒表、倒计时状态提升到主界面：切换标签后继续计时，结束时仍有提示音。
- 修复底栏时钟图标的辨识问题：改用简洁圆形时钟表盘图标，去掉容易与文字/其他图标混淆的顶部把手；底栏标签改为「时钟 / Clock」。
- 计时/专注/待办数据仍然本地保存并纳入 JSON 备份。


## v2.3.067 更新

- 修复拍照识别算式 / 草稿纸识字：release 关闭 R8 混淆与资源压缩（R8 导致 ML Kit 内部返回空对象），并补充 ML Kit keep 规则；保留相机/相册两个入口与识别失败提示。
- 时钟页进度环性能优化：改用毫秒级状态 + 逐帧 tick，圆环在绘制阶段读取进度；秒表读数拆为独立小组件，避免整页重组造成卡顿。
- 底栏自动收起时间可在设置中调节（0–30 秒，0 = 常驻）。
- 时钟页新增：世界时钟、纪念日倒数、专注背景声（白噪音 / 节拍器）、今日统计卡、后台完成通知。
- 待办与番茄钟联动：待办行点「专注」带入番茄钟，完成后累计待办专注分钟；待办完成时间用于今日统计。
- 新增桌面快捷方式：时钟、待办。
- 新增 `lumen_events` 数据并纳入备份；新增 `TimerAlarmReceiver` 后台提醒接收器。


## AI 附加版（10.1.2.10）

同一仓库里还有一个可选的 **AI 版**（独立包名 `com.lumen.calc.ai`，可与普通版同时安装）。10.1.1 因输入框被键盘遮挡、缺少附件功能已删除，由 10.1.2 替代：

- 新增 **AI 助手** 标签页：自带 API Key（BYOK）的 OpenAI 兼容聊天客户端
- 流式回复（SSE）、本地保存对话、多轮上下文、系统提示词
- **输入框随键盘抬升**（imePadding + 键盘弹出自动滚到最新消息），输入时始终能看到自己写的内容
- **发送图片 / 文件**：图片压缩后以 vision 输入发送（需模型支持图片）；txt / md / csv / json / 代码 / docx 会提取文字后随消息发送
- 设置内提供 DeepSeek / OpenAI / OpenRouter / Ollama / LM Studio 快捷预设，可填写任意兼容的 Base URL 与模型
- 仅 AI 版声明 `INTERNET` 权限；普通版继续保持完全离线、不申请网络权限
- 支持局域网 `http://` 端点（Ollama / LM Studio），公网服务请使用 https
- API Key 只保存在应用私有 SharedPreferences（不参与 JSON 备份导出）

```bash
./gradlew :app:assembleStandardRelease   # 普通版 2.3.067.10
./gradlew :app:assembleAiRelease         # AI 版 10.1.2.10
```

AI 对话通过标准 `/chat/completions` 接口实现，不依赖特定厂商；你想要接入 DSH Go、Ollama、LM Studio 等任何暴露 OpenAI 兼容接口的服务，只要在设置里改 Base URL / 模型 / Key 即可。


## v2.3.067.10 / AI 10.1.2.10

- 时钟页「背景声」替换为「白噪音」文件夹里的三首原始音频：**海浪 / 篝火 / 雷雨**（完整时长、循环播放），选项即文件名，另有「关」。
- 三首音频来自用户提供的 DSH-Go/白噪音 文件夹（MP3 原样打包，仅剥离封面图片流），并按响度做了播放音量平衡。
- 普通版 2.3.067.10（versionCode 12）；AI 版 10.1.2.10（versionCode 10110）。


## AI 10.2.0

- New chat UI modeled on a minimal assistant app: top menu / model pill / new-chat buttons, bottom pill input with + attachment sheet (Photo / File) and circular send/stop button, model & reasoning menu, provider management screens.
- Multi-provider management (add / edit / delete / switch) with name, Base URL, API key, model list, and Compatibility mode (sends System instructions as User messages). Optional reasoning effort (Off / Low / High / Max) sent as `reasoning_effort` only when enabled.
- Multiple saved conversations: history sheet (left menu) to switch / delete / start new; titles auto-generated; messages persist locally.
- **Tool calling** (OpenAI-compatible `tools`): the assistant can control the app:
  - `create_vocabulary` — create words with meaning, part of speech (`pos`, new field in the vocabulary trainer) and group tag (Unit1, Unit2 …); duplicates in the same group are skipped.
  - `create_todos` — create to-do items from homework sheets or task lists.
  - `plot_function` — plot `y = f(x)` using the app's graph function: a small graph card appears in chat with an “Open graph” button that jumps to Presets → Graph with the expression filled in.
  - `calculate` — evaluate expressions with the app's calculator engine.
- Images are sent as vision input (`image_url` data URL); text/`docx` files are extracted as text. Tool calling and vision require a model that supports them; clear HTTP error hints are shown otherwise.
- Version 10.2.0 (versionCode 10200) for the AI flavor. Not pushed to GitHub as requested.


## AI 10.2.1

- Show model reasoning when the endpoint returns `reasoning_content` / `reasoning` / `thinking`: a collapsible “Reasoning / 思考过程” card appears above the assistant bubble (expanded while streaming, auto-collapsed after completion; click to toggle). Saved with the conversation.
- The model/provider/reasoning dropdown now uses the app theme (surface colour, outline border, app corner tokens) instead of the default lavender Material menu.
- Models that do not return reasoning fields simply show no reasoning card.


## v2.3.068 / AI 10.3.0

### Shared
- Settings → Backup redesigned as theme cards with a right-side action button (Export / Import) instead of plain text buttons.
- Graph page supports multiple functions at once: add/remove curves (up to 6), each row has a colour dot to cycle colours; tap readout lists every curve; bracket inputs `[ ]` are normalised.
- New widgets: To-do list, Event countdown, Focus quick-start (starts a pomodoro directly). New "Start focus" launcher shortcut.
- Clock → Stats panel: 7-day bar charts for pomodoros, focus minutes, reviewed words and completed to-dos.
- To-do calendar view: month grid with per-day task counts; tap a day to filter tasks created/completed that day.
- Vocabulary: new part-of-speech (pos) field shown on cards/list and editable; "Dictation" CSV export.

### AI 10.3.0
- Write confirmation + Undo bar; per-tool permission switches (Tools & permissions screen); privacy mode (no saved history); API keys encrypted with Android Keystore; provider "Test & fetch models" (`GET /models`).
- Voice input (mic) + "Read aloud" TTS; quick prompt templates; camera capture + built-in OCR fallback when the model rejects image input.
- Conversation history: search, long-press rename / pin / export-share / delete; approximate token counter; automatic context trimming.
- New tools: get_vocabulary, update_vocabulary_word (example/memory tips), get_todos, get_stats, create_event, convert_unit, date_calc, create_sticky_note; create_todos supports subtasks (indented lines).
- AI graph output now supports multiple curves with distinct colours, shown in chat and opened together in Presets → Graph.


## v2.3.075 / AI 10.4.0

- **APK size**: white-noise ambience tracks re-encoded from 126 MB MP3 to 48 kbps mono AAC (~59 MB); durations unchanged. Release APK drops from ~182 MB to ~115 MB.
- **Automated tests**: JUnit tests for CalcEngine precedence/functions/bracket expressions/curve domain boundaries, WordSrs scheduling, and all AI tool schemas; CI now runs `testStandardDebugUnitTest` and `testAiDebugUnitTest`.
- **AI details**: provider deletion now uses the red confirmation + 10 s undo flow; real token usage read from API `usage` (with `stream_options` fallback); automatic fallback when an endpoint rejects tool calling; one-time retry for network/timeout errors; local extractive summary of trimmed older messages; message long-press copy, Copy / Edit / Retry buttons, and token usage shown under assistant messages.
- **To-do**: optional due date (YYYY-MM-DD) in edit dialog, shown in list, included in calendar day filtering; AI `create_todos` accepts `due`.
- Kept unchanged for upgrade compatibility: debug signing key, R8 disabled (ML Kit OCR stability), backup rules and cleartext policy.


## v2.3.077 / AI 10.5.0

- AI: input composer now descends together with the auto-hiding bottom dock (keyboard IME stays decoupled).
- AI: multiple photos/files per message (multi-select picker, multiple image parts, OCR fallback for all images, file text combined).
- AI: voice call mode (phone button top-right): listening → sends to AI → speaks reply → automatically listens again; uses system speech recognition + TTS.
- AI media tools: show_image/show_video (plus Markdown image/video URLs are auto-displayed), generate_image/generate_video via current provider's OpenAI-compatible `/images/generations` and `/videos/generations` (image/video model fields in provider edit), local export_function_image (PNG) and animate_function (in-chat function animation).
- Words: unit management (create units, unit selection in add/edit, unit filter chips); AI still writes Unit1/Unit2 tags.


## v2.3.078 / AI 10.5.1

- AI HTTP errors: 401 / 403 / 404 / 413 / 429 / 400 / 5xx now have separate messages, and the provider response body is shown (truncated) so 403 is no longer misreported as an invalid API key.
- Vision compatibility fallbacks: a 401 stops immediately; then network retry (once), image request retried without tools, without `stream_options`, single-image fallback, then built-in OCR text fallback. If all fail, the provider error details remain visible.
- Optional vision model in provider settings: when images are attached and a vision model is configured, it is used automatically; otherwise the current model is used.
- Images are compressed harder (max 1280px, lower JPEG quality tiers) and attachment limits apply (max 6 images / 8 attachments per message).


## v2.3.078 / AI 10.6.0 — AI math features

- Photo solve: new "拍照解题" quick prompt launches the image picker and asks AI to transcribe, explain step by step and verify with calculate.
- Function graph: a/b parameter sliders; Analyze button computes extrema, intersections, definite integral and derivative; tap readout shows y and y'; extrema/intersection markers are drawn. (MP4 export is not implemented; local animate_function plays inside chat.)
- AI math error book: add_math_problem/get_math_problems tools; Math error book screen from the model menu (delete with confirm + 10 s undo); AI can create variant questions from it.
- Solution report PDF: export current chat as PDF from the model menu; common LaTeX fractions/superscripts/commands are converted to readable Unicode math in assistant bubbles and PDF.
- Geometry/statistics tools: geometry_calc (rectangle/triangle/circle/trapezoid/cuboid/cube/cylinder/cone/sphere) and statistics_calc (count/sum/mean/median/min/max/range/variance/stddev), plus existing unit conversion; quick prompt for word problems.
- Oral arithmetic: quick prompt sets up a one-question-at-a-time drill using calculate; combine with the AI voice call button.
- Scratchpad OCR: recognized text dialog now extracts an expression and has Calculate / Graph / Ask AI buttons that jump to the calculator, function graph or AI input.
- Backup now includes the math error book.


## v2.3.080 / AI 10.6.2 — custom fonts

- Settings → Typeface: "Import font" lets users pick a `.ttf` / `.otf` file (up to 40 MB). The file is validated and copied into app-private storage; the font appears in the list with an "Imported" tag and is selected immediately.
- Imported fonts can be deleted from the same sheet (× button) with the standard red confirmation + 10-second undo; deleting the currently selected font falls back to System.
- Imported fonts are stored locally only (not in the JSON backup).
