# WordDrill 2.0 (单词练习 2.0)

Jetpack Compose + Material 3 重构的 Android 单词练习与复习 App，内置 **标准（Standard）** 与 **Next（英文释义优先）** 双模式。与 1.x 系列同包名、同签名，可覆盖安装并完整继承本地 SQLite 数据与偏好设置，内置 2×2 磨砂桌面小组件。

**当前版本 2.2.7**（`versionCode 222`） · 包名 `com.worddrill.app` · 最低系统 Android 7.0 (API 24) · 目标 SDK 36 · 隐私说明见 [PRIVACY.md](PRIVACY.md)

Kotlin · Jetpack Compose · Material 3 · Navigation Compose · SQLite (`WordDb v14`) · Coroutines · `StateFlow`

## 核心特性

### 双模式切换

在「我的」页面顶部可随时切换 **标准模式** 与 **Next 模式**，两套模式的学习进度与词库数据相互独立、互不覆盖。

### 标准模式（Standard）

- **14 种练习模式**：
  - **精选**：闪卡快刷、混合题型
  - **词组搭配**：词组辨析、固定搭配、词组快刷
  - **词义选择**：易混词辨析、熟词僻义、英译汉、汉译英、听音选义
  - **拼写听力**：单词默写、听音拼写、例句填词、词形变化
- **内置词库与自建导入**：内置高中 3500 词、大学英语四级与高频词组搭配（含音标、双语例句、固定搭配与易混词）；支持导入 Markdown 文件（自动识别 UTF-8 / GBK）、粘贴文本或通过 **AI 智能解析** 整理任意词表。
- **间隔重复与复习统计**：SM-2 风格间隔重复（1 → 2 → 4 → 7 → 15 → 30 → 60 天 + 难度系数 `ease`）、掌握度分布、未来 7 天到期预测、打卡热力图、分题型正确率、成就徽章、词汇量自测、考试倒计时、打卡分享图与桌面每日一词组小组件。
- **词表与复习工具**：已学过、错题本（支持搜索、排序与手动移出）、星标词汇、屏蔽单词、拼写诊断与字母序 A–Z 练习。

### Next 模式（English-first）

- **独立去重英文释义双词库**：内置压缩 SQLite 词库 `next_lexicon.db.gzbin`（高中 3500 词：3,859 词 / 5,186 义项 / 4,511 短语；大学英语四级：4,574 词 / 6,142 义项 / 5,491 短语；去重后共 5,694 词 / 9,960 义项 / 6,653 短语），支持 **CEFR A1–C2** 等级筛选。
- **义项级 0–7 级间隔重复**：以单个义项（sense）为调度单位，间隔序列为 `1 / 1 / 2 / 4 / 7 / 15 / 30 / 60` 天；达到 **L7 已掌握** 后不再排期复习，首页展示词义进度条。
- **7 种训练题型**：闪卡快刷（多义项词需先展开释义再标记记得）、语境选义、听音选义、听音选词、例句完形选择、例句完形拼写、短语专项；选择题配备同词异义与近义干扰去重机制及答题计时。
- **英文释义与查词体验**：点击英文释义中的词汇可联动跳转查词详情；词库搜索高亮匹配字母；支持中英双语界面切换与两步式首次引导（Onboarding）。
- **复习中心**：完整提供错题本（支持手动删除）、已学过、星标词汇与打卡热力图；练习结果页展示本轮表现与短语/释义明细。

### 离线语音包（可选）

- 支持对接独立离线 TTS 引擎 **`com.worddrill.tts`**（[`MTeaCase/worddrilltts`](https://github.com/MTeaCase/worddrilltts)，仅 `arm64-v8a`），内置美式 / 英式离线人声，可在应用内「离线语音包」弹窗检查、下载、更新或卸载。
- 也支持直接调用系统 TTS，全离线可用。

### 云同步与数据备份

- **跨设备云同步**：内置基于同步码的云同步能力（EdgeOne Makers 后端），默认关闭；开启后可将标准模式与 Next 模式的学习进度安全同步到其他设备，并保留历史快照回退。
- **本地备份**：支持手动导出/导入 JSON 备份（合并策略不覆盖已有数据）、定时自动快照以及将筛选结果导出为 CSV。

### 应用内更新

- 2.0 系列默认使用独立的更新清单 `v2/update.json`（Gitee raw 优先 + Cloudflare Pages 兜底），与 1.x 线上 `update.json` 完全隔离。
- Release 构建启用 R8 代码混淆、资源压缩并仅保留 `arm64-v8a` 原生库，体积更小，且与历史版本共用签名证书支持覆盖安装。

## 架构概览

- **Single-Activity + Navigation Compose**：统一管理标准模式、Next 模式与各二级页面导航与返回栈。
- **MVVM + `StateFlow`**：`domain/` 保持纯 Kotlin 逻辑，`data/` 通过 SQLite Repositories 与 `SharedPreferences` 持久化。
- **Next 词库管线**：`scripts/build_next_lexicon_db.mjs` 负责将原始 JSON 词库规范化、去重并构建为 `app/src/main/assets/next/next_lexicon.db.gzbin`（`.gzbin` 后缀避免 AAPT2 剥离 gzip 扩展名）。

主要目录：

```text
app/src/main/java/com/worddrill/app/
├── data/          # SQLite (WordDb v14)、Preferences、Repositories、CloudSync
├── di/            # 依赖容器 AppContainer
├── domain/        # 纯 Kotlin 业务模型、标准模式与 Next 引擎/词库调度
├── ui/            # Compose 主题、通用组件、标准模式页面、Next 模式页面
├── util/          # TTS 管理、离线语音包、更新器、AI 解析与例句客户端
└── widget/        # 2×2 磨砂桌面小组件
scripts/           # Next 词库构建脚本 build_next_lexicon_db.mjs
.github/workflows/ # CI (单元测试 + Debug 构建) 与 Release (R8 + arm64-v8a)
```

## 构建与测试

需要 **JDK 21** 与 **Android SDK（platform 36）**。

```bash
git clone https://github.com/SpeakerC/worddrill.git
cd worddrill

# 运行单元测试（覆盖领域逻辑、SQLite 数据层、Next 词库与云同步）
./gradlew testDebugUnitTest

# 构建 Debug APK
./gradlew assembleDebug

# 构建 Release APK（R8 混淆压缩 + arm64-v8a）
./gradlew assembleRelease
```

APK 可从以下渠道获取：
- [SpeakerC/worddrill Releases](https://github.com/SpeakerC/worddrill/releases)（主仓库）
- [MTeaCase/worddrill-v2 Releases](https://github.com/MTeaCase/worddrill-v2/releases)（2.x 预发布）
- [Gitee Releases](https://gitee.com/MTeaCase/worddrill/releases)（国内镜像）

## 隐私

- 无账号、无广告、无第三方统计/崩溃采集，学习数据默认仅存储在设备本地。
- 仅在你主动触发或开启对应功能时联网：检查/下载应用更新、检查/下载离线语音包、AI 智能解析、AI 例句生成、跨设备云同步。
- 完整说明见 **[PRIVACY.md](PRIVACY.md)**。

## 许可与致谢

本项目以 [GNU General Public License v3.0](LICENSE) 发布。

内置词库与第三方组件来源及协议见 [THIRD-PARTY-NOTICES.md](THIRD-PARTY-NOTICES.md)：
- 高中 3500 词库：[pluto0x0/word3500](https://github.com/pluto0x0/word3500)（MIT）
- 大学英语四级词库：[KyleBing/english-vocabulary](https://github.com/KyleBing/english-vocabulary)（BSD 3-Clause）
