# WordNest 代码与第三方内容

WordNest 原创程序代码遵循 [MIT 许可证](LICENSE)，© 2026 oungy and WordNest contributors。第三方词书、软件依赖与构建工具按各自许可使用。用户导入的材料不纳入项目授权。

## 工具与依赖

`gradlew`、`gradlew.bat` 和 `gradle/wrapper/gradle-wrapper.jar` 来自 [Gradle v8.13.0](https://github.com/gradle/gradle/tree/v8.13.0)，遵循 Apache License 2.0；启动脚本保留原有版权声明，许可证副本位于 `gradle/LICENSE-gradle.txt`。

应用使用 [AndroidX](https://android.googlesource.com/platform/frameworks/support/)、[Kotlin](https://github.com/JetBrains/kotlin)、[kotlinx.coroutines](https://github.com/Kotlin/kotlinx.coroutines) 和 [Gson 2.11.0](https://github.com/google/gson/tree/gson-parent-2.11.0)。这些项目采用 [Apache License 2.0](https://www.apache.org/licenses/LICENSE-2.0)，APK 在 `META-INF/androidx/` 下随附许可文本。

## 校园与项目协作

自 1.0.2 起，安装包移除了这本词书。旧版记录、备份和测试材料可能仍有相关内容。

旧版「校园与项目协作」的 24 个英文拼写选自 Alan Beale 编制的 [12dicts 6.0.2](https://wordlist.aspell.net/12dicts/) 中的 `Special/2of5core.txt`。作者将该子表置于公共领域并请求署名，[上游 README](https://wordlist.aspell.net/12dicts-readme/) 载有说明。双语释义、例句和翻译由 WordNest 编写。旧版词书资产保留署名和来源，核查记录见 [词书来源](docs/content-sources.md)。

## 分级英语词书

**Word Atlas contributors — [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/)**。原始数据为 [Word Atlas 的词库](https://github.com/designfuchen/word-atlas/tree/a921543afba6b9600030f85617ef0a11c6f4ac55/data)。遵循上游的[内容授权说明](https://github.com/designfuchen/word-atlas/blob/a921543afba6b9600030f85617ef0a11c6f4ac55/CONTENT_LICENSE.md)。

拾词选取词头、英美音标、双语义项、两条例句及译文、搭配、词族、近反义词与用法提醒。按难度重新编排为六份 TSV 并生成本地检索索引，重新设计字段位置与分隔符。首义和首条例句用于回忆，附加义项与例句在拓展区展示。原内容由 AI 生成，未逐条人工审校。等级是估计值，材料与雅思主办方无关。未引入上游插画、音频、图标、界面代码或模型。

代码与内容声明也随安装包分发，位于 `assets/legal/`。官方版本发布在 [WordNest Releases](https://github.com/oungy/WordNest/releases)。
