<p align="center">
  <img src="docs/images/wordnest.svg" width="104" height="104" alt="拾词的书页与朝阳图标">
</p>

<h1 align="center">WordNest · 拾词</h1>

<p align="center"><strong>在句子里认识一个词，在下一次阅读里认出它。</strong></p>
<p align="center">离线优先的原生 Android 英语学习应用，支持每日背词、间隔复习、点词阅读和可选的 DeepSeek 问答。</p>

<p align="center">
  <a href="https://github.com/oungy/word-nest/releases/latest"><img alt="最新正式版" src="https://img.shields.io/github/v/release/oungy/word-nest?label=Release&amp;color=245DE0&amp;style=flat-square"></a>
  <a href="#安装"><img alt="Android 8.0 及以上" src="https://img.shields.io/badge/Android-8.0%2B-30435D?style=flat-square"></a>
  <a href="https://github.com/oungy/word-nest/actions/workflows/android.yml"><img alt="Android 构建状态" src="https://github.com/oungy/word-nest/actions/workflows/android.yml/badge.svg?branch=main"></a>
  <a href="LICENSE"><img alt="代码许可 MIT" src="https://img.shields.io/badge/License-MIT-516C86?style=flat-square"></a>
</p>

<p align="center">
  <a href="https://github.com/oungy/word-nest/releases/latest"><strong>下载 Android 版 · 1.0.3</strong></a>
  &nbsp; · &nbsp; <a href="#第一次使用">第一次使用</a>
  &nbsp; · &nbsp; <a href="#导入自己的词书">导入词书</a>
  &nbsp; · &nbsp; <a href="#从自用版迁移">旧版迁移</a>
  &nbsp; · &nbsp; <a href="CHANGELOG.md">更新记录</a>
</p>

<p align="center">
  <a href="docs/images/today.png"><img src="docs/images/today.png" width="31%" alt="今日，新词进度与复习安排"></a>&nbsp;
  <a href="docs/images/word.png"><img src="docs/images/word.png" width="31%" alt="学习卡，sour 的双语例句和固定评分按钮"></a>&nbsp;
  <a href="docs/images/reading.png"><img src="docs/images/reading.png" width="31%" alt="阅读，The Quiet Carriage 中的目标词高亮"></a>
</p>
<p align="center"><sub>1.0.3 正式版截图　 · 　今日计划　 · 　单词卡片　 · 　语境阅读</sub></p>

<details>
<summary><strong>再看看词书、深色模式和问答</strong></summary>

<p align="center">
  <a href="docs/images/library.png"><img src="docs/images/library.png" width="31%" alt="在大学分类浏览 B1、B2、C1 词书"></a>&nbsp;
  <a href="docs/images/night.png"><img src="docs/images/night.png" width="31%" alt="深色模式下的今日页"></a>&nbsp;
  <a href="docs/images/tutor.png"><img src="docs/images/tutor.png" width="31%" alt="把刚学过的词带进问答，发送前可检查上下文"></a>
</p>

以上截图来自 Android 16 模拟器上的 1.0.3 正式包，点击可放大。问答示例展示发送前的页面，没有调用模型。

</details>

## 1.0.3 有哪些变化

- **学习节奏由你决定。** 每日目标修改后立即生效。完成目标时会提示休息，也可以继续学。查看释义和评分按钮始终留在词卡底部。
- **更容易找到合适的词书。** 「全部」展示六册分级书和个人导入书。「大学」推荐 B1、B2、C1，沿用同一份进度。新装使用黑白底色与蓝色强调色，升级保留已有外观偏好。
- **问答留出更多阅读空间。** 从页头切换模型，输入框下单独显示核对提醒。收起键盘时四个导航入口随键盘退下出现。从词卡和文章临时提问后可以回到之前的位置。

[完整更新记录](CHANGELOG.md) · [使用指南](docs/self-use.md)

## 安装

