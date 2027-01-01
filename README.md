# HerdrAndroid

**HerdrAndroid** 是面向开发者的 Android 远程 AI Agent 牧群管理与交互工作台。

它通过加密 SSH 通道连接运行在桌面或服务器上的 `herdr-core`（`hc connect`），让你在手机上像管理收件箱一样实时巡检多台主机、多个并发运行中的 AI Agent（支持 `antigravity` / `agy`、`codex`、`claude`、`pi` 及普通 `shell`），并在需要时一键审批、追问或接管终端——既支持局域网/公网直连，也内置**不占用 Android 系统 VPN 槽位**的用户态 ZeroTier 组网能力。

---

## 典型使用场景

- **离开工位时巡检与审批 Agent 牧群**：将所有运行中的 Agent 按紧急程度自动分诊，优先浮现阻塞审批（`BLOCKED`）与报错（`ERROR`）会话，直接在卡片上快捷回复，或点进工作台完成多选/确认操作。
- **移动端舒适阅读与 `/btw` 旁路追问**：无需在小屏上硬啃滚动的原始终端字符——在面向手机优化的**结构化阅读模式**中折叠思考与工具调用步骤、查看 Markdown 与代码 Diff，随时通过原生 `/btw` 卡片发起旁路追问，或附加手机相册截图一起提交给远端 Agent。
- **跨网络无缝接入且不与系统代理冲突**：借助内置用户态 `libzt`（ZeroTier）协议栈与自定义 Planet 支持，在蜂窝网络或外网环境下直接连回内网开发机，同时保留手机上原有的系统 VPN / 代理配置。
- **多端协作零误触**：默认以 `OBSERVE`（只读观看）模式接入，严格保留桌面端原有终端尺寸并锁定按键输入；确认需要干预时再一键切换到 `TAKEOVER`（接管）模式发送指令、快捷键或调整终端尺寸。

---

## 核心功能亮点

### 1. 牧群收件箱与拓扑管理（Fleet）

- **四级状态分诊**：依据远端 Agent 状态自动归类为 `URGENT`（`BLOCKED` / `ERROR`）、`READY`（未阅 `DONE`）、`WORKING` 与 `QUIET`（`IDLE` / 已阅完成轮次），支持按状态筛选与标记已阅。
- **父子 Agent 树状拓扑**：自动还原多 Agent 协作时的父子派生层级（如主 Agent 与子代理 `partner` / 跨机节点 `linux-node/t7`），清晰展示工作目录、轮次与状态摘要。
- **卡片快捷处理与离线演示**：支持在牧群列表直接查看摘要与触发快捷回复；内置 `PreviewDemoConnectionController`，未配置远端主机时亦可体验完整拓扑与工作台交互。

### 2. Agent 工作台与交互卡片（Workbench）

- **结构化阅读模式 ⇄ 原始终端模式**：
  - **结构化阅读模式（Reader Mode）**：由 `StructuredTerminalReader` 针对 `antigravity`/`agy`、`codex`、`claude`、`pi` 及普通 `shell` 的终端输出方言进行语义解析，将思考过程与工具调用（读取、编辑、命令、检索、子代理）折叠分组，支持 Markdown、代码块、表格与 Diff 渲染。
  - **增量 `.jsonl` 旁路读取**：`RemoteTranscriptSidecar` 复用现有 SSH 连接的只读 SFTP 通道，以字节偏移量增量读取 `agy` / `codex` / `claude` 的 `.jsonl` 会话记录，不在远端执行额外脚本或写入临时文件。
  - **原始终端模式**：提供 ANSI 解析、扩展快捷键条与中英文 IME 输入支持，可按需自动隐藏顶部工具栏以最大化视口。
- **原生交互卡片与闭环按键序列**：
  - 自动识别 Antigravity（`agy`）的 `AskQuestion`（单选、多选、自由输入、多题切换）、权限审批弹窗、`/btw` 旁路快问卡片，以及 `/model`、`/effort`、`/diff`、`/resume`、`/rewind` 等 Slash 交互面板，转换为移动端原生卡片操作。
  - 内置 `TerminalSequenceCoordinator`，支持多步按键序列闭环执行、实时步骤进度展示与随时中止。
