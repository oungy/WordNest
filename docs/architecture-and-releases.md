# 可维护架构与发布约定

WordNest 保留单个原生 Android 模块。公开版 1.0.0 使用 Room schema 3，本地验收版 1.0.1 使用 schema 4，1.0.2 与 1.0.3 使用 schema 5 保存词书、学习、阅读和会话。DataStore 管理设备偏好。连接和备份均由用户主动发起。构建方法见[开发指南](development.md)，操作流程见[使用指南](self-use.md)。

## 结构

先采用单个 Android app module 内的清晰分包，不为尚不存在的规模引入大量 Gradle module。

- ui：Compose 主题、导航和按 learning / library / reading / chat / settings 划分的页面。
- domain：词本增删规则、复习规则、阅读目标词选择与覆盖检查；不依赖网络和 UI。
- data/local：Room 数据、事务、查询和迁移；一般偏好可使用 DataStore。
- `data/remote/deepseek` 实现唯一的网络客户端。通过 `TutorService` 接口隔离设备测试和实际请求。
- `data/wordpacks` 校验导入文件并解析内置检索索引。当前没有远程词书下载服务。
- `data/backup` 使用固定表和列顺序读写带版本与校验值的 UTF-8 JSON。
- data/security：Key 加密存储；签名密钥属于发布基础设施，不属于应用数据。

## 数据边界

- Word / WordSense：词条与词义；使用稳定 ID。拼写相同但语言、词性或含义不同的项不可盲目合并。
- LearningEvent：每次学习和复习结果的事件；更改词本不会删除事件。
- ReviewState：当前复习状态，规则版本与下次复习时间。
- SavedWord：个人生词收藏。
- Notebook + NotebookWord：用户集合，多对多关系；组合键防止重复词；删除 Notebook 仅删除关联。
- WordPack + WordPackEntry：学习词书及条目关系；清单版本、内容版本、词条身份分开。
- 在学词书选择：独立保存当前参与新词计划的词书 ID，与下载状态、个人收藏和历史记录分离，支持单选或多选。
- 每日计划保存本地日期、目标、初始选书和有序词条 ID。当天目标随偏好同步，词序独立保留。计划内同一词条只出现一次。今日新词数按当天 `New` 事件计算，是否还有待答词按计划与共享学习状态判断。
- `Conversation` 保存上下文快照，`Exchange` 将一个问题和回复记为一轮。中止的回答可见，重发时排除。
- `Article` 与 `ArticleWord` 保存文章、目标词 ID、覆盖结果、模型及提示模板版本。用户自存短文使用 `clip-` ID 和版本 0，不要求译文或目标词。
- `WordNote` 单独保存个人笔记，词书升级不覆盖。

“删除词本后学习记录还在”“同一词重复导入不重置进度”“内容包更新不覆盖笔记”均属于必须验证的规则。

### 每日计划与复习