[**下载 WordNest 1.0.3 通用 APK**](https://github.com/oungy/word-nest/releases/download/v1.0.3/WordNest-1.0.3-android-universal.apk)　·　[校验清单](https://github.com/oungy/word-nest/releases/download/v1.0.3/SHA256SUMS.txt)　·　[所有发行版](https://github.com/oungy/word-nest/releases)

Android 8.0 及以上可用，手机和平板使用同一份 APK。

- **新用户**　安装后就能选书、背词和阅读，无需注册账户，也无需配置 API Key。
- **升级正式版**　1.0.0、1.0.1 和 1.0.2 均可直接覆盖。保留原应用，打开安装包点「更新」即可。建议事先导出学习备份。若之前只选择了已下架的小词书，请在升级后重新选书。收藏、笔记与旧词复习仍保留。
- **用过 alpha、beta 或 personal 版**　正式版采用独立签名和安装标识，可以与旧版并存。请先看[迁移步骤](#从自用版迁移)。

<details>
<summary>如何核对下载文件和签名</summary>

同一版本的附件中提供 `SHA256SUMS.txt`。在下载目录用 PowerShell 执行以下命令，将结果与清单中对应文件比较。

```powershell
Get-FileHash .\WordNest-1.0.3-android-universal.apk -Algorithm SHA256
```

安装了 Android SDK Build Tools 时，可以进一步执行 `apksigner verify --print-certs 文件名.apk` 核对签名证书。

| 项目 | 正式版 |
| --- | --- |
| 安装标识 | `io.github.oungy.wordnest.android` |
| 证书 SHA-256 | `40b055a1ce065fa23dc4dd91e3c22beffb3f0c4f3ab04d2598c02b4bf7d05c1c` |
| 支持架构 | `arm64-v8a`、`armeabi-v7a`、`x86_64`、`x86` |

</details>

## 第一次使用

**从五个词开始。** 在「今日 → 选择词书」选一本适合自己的分级书。也可以在「词本 → 浏览词书 → 大学」预览 B1、B2、C1，选择「加入在学」。这些分级练习与「全部」里的同一册共用进度。新装不预选书。

多本书共享每天 5 个新词的默认目标，可改为 1–200 个，立即生效。达标后可以继续学。中途换书，先完成已排词，再从新选书中取词。

**先回想，再看例句。** 遇到 *postpone* 时，可以先看看这句话。

> Can we **postpone** the meeting until everyone has read the proposal?

揭晓释义后，按「不认识」「模糊」或「记得」自评。复习时第一档显示「忘记」。评分按钮固定在底部，临时退出后可以接着学。「拼写加练」不会改变复习日期。

**在阅读里继续遇见它。** 可以从七篇内置双语短文开始，也可以粘贴自己的文章。在其他支持文本分享的 Android 应用里选中英文，发送给拾词即可查词或预览短文。正文支持点词查义、朗读、目标词高亮和折叠译文。

| 想做什么 | 从哪里进入 |
| --- | --- |
| 找一个词的其他用法 | 「词本」中按英文或中文搜索，查看其他义项、搭配、词族和例句 |
| 留下自己的例句 | 在词条里写笔记、收藏或加入一个或多个个人词本 |
| 检查今天哪里容易出错 | 「今日 → 拼写加练」，优先练习忘记或模糊的词 |
| 调整朗读和提醒 | 「设置 → 学习与发音」，可选离线英语口音、自动朗读和每日提醒 |
| 调整阅读体验 | 「设置 → 显示」，支持中英文、深浅外观、强调色、阅读字号和减少透明效果 |

> 离线发音由 Android 系统合成。若没有声音，请在设备的文字转语音设置中安装可离线使用的英语语音数据。

## 词库与导入

「全部」包含六册分级书和自己的导入书。「基础高频词」「日常场景词汇」「校园与项目协作」已下架，原有学习记录和个人收藏仍可在词本查看。

六册分级英语共 **7,298 个词条、13,733 个义项、14,596 条双语例句**。数据随安装包提供，首次选书时按需加入本机学习库。

| A1 · 日常入门 | A2 · 生活与出行 | B1 · 学习与交流 | B2 · 新闻与讨论 | C1 · 学术与专业表达 | C2 |
| :---: | :---: | :---: | :---: | :---: | :---: |
| 785 | 1,039 | 1,465 | 2,127 | 1,608 | 274 |

### 导入自己的词书

在「词本 → 导入词表」选择 UTF-8 编码的 CSV 或 TSV。先预览书名、条数和样例，确认后再写入。最简单的词表只需要单词和释义两列。

```csv
word,meaning,example,translation
orbit,轨道,The moon is in orbit around Earth.,月球绕地球运行。
telescope,望远镜,We looked at the moon through a telescope.,我们用望远镜观察月球。
```

可以试着依次导入 [夜空漫步 v1](docs/examples/night-sky.tsv) 和 [夜空漫步 v2](docs/examples/night-sky-v2.tsv)，观察一册词书从 6 条更新到 8 条。长期维护词书时，使用稳定的义项 ID 可以保留学习记录和笔记。另见 [CSV 示例](docs/examples/train-trip.csv) 与[格式及版本规则](docs/self-use.md#导入个人词表)。

## DeepSeek 与隐私

联网功能完全可选。在「问答」页头点「配置 DeepSeek」，或进入「设置 → DeepSeek」，填入自己的 API Key，点「验证并获取模型」。请求直接发往 [DeepSeek 官方接口](https://api-docs.deepseek.com/zh-cn/)，可能产生费用。

**切换模型**　点「问答」下方的模型名或「查看模型」，可查看完整名称并选择。新选择用于接下来的问答、重试和生成阅读。旧消息保留当时使用的模型。输入框下方单独显示核对提醒。收起键盘时，输入框随键盘回落，四个导航入口从键盘后露出。

- **问用法**　在词卡点「问问这个词」，或在「问答」选词。比如问「postpone 和 put off 在工作邮件中有什么区别？」可以继续追问、停止生成或从本机会话历史重开。
- **生成短文**　在「阅读」选 1–12 个目标词、难度和主题。保存的文章可以离线重读，阅读页会标出实际覆盖的词和遗漏的词。
- **控制发出的内容**　发送前可检查所选上下文。主动调用服务时，所选的词或文章、问题和必要的近期对话可能发送给 DeepSeek。请避免提交敏感材料。AI 输出可能出错，请核对重要释义。

学习记录、笔记和会话保存在本机。API Key 由 Android Keystore 保护的密钥加密保存，可以在设置中删除。应用不提供云同步。

## 备份与迁移

在「设置 → 备份与恢复」导出学习备份。1.0.3 可读格式 1–3，导出的格式 3 需用 1.0.2 或更高版本恢复。备份是**明文 JSON**，包含个人词书、学习进度、词本、收藏、笔记和阅读文章。请保存在可信位置，不要提交到公开仓库或 Issue。

### 从自用版迁移

1. 在旧版「拾词」导出学习备份，保留旧应用。
2. 安装正式版「拾词 WordNest」，在「设置 → 关于拾词」确认版本。
3. 在正式版选择「备份与恢复 → 选择备份并预览」，核对各项数量后再确认。**恢复会覆盖目标应用的学习库，不会合并。**
4. 检查下一词、收藏、个人笔记和阅读文章。聊天记录、API Key 和设备偏好仍留在旧版。需要问答时，请在正式版重新配置。

## 开发与参与

项目采用 Kotlin、Jetpack Compose、Room 和 DataStore，使用单个 `app` 模块。准备 JDK 21、Android SDK 36、Build Tools 35.0.0 和 Python 3.10+，然后在仓库根目录运行以下命令。

```sh
python3 tools/prepare_atlas.py --check
./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
```

Windows PowerShell 使用 `python` 和 `.\gradlew.bat`。开发包输出在 `app/build/outputs/apk/debug/`。正式版打包、签名验证和设备测试见[开发指南](docs/development.md)。

后续安排见[学习与 AI 问答迭代规划](docs/superpowers/specs/2026-12-18-learning-and-ai-roadmap.md)。[问答布局示意](design/tutor-preview.html)可在本地浏览器中打开，使用固定示例，不会请求 DeepSeek。

[架构与版本](docs/architecture-and-releases.md) · [界面规范](docs/design-system.md) · [贡献指南](CONTRIBUTING.md) · [反馈问题](https://github.com/oungy/word-nest/issues/new/choose)

## 授权与致谢

WordNest 原创程序代码采用 [MIT 许可证](LICENSE)。第三方内容遵照各自授权。

- 分级词书改编自 [Word Atlas](https://github.com/designfuchen/word-atlas)，由 **Word Atlas contributors** 按 [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/) 授权。拾词重新编排了分册、双语义项与例句，并生成离线查词索引。原文由 AI 生成，未经逐条人工审校，等级供自学参考。
- 旧版「校园与项目协作」的词头选自 Alan Beale 编制的 [12dicts](https://wordlist.aspell.net/12dicts/)。感谢 [dsh-Go](https://github.com/ccch1mneyyy/dsh-Go) 在流式对话显示方面提供的思路。

更多信息见[第三方声明](NOTICE.md)和[词书来源](docs/content-sources.md)。