- **输入、排队与图片附件**：
  - 支持 `OBSERVE`（只读防误触、保远端尺寸）与 `TAKEOVER`（接管输入、快捷键与尺寸调整）模式切换，断开附着仅发送 `CLOSE` 帧而不会终止远端进程。
  - 支持按终端隔离维护草稿与待发指令队列（`TerminalComposerStateMachine`）。
  - 支持从相册选取图片上传附件（`ImageUploadPreparer` 自动处理 EXIF 方向并按 2048px 上限压缩，满足 `terminal.put` 的 8 MiB 原始字节限制）。

### 3. 连接、组网与安全配置（Connection & Security）

- **多平台 SSH 直连与 HC Generation 1 协议**：
  - 支持 Windows（原生 OpenSSH → `hc.exe connect`）、Linux / macOS（SSH → `hc connect`）及自动探测模式。
  - 通过无 PTY 的 SSH `exec` 通道避免 Shell 横幅污染，承载二进制帧多路复用协议（`DATA`、`CREDIT`、`CLOSE`、`RESIZE`、`FOCUS`、`FACTS`、`AUTOMATIC_INPUT`）。
  - 提供四阶段可视化连接诊断流水线：**网络与端口可达 → SSH 密钥认证与主机指纹 → 拉起原生 `hc connect` 通道 → HC Generation 1 协议握手**，定位问题一目了然。
- **内置用户态 ZeroTier（无需系统 VPN）**：
  - 基于 `zerotier/libzt` 的 JNI 封装（`:zerotier-android`），在应用进程内运行用户态网络协议栈，不占用系统 VPN 槽位。
  - 支持节点 `identity.secret` 的导入/导出，以及自定义 `planet` 文件导入与节点授权状态实时追踪。
- **安全与本地凭据保护**：
  - **SSH HostKey 强制指纹钉扎**（`SshHostKeyPin`）：校验服务端 SSH wire 公钥的 `SHA256` 指纹，防止中间人攻击与密钥漂移。
  - **硬件级凭据加密存储**（`HerdrSecretStore`）：使用 Android Keystore 生成的 256 位 `AES/GCM/NoPadding` 密钥加密存储 SSH 私钥与 ZeroTier 节点密钥。
  - 应用层面禁用明文 HTTP（`android:usesCleartextTraffic="false"`）与系统备份（`android:allowBackup="false"`）。
- **后台保活与应用内更新**：
  - `HerdrKeepAliveService` 前台服务配合 WakeLock、WiFiLock 及默认网络切换监听，保障切后台、锁屏与网络切换时会话不断线或自动恢复。
  - `AppUpdateManager` 支持从 GitHub Releases 检查最新版本，并在安装前执行 SHA-256 校验与签名证书一致性验证。

### 4. 主题与无障碍体验（Theme & Accessibility）

- **6 套内置预设 + 3 槽位自定义配色**：提供暗色（`石墨`、`夜蓝`、`摩卡`、`极地`）与浅色（`纸白`、`米黄`）共 6 套主题预设，支持自定义**背景底色 / 主强调色 / 次强调与状态色**三色槽位，自动推导卡片层级、边框与高亮色板。
- **WCAG AA 对比度保障与语义无障碍**：采用 sRGB 线性化相对亮度算法自动选择高对比度前景文字色，所有内置预设与代表性自定义组合均由单元测试 `HerdrThemeContrastTest` 验证符合 WCAG AA 对比度标准；界面关键状态与控件均配置了 Compose 无障碍语义（`contentDescription`、`Role`、`liveRegion` 等）。

---

## 项目架构与模块说明

HerdrAndroid 采用四模块 Gradle 结构（详见 `settings.gradle.kts`）：