进入「开始学习」时才持久化初始词单。每日目标默认 5，可设置 1 至 200。保存偏好与当日目标共用一个事务。换书只改变之后取词的来源。原队列用完时，先排除已学与当天已排词，再按当前选书顺序轮流追加，每次只取一个。相邻计划的在学书集合一致时，从上次领头书之后仍有余量的书开始。详见[产品规则](product-design.md#当前在学词书与每日计划)。

开始和提交时在事务内核对本地日期。跨日后关闭旧卡并刷新。切回旧日期复用原词序，跳过已在其他日期学过的词。今天的学习计数不包含预排、复习或其他日期作答。问答与阅读中的今日词汇只取当日真实作答。

复习规则版本 1 沿用「不认识／忘记」隔 1 天、「模糊」隔 2 天。「记得」将上次间隔加倍，最短 3 天、最长 30 天。作答事件、下次复习日期、达标标记和需要追加的词在同一事务写入。

### 个人词本与学习分类

Room schema 2 在 schema 1 的基础上自动增加 `notebooks`、`notebook_words`、`saved_words`。词本使用独立 ID，名称经过 Unicode NFKC 规范化、去首尾空白后限制为 1–32 个 Unicode 码点。数据库对忽略大小写的规范名称键建立唯一索引。词本成员按词本与词条 ID 对唯一，整组选词在一个事务中保存。

生词来自主动收藏，错词来自任意一次「忘记」记录。「当前待巩固」在历史错词中筛选最近一次为「忘记」或「模糊」的词。已学来自学习事件。当前复习间隔达到 14 天时，词条归入「已掌握」。之后评为「忘记」或「模糊」会重新进入较短间隔。四个分类可以重叠。

## 当前迁移和备份

从 schema 2 到 3 通过 Room 自动迁移补上词条拓展字段、书名、笔记、会话及文章表，保留 schema 1 到 2 的路径。不启用破坏性迁移。`StudyRepository.rate` 只接受当前队首，重新核对日期和词条 ID，事件与复习状态同事务更新。拼写练习只查询当天的作答。

从 schema 3 到 4 自动增加三张表。`daily_plan_sources` 区分初始和追加的词条来源，`daily_plan_turns` 保存实际轮到的词书，选书集合改变时清除旧轮次。`daily_goal_notices` 按本地日期去重，留在设备上，不随备份导出。旧计划保留原词序，首次加学时用原选书和已有词单推算轮次。旧版保存过新目标时，以当前偏好同步当天的计划。

从 schema 4 到 5 执行数据迁移。仅按 `foundations`、`everyday` 和 `campus-and-projects` 清退三本旧书，移除在学选择和轮次，保留历史关联。旧书独有的未答词移出计划，有现役书共用同一词条 ID 时保留并更新来源。已答、收藏、词本、笔记和文章里的词仍可查阅。恢复旧备份时在事务内复用同一逻辑。空库可以浏览六册分级书，按需安装，内置阅读目标从离线索引解析。

1.0.2 和 1.0.3 读取格式 1 的 16 张表和格式 2、3 的 18 张表。格式 2 增加来源和轮次。新导出使用格式 3，摘要覆盖版本号，允许只有收藏或文章等内容的有效备份，拒绝只有设置的空库。预览显示恢复后可见的数量。1.0.0 和 1.0.1 均不支持格式 3。

表、列与插入顺序固定，流式处理，文件上限 64 MiB。导出先在应用缓存生成并自检，再通过系统文件选择器写出。恢复先复制到私有缓存，校验结构、版本、数字范围和内容摘要，预览后在事务中重新校验、写回并检查引用完整性。失败回滚。SHA-256 用于发现内容损坏，不能识别来源或加密文件。仅恢复自己信任的备份。原设备会话、密钥和 DataStore 设置不会被替换。

## 文件和系统入口

`PickupActivity` 只接收 [Android 选中文本](https://developer.android.com/reference/android/content/Intent#ACTION_PROCESS_TEXT)与[纯文本分享](https://developer.android.com/develop/ui/compose/sharing/receive)。单词查询只读短释义索引和需要的完整记录，首次收藏才写入词库。段落先进入编辑器。应用不监视剪贴板，不自动向服务提交文字。

`ReminderReceiver` 默认禁用。启用后按本地日历计算下一次时间，使用非唤醒式[非精确闹钟](https://developer.android.com/develop/background-work/services/alarms)，在送达、重启、时区与时间变化、应用升级后重新计算。Android 13 及以上在用户确认保存时申请[通知权限](https://developer.android.com/develop/ui/compose/notifications/notification-permission)。关闭时撤销提醒与接收器。

## 后续可下载词书包格式建议

清单至少包括 packId、displayName、category、sourceUrl、sourceEdition、publisherOrCompiler、licenseIdOrTermsUrl、redistributionStatus、contentVersion、formatVersion、minSupportedAppVersion、entryCount、sha256。

词表、释义、例句、音标和音频的来源与许可分别记录，不能用词表来源替代其他内容的授权。编译时只打包已确认可分发的内容；出处待核实的材料只能留在研究记录中。

内容包更新：获取清单 → 验证下载来源与格式兼容 → 校验哈希及条目数 → 暂存解析 → 事务更新 → 保留个人数据。哈希只能证明内容与可信清单一致，不能单独证明发布者身份。

## DeepSeek 接口约定

客户端固定访问 `https://api.deepseek.com`，使用 [GET /models](https://api-docs.deepseek.com/zh-cn/api/list-models/) 获取模型，通过 [POST /chat/completions](https://api-docs.deepseek.com/zh-cn/api/create-chat-completion/) 请求流式内容。禁用重定向与缓存，连接超时 12 秒，单次读取超时 45 秒，生成请求不自动重发。SSE 同时收到 `stop` 和 `[DONE]` 才算完整。阅读使用 JSON 输出，解析后再核对目标原形。

API 接入包含：

1. Key 加密保存、修改和删除；无 Key 时显示明确配置入口。
2. 读取可用模型；用户主动发起简短聊天测试，展示实际结果而非模拟成功。
3. 流式聊天解析；发送期间允许取消；中止响应标记不完整，不能当成完整文章保存。
4. 有界上下文构建，超过预算裁剪较早内容并告知；不会给每次聊天附加整个词库。
5. 对鉴权、余额／配额、限流、超时和断网分别提示；限制自动重试，生成类请求不无条件重放。
6. UI 与服务层分离；本地测试使用可明确识别的测试替身，生产路径使用真实客户端。

原生接入验收：在设备配置用户 Key，完成跨两轮的真实问答、取消输出、无效 Key 错误、断网背词、基于选定词的阅读生成与本地保存。当前设计预览不满足该验收。

## 四种版本分别维护

| 类型 | 规则 | 已实现版本 |
| --- | --- | --- |
| 应用对外版本 | 明确标识预发布；按兼容性、功能、修复递增 | 0.1.0-alpha.7 → 0.2.0-beta.1 → 1.0.0 → 1.0.1 → 1.0.2 → 1.0.3（正式版） |
| Android versionCode | 每次发布严格递增整数，不从日期随意拼接 | 7 → 8 → 9 → 10 → 11 → 12 |
| Room schema version | 结构变化递增并提供迁移路径 | 1 → 2 → 3 → 4 → 5 |
| 词书内容／格式版本 | 内容修订与文件格式变更独立 | 分级词书 1，备份格式 1 → 2 → 3 |

设计稿 Revision 2 不是已发布的 App 0.2.0。

## 应用升级

- 从 1.0.0 起，正式版固定使用 `io.github.oungy.wordnest.android` 及独立的正式签名。原有 `io.github.oungy.wordnest` 用于 `personal`、`debug` 与早期自用版。两种安装互不覆盖，通过[学习备份](self-use.md#备份和迁移)迁移。妥善备份签名密钥，不提交 Git。
- 数据库 schema 导出并纳入版本控制；每次变化编写迁移并验证，覆盖跨版本升级。
- 生产数据禁止依赖 destructive migration；升级不能为了成功启动就清空学习记录。
- 备份有格式版本和恢复检查；损坏、版本过新或来源不明的备份不能覆盖当前数据。
- 应用检查更新可由 GitHub Releases 提供版本清单，展示版本与变更说明，再由用户选择下载安装。
- 更新安装遵循系统安装界面，不静默安装；检查签名兼容与版本，不能只依据文件名。
- 降级不假定兼容；首先保护备份，明确旧版可读范围。

## 开源与 GitHub

[oungy/word-nest](https://github.com/oungy/word-nest) 的默认分支为 `main`。日常开发使用独立分支，发布时用 `v主版本.次版本.修订号` 标记实际构建的提交。

原创代码以 [MIT](../LICENSE) 发布。词书、工具及第三方依赖另见 [NOTICE](../NOTICE.md) 与[来源清单](content-sources.md)。提交改动请参阅[贡献指南](../CONTRIBUTING.md)。

CI 校验离线词库、Room 结构、JVM 测试、Lint、调试与正式包构建和通用 APK 内容。设备上的数据库迁移、导入和升级另行验证。GitHub Releases 只提供独立签名的正式包、校验值与变更说明。密钥留在私有签名环境，普通构建和 PR 无需签名权限。

## 依据

- [Android 应用版本](https://developer.android.com/studio/publish/versioning)
- [Android 应用签名](https://developer.android.com/studio/publish/app-signing)
- [Room 数据库迁移](https://developer.android.com/training/data-storage/room/migrating-db-versions)
- [DeepSeek 聊天接口](https://api-docs.deepseek.com/api/create-chat-completion/)
- [GitHub 仓库许可证说明](https://docs.github.com/en/repositories/managing-your-repositorys-settings-and-features/customizing-your-repository/licensing-a-repository)