```text
HerdrAndroid/
├── app/                # Android 应用模块（Jetpack Compose UI、Fleet 收件箱、Agent 工作台、主题、Keystore 安全存储、前台保活服务、应用更新）
├── connection/         # 纯 JVM 连接层（SSHJ 传输、HostKey 指纹钉扎、四阶段连接诊断、远程 hc 命令构造、SFTP .jsonl 旁路读取、ZeroTier 抽象契约）
├── hc-protocol/        # 纯 JVM 协议层（HC Generation 1 二进制帧编解码、多路复用客户端、实时终端会话与数据结构定义）
├── zerotier-android/   # Android 原生库模块（基于 zerotier/libzt 的 C++ JNI 封装、用户态 SocketFactory、节点身份与自定义 Planet 管理）
├── scripts/            # 原生依赖拉取脚本（fetch-libzt.sh 与固定 commit SHA 的 libzt.pin）
├── config/detekt/      # Detekt 静态分析规则配置
└── .github/workflows/  # CI（ci.yml）与签名发布（release.yml）工作流
```

- **模块依赖方向**：`:app` → `:connection` / `:hc-protocol` / `:zerotier-android`；`:zerotier-android` → `:connection`；`:connection` → `:hc-protocol`。
- `:hc-protocol` 与 `:connection` 为纯 JVM Kotlin 模块，无需 Android SDK 或 NDK 即可在本地快速运行单元测试。

---

## 快速上手与构建指南

### 环境要求

- **JDK**：JDK 17（`:hc-protocol` 与 `:connection` 强制 `jvmToolchain(17)`，Android 模块目标 `JavaVersion.VERSION_17`）
- **Gradle**：使用仓库内置的 Gradle Wrapper（`./gradlew`，固定 Gradle `8.13` 并启用 SHA-256 校验）
- **Android SDK**（构建 `:app` 与 `:zerotier-android` 时需要）：
  - Platform：`platforms;android-35`（`compileSdk = 35`，`minSdk = 26`，`targetSdk = 34`）
  - Build Tools：`build-tools;35.0.0`
  - NDK：`ndk;28.2.13676358`（原生库当前构建目标 ABI 为 `arm64-v8a`）
  - CMake：`cmake;3.22.1`

### 1. 拉取原生 `libzt` 依赖（Android / NDK 构建必需）

`third_party/` 已被 `.gitignore` 忽略。在执行任何 Android 构建、单测或 Lint 任务前，先拉取固定版本的 `zerotier/libzt` 源码及其必需子模块（commit SHA 固定在 `scripts/libzt.pin`）：

```bash
./scripts/fetch-libzt.sh
```

> 仅运行纯 JVM 单元测试或代码格式/静态检查时，无需执行该脚本。

### 2. 常用构建、测试与静态检查命令

以下命令与仓库 CI 工作流（`.github/workflows/ci.yml`）及 `AGENTS.md` 保持一致：

```bash
# 1) 纯 JVM 单元测试（无需 Android SDK / NDK / libzt）
./gradlew :hc-protocol:test :connection:test

# 2) Kotlin 代码格式与静态分析
./gradlew spotlessCheck
./gradlew spotlessApply   # 自动格式化 Kotlin 与 Gradle Kotlin DSL 文件
./gradlew detekt

# 3) Android 单元测试与 Debug APK 构建（需先执行 ./scripts/fetch-libzt.sh）
./gradlew :zerotier-android:testDebugUnitTest :app:testDebugUnitTest :app:assembleDebug

# 4) Android Lint 检查
./gradlew :zerotier-android:lintDebug :app:lintDebug
```

### 3. 本地签名 Release 构建与发布

`:app:assembleRelease` 启用了严格签名校验（`validateReleaseSigningEnv`），缺少配置时直接失败且不会回退到 Debug 密钥库。本地构建前需设置以下 4 个环境变量：

```bash
export ANDROID_KEYSTORE_PATH="/path/to/release.keystore"
export ANDROID_KEYSTORE_PASSWORD="..."
export ANDROID_KEY_ALIAS="..."
export ANDROID_KEY_PASSWORD="..."
./gradlew :app:assembleRelease
```

推送 `v*` 标签将自动触发 `.github/workflows/release.yml`，完成 APK 签名、`apksigner verify` 校验、生成 `SHA256SUMS.txt`、签发 SLSA 构建溯源证明并发布至 GitHub Releases。更多开发与发布细则请参阅 [`AGENTS.md`](AGENTS.md)。
