# WordNest 开发指南

## 本地与 GitHub

远程仓库为 https://github.com/oungy/word-nest.git，默认分支为 main。正式 APK 和散列清单在 [Releases](https://github.com/oungy/word-nest/releases) 发布。当前本地目录名为 `wordnest`，Gradle 工程名为 WordNest，简体中文应用名为拾词。

```powershell
git status
git pull --ff-only
git switch -c codex/your-feature
# 修改并检查代码后，明确列出本次文件：
git add path/to/file
git commit -m "feat: describe the change"
git push -u origin codex/your-feature
```

以上为后续开发示例；分支名和文件路径需替换。API Key、签名文件、设备路径、构建缓存及个人数据都不提交。

## 构建环境

| 配置 | 当前锁定值 |
| --- | --- |
| Android Gradle Plugin | 8.13.2 |
| Gradle Wrapper | 8.13，校验官方 SHA-256 |
| Kotlin / Compose 编译插件 | 2.2.21 |
| Compose BOM | 2025.10.01 |
| DataStore Preferences | 1.1.7 |
| Room / KSP | 2.8.4 / 2.3.6 |
| Gson | 2.11.0 |
| 构建 JDK | 17 或 21，CI 使用 21 |
| Java / Kotlin 字节码 | 17 |
| compileSdk / targetSdk | 36 |
| minSdk | 26（Android 8.0） |
| 正式版 applicationId | `io.github.oungy.wordnest.android` |
| 命名空间、Debug 与自用版 applicationId | `io.github.oungy.wordnest` |

这是项目初始锁定组合，不代表各依赖的最新版本。兼容性依据：[AGP 8.13 文档](https://developer.android.com/build/releases/agp-8-13-0-release-notes)、[Compose BOM](https://developer.android.com/develop/ui/compose/bom)。

Android Studio 中将 Gradle JDK 设为 17 或 21，用 SDK Manager 安装 Platform 36 和 Build Tools 35.0.0。SDK 路径由 Android Studio 写入本机 `local.properties`，该文件已忽略。

命令行也可在当前 PowerShell 会话设置环境变量，不需要修改系统全局 Java：

```powershell
$env:JAVA_HOME = 'C:\path\to\jdk-21'
$env:ANDROID_HOME = 'C:\path\to\Android\Sdk'
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
```

路径为占位示例，必须替换为本机实际位置。当前 Gradle 8.13 不应使用系统 Java 25 启动。调试 APK 输出到 `app/build/outputs/apk/debug/app-debug.apk`。连接设备后可运行 `:app:installDebug`；调试签名与公开发行的证书相互独立。

## 构建与验收

```powershell
python tools/prepare_atlas.py --check
.\gradlew.bat :app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :app:lintDebug
.\gradlew.bat :app:assembleRelease :app:lintRelease
python tools/check_release.py app/build/outputs/apk/release/app-release-unsigned.apk
```

**release** 生成经过 R8 和资源缩减的未签名通用包，安装标识带 `.android` 后缀。**debug** 仅供开发。**personal** 保留历史安装标识和本机调试签名，供早期自用版升级测试。三者的 `versionName` 分别为正式版本、`-debug` 和 `-personal`。CI 只归档开发用的 Debug 包，发布密钥始终留在独立环境。

### 维护者发布检查

1. 递增 `app/build.gradle.kts` 中的版本名和整数版本号，更新 [CHANGELOG](../CHANGELOG.md)。检查工作树和拟发布提交，确认不存在个人配置、备份和签名材料。
2. 从发布提交构建并运行上面的检查。运行 `python tools/check_release.py` 前设置 `ANDROID_HOME`，并将 JDK 的 `java` 加入 PATH。检查会验证包名、版本号、CPU 架构、SDK、词书、许可、Baseline Profile、调试标志和 ZIP 对齐。生产包的 `assets/wordpacks/` 必须恰好包含 A1–C2 六份 TSV 与 `lookup.tsv`，逐份比对源码。
3. 使用 Android Build Tools 的 [apksigner](https://developer.android.com/studio/command-line/apksigner) 和离线保存的发布密钥在仓库外签名。密码通过交互提示或受保护的进程环境传入，不写入脚本、Gradle、命令行参数或 Git。不得用调试证书替换发布证书。
4. 以正式版 1.0.3 为例，执行 `python tools/check_release.py /path/to/WordNest-1.0.3-android-universal.apk --official`。该模式会额外验证文件名、签名和固定的公开证书指纹。自行构建的衍生项目应使用自己的安装标识、证书和仓库链接。
5. 在测试设备进行首次安装和覆盖更新，验证旧版与正式版并存、学习备份可导入。保留私有的 R8 映射文件。经确认公开发布后，在对应提交建立版本标签，发布签名 APK 和 `SHA256SUMS.txt`，下载已发布的附件复核签名及完整性。

### 设备测试

在仅连接专用测试设备的环境运行 `:app:connectedDebugAndroidTest`。也可用下列形式指定单台空白模拟器。请用实际序列号替换占位符。设备测试包括 Room 迁移、整库备份恢复、词本与学习、Android Keystore 和受控服务替身。替身仅存在于测试源码。手动验收及联网边界见[本轮说明](self-use.md)。

```powershell
adb devices
$device = 'emulator-5554'
adb -s $device install -r -t app/build/outputs/apk/debug/app-debug.apk
adb -s $device install -r -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb -s $device shell am instrument -w io.github.oungy.wordnest.test/androidx.test.runner.AndroidJUnitRunner
```

## 实际网络栈和 UI 测试

- `DeepSeekClientTest` 将字节流拆到单字节，覆盖跨区块 UTF-8、心跳、服务错误和取消。
- `LoopbackHttpsTest` 在专用模拟器上使用临时证书和仅监听回环地址的 TLS 服务。服务端等待客户端收到首片后才继续。证书仅由这一条连接信任，退出时清理。验证请求头、请求体、流式返回与错误分类不会消耗服务账户。
- `TutorControllerTest` 和 `TutorJourneyTest` 通过构造参数注入测试服务，分别检查本机密钥、会话、保存规则和实际 Compose 操作。测试使用独立的数据库与密钥别名。生产入口使用 `DeepSeekClient`，没有本地服务开关或测试答案。
- 用户主动选择的账户验证单独记录。通过本地测试不能推断账户余额、可用模型或真实生成质量。

## 启动配置与复测

`app/src/main/baseline-prof.txt` 来自 API 36 专用模拟器上的非调试、未混淆构建。打开首页、续学、查看例句、展开选书、浏览书架、阅读点词和问答。用 `adb shell pm dump-profiles --dump-classes-and-methods io.github.oungy.wordnest` 核对实际走过的类。按类族保留常用方法，以适应 Compose 和 Room 生成代码的名称变化。依赖自带的规则仍由 Gradle 合并。改包名、拆分页面或大版本升级后，需在新的未混淆构建中复查这些路径。

产物可在 APK 的 `assets/dexopt/baseline.prof` 及 `baseline.profm` 检查。[Android 性能配置说明](https://developer.android.com/topic/performance/baselineprofiles/overview)与[验证方法](https://developer.android.com/topic/performance/baselineprofiles/debug-baseline-profiles)区分了打包、安装与系统编译。比较时需保证两侧采用相同的安装方式、编译模式与数据集。仅在可重置的测试模拟器上做以下操作。

```powershell
$pkg = 'io.github.oungy.wordnest'
adb -s $device shell am force-stop $pkg
adb -s $device shell cmd package compile --reset $pkg
adb -s $device shell am broadcast -a androidx.profileinstaller.action.INSTALL_PROFILE -n "$pkg/androidx.profileinstaller.ProfileInstallReceiver"
adb -s $device shell am force-stop $pkg
adb -s $device shell cmd package compile -f -m speed-profile $pkg
adb -s $device shell dumpsys package $pkg | Select-String 'status=speed-profile'
adb -s $device shell am start -W -n "$pkg/.MainActivity"
```

重复测量时只重复停止应用和启动两步。此处的 `TotalTime` 是系统看到的启动显示时间，不覆盖全部数据加载。模拟器数据受宿主调度、软件渲染和代码缓存影响，不能外推到实体手机。

## 目录

```text
app/
  build.gradle.kts
  schemas/                # Room 导出的数据库结构
  src/test/               # 本地规则测试
  src/androidTest/        # 设备上的 Room 事务与持久化测试
  src/main/
    assets/wordpacks/     # 六册分级词书及 lookup.tsv，署名见打包的 assets/legal/
    AndroidManifest.xml
    baseline-prof.txt      # 冷启动与常用交互的 ART 配置
    java/io/github/oungy/wordnest/
      MainActivity.kt
      ui/                 # 首页、共用控件和各功能页面
        theme/
        navigation/      # 今日、练习、外观与面板切换
        components/      # 选择行、操作按钮和模态面板
        learning/ library/ reading/ chat/ settings/
      domain/             # 每日选词和复习间隔
      data/
        local/settings/   # 用 DataStore 保存外观设置
        local/study/      # Room 词书、每日计划、学习记录和复习状态
        wordpacks/        # 词表导入和 A1 至 C2 查词索引
        remote/deepseek/  # HTTPS、SSE 与服务错误
        security/         # 本机 API Key 加密存储
        backup/           # JSON 导出、预览、校验与事务恢复
    res/                  # 双语文案、主题、自适应图标
gradle/                   # Wrapper 与依赖版本目录
.github/workflows/        # 构建与 Lint
design/                   # HTML 交互设计预览
docs/                     # 产品、设计、架构与开发说明
```

## 1.0.3 问答与键盘验收

见 [实施与验收计划](superpowers/plans/2026-12-18-learning-1c.md)。在独立测试设备上从 1.0.2 覆盖，比较首次安装时间、收藏、进度、下一词和语言。断网也能测试未配置入口、草稿和键盘。

1. 进入主问答。连续点输入框、系统返回各 10 次，换用手势返回和收键盘键。逐帧查看聚焦边框上缘，关闭期间不应低于最终静止位置。录屏像素先按缩放比例和屏幕密度换算。另测快速反向、关闭动画、旋转、多行选区、悬浮和实体键盘。
2. 在 320–412 dp 下切换中英文、深浅色、减少透明和 200% 字号，展开选择器，检查选中、取消、忙碌禁用与焦点返回。用 `TutorJourneyTest` 的隔离回复检查停止、重试、历史原模型和阅读所用模型。用 `LearningJourneyTest` 复查返回后词卡位置、评分和到期数。
3. 由 `ui/navigation/WordNestNavHost.kt` 的 `chatVisible` 跟到 `ui/chat/ChatScreen.kt`，再看 `ChatLayout.kt` 如何合并输入法和实测底栏。Android 11 及以上只在问答路由使用 [adjustNothing](https://developer.android.com/guide/topics/manifest/activity-element#wsoft)，离开时恢复窗口原值。较早系统保留 Manifest 的 [adjustResize](https://developer.android.com/develop/ui/compose/system/setup-e2e)。共用的模型面板见 `ChatHeader.kt`，选择经 `TutorController.choose` 写入 `ApiKeyStore`。

以下段落保留历次验收记录，版本、样例词数与测试项数以当次记录为准。

## 1.0.2 书架和外观验收

见[验收计划](superpowers/plans/2026-12-17-learning-1b.md)和[产品规则](superpowers/specs/2026-12-17-learning-experience-design.md)。只对独立测试设备执行以下覆盖操作。

1. 先给 1.0.0 或 1.0.1 的测试库备一份学习记录，混选旧书和 B1，答题并收藏。用同签名 APK 覆盖，检查首次安装时间和已答数未变，继续学习跳过旧书独有的未答词。旧收藏、到期复习和同名个人书应仍可用。新装可浏览六册，不预选。
2. 从「词本 → 浏览词书」查看「大学」，进入 B1，再从「今日 → 在学词书」勾选 B2。检查搜索、换类、横竖屏、取消、确认与重开。比对封面、进度和总数。用浅深色和中英文核验 320 dp、200% 字号、输入法、焦点、空态和禁用态。
3. 代码从 `ui/library/BookShelf.kt` 跟到 `BookCatalog.kt`、`BookCollection.kt` 和 `BookCover.kt`，在 `ui/learning/TodayScreen.kt` 查看相同的选择组件。下架逻辑见 `data/local/study/RetiredBooks.kt` 和 `data/backup/BackupRepository.kt`。核对旧格式恢复、空库保护及新格式 3 的往返。

## 早期版本复验记录

下文保留原试点环境、入口和数据。仅对照相应历史版本。1.0.2 已撤下校园等示例词书，升级流程和当前界面见上文。

### 离线发音验收

本次范围为「校园与项目协作」词书在新词和到期复习卡片上的点击发音。Android 文字转语音优先保留当前引擎已安装的默认离线英语音色，再尝试美式英语或其他可用的离线英语音色。APK 的词书仍使用原有文本，语音由设备运行时合成。

1. 在测试设备的系统文字转语音设置中确认有离线英语音色。开启飞行模式并关闭 Wi-Fi，在新词卡片点「播放单词」。先展开例句提示，点「播放例句」，然后查看释义，再点一次「播放例句」。预期分别朗读词头和英文原句。
2. 播放例句时改点单词，预期立即切到单词，旧内容不排队。收起提示、作答换词、退出练习或切到后台时，对应播放应停止。
3. 将 `schedule` 评为「忘记」，让独立测试设备进入次日。打开到期复习，预期仍可播放单词和例句，作答后完成复习。
4. 在无文字转语音引擎的独立设备上，播放按钮应禁用并说明如何配置。另在浅色、深色、窄屏大字号下核对可见和展开状态，使用键盘激活播放，确认焦点留在按钮。

`WordNestNavHost.kt` 在练习页创建 `OfflinePronunciation.kt` 的语音会话。`ExerciseScreen.kt` 把词头和当前可见的英文例句交给 Android `TextToSpeech.speak`。语音回调更新播放状态，卡片或应用离开前台时清理请求。引擎发现、音色的网络要求和安装状态使用 [Android TextToSpeech API](https://developer.android.com/reference/android/speech/tts/TextToSpeech.Engine) 提供的信息。

在 Android 16 模拟器上先验证无引擎回退，再配置 [eSpeak 1.52.0](https://f-droid.org/packages/com.reecedunn.espeak/) 的本地英语资源。飞行模式及 Wi-Fi 关闭时，`schedule` 在新词和次日复习中均收到词头和英文例句的 Android 播放完成回调。实测切换朗读内容、退出练习停止播放，以及 320dp、200% 字号的深色英文卡片上用键盘点读 `deadline` 并保留焦点。构建、5 项 JVM 测试和 10 项设备测试通过。Lint 为 0 错误，保留一条已有的 `DataExtractionRules` 警告。

### 例句提示验收

本次范围为新词和到期复习共用的可选提示，使用「校园与项目协作」的原有例句。

1. 进入新词卡片，点「看例句提示」。预期展开英文例句并加粗目标词，释义、译文和自评仍隐藏。再点「收起例句提示」，英文例句应折叠。
2. 点「查看释义」。预期出现释义和自评，中文界面同时显示例句译文。作答进入下一词时，提示应回到收起状态。直接点「查看释义」也应能完成作答。
3. 将一个词评为「忘记」。让独立测试设备进入次日后，在到期复习中打开该词，预期可走同一流程并正常完成复习。
4. 用上一版已学一词的样本覆盖安装，预期今日进度和下一词继续可用。在 320dp、200% 字号和深色主题下，例句能换行、释义按钮可滚动到达，键盘展开和收起提示时焦点留在该按钮。

新词和复习均从 `WordNestNavHost.kt` 进入 `ExerciseScreen.kt`。提示状态随当前词条保存，切换词条时由导航中的词条 ID 重置。例句来自现有的 `StudyWord.example`，译文来自 `chineseExample`。展开提示只影响卡片显示，作答仍由 `StudyRepository.rate` 写入学习记录和复习日期。

Android 16 模拟器已走完 `deadline` 的展开、收起、揭晓和作答，用 `postpone` 验证直接揭晓、窄屏深色大字号及键盘焦点，用 `schedule` 验证次日复习。已核对 APK 内 24 条例句均包含完整目标词，原词书内容与 `alpha.5` 一致。调试构建、5 项 JVM 测试和 9 项设备测试通过。Lint 为 0 错误，保留一条已有的 `DataExtractionRules` 警告。

### 词书试点验收与代码跟读

本次范围为内置一本可离线学习的主题词书，复用现有选书、当日计划、复习和词本。Room 保持 schema 2。词书内容版本独立记录为 1。

1. 首次安装或在独立测试设备清空应用样本后断网。从「今日 → 选择词书」选中「校园与项目协作」，应显示已学 0 / 24。开始学习后首词是 `schedule`，点「查看释义」可见「日程表，时间安排」及双语例句。
2. 将 `schedule` 评为「忘记」，强制停止并重开。今日计划已完成一词，从 `deadline` 续学。在第二天的到期样本中可复习 `schedule`，即使已经取消该词书的在学状态。设备测试使用固定日期覆盖跨日复习。
3. 在 `0.1.0-alpha.4` 创建计划并评完一个词，再用同签名的 `0.1.0-alpha.5` 覆盖安装。预期原进度、下一词、复习日期和在学选择仍可读，选书面板新增第三本书。重复启动后词数仍为 40。
4. 在选书面板试浅色、深色和大字号。确认新书长说明可换行，选中状态可读取，禁用选项仍不可选。搜索词书时按返回应先收键盘，再关闭面板。实体键盘关闭时检查焦点回到入口。

从 `ui/learning/TodayScreen.kt` 找到新书选项，再跟到 `StudyViewModel.kt` 的 `selectPacks`。`StudyRepository.kt` 与 `LibraryRepository.kt` 读取时都调用 `StudyCatalog.kt`。后者把 `assets/wordpacks/campus-and-projects.json` 的词条、书和书目顺序写入 Room，按书 ID 识别已安装内容。学习卡片从已保存的每日计划读词，复习从 `review_states` 读同一个词条 ID。

本次在 Android 16 模拟器上实测飞行模式背词、中英语言下的卡片、重启续学和旧版同签名覆盖安装。选书面板通过浅色与 320dp 深色大字（200%）检查，选中、禁用、软键盘关闭和实体键盘焦点返回均已验证。设备测试经 AndroidJUnitRunner 执行 9 项，覆盖 Room 1 → 2 迁移、新书入库、取消在学后到期复习等路径。另通过 4 项 JVM 测试。调试构建成功，Lint 为 0 错误，保留一条已有的 `DataExtractionRules` 警告。

### 阶段 2 验收与代码跟读

1. 在阶段 1 调试版选好词书，开始学习并把一个词评为「忘记」。记下今日进度和下一个词，直接覆盖安装同一签名的阶段 2 APK。打开「今日」继续学习，再到「词本」核对「错词」和「已学」。
2. 新建两个词本，通过「添加或移除单词」搜索并加入多个词。在单词详情中收藏一个词，并把它同时加入两个词本。重开应用，检查收藏、归属和数量。
3. 尝试把第二个词本改为第一个的名字，检查名称冲突提示。打开删除面板，先取消，再确认删除一个词本。到另一个词本、收藏和学习记录中找到原词，次日到「今日」复习该词。
4. 设备测试包含可重复的到期样本，无需更改手机日期。运行 `:app:connectedDebugAndroidTest` 可验证跨日复习、重复提交、跨词本关系和数据库升级。另有一个用例让已确认的写入等待数据库，取消原页面的等待，再检查重新进入后只保存了一个词本。

从 `ui/library/LibraryScreen.kt` 的删除确认跟到 `data/local/study/LibraryRepository.kt` 的 `deleteNotebook`。Room 删除词本时会通过外键清除该词本的成员关系。复习队列读的是 `review_states`，因此删本后仍能复习。名称规则在 `domain/library/NotebookRules.kt`，四个分类的查询在 `LibraryDao.kt`。

### 阶段 1 验收与代码跟读

1. 在「今日」多选两本测试词书，把每日新词目标改为 3，再开始学习。应依次看到 notice、route、steady。释义和例句在点击「查看释义」后出现。
2. 评完第一个词后强制停止并重开。今日应显示已学 1 / 3，继续学习应从 route 开始。完成计划后再重开，首页仍应显示今日计划已完成。
3. 生成计划后修改词书或目标，今日应保留原计划。把所有词书取消在学，次日新词区应提示选书，前一天评为「忘记」的词仍应出现在到期复习。
4. 在独立测试设备上断网重复背词。用浅色、深色和减少透明效果分别打开选书与目标面板，再检查窄屏、大字、禁用项、搜索空态、软键盘返回和实体键盘关闭后焦点归位。

连接测试设备或模拟器后可运行 `:app:connectedDebugAndroidTest`，验证 Room 事务、同日复用、共享词进度、换书后的复习和数据库重开。纯规则测试通过 `:app:testDebugUnitTest` 运行。

从 `MainActivity.kt` 跟到 `ui/learning/StudyViewModel.kt` 查看今日与练习的状态管理。计划生成和作答事务在 `data/local/study/StudyRepository.kt`，分配和间隔规则在 `domain/StudyRules.kt`。

### 阶段 0 调试版验收记录

1. 安装调试 APK。打开「选择词书」，确认未选中时「完成」禁用，且「阅读词汇」不可选。选中一项后完成，首页应显示选中的词书。再选另一项后取消，首页应保留原选择。
2. 在面板内搜索「日常」，再搜索不存在的内容，检查匹配结果和空态。展开软键盘后按系统返回，第一次隐藏键盘，第二次关闭面板。接入实体键盘后可用方向键或 Home/End 移动选项焦点，用 Enter 或 Space 试选，用 Escape 关闭并检查焦点回到入口。
3. 在「外观」里切换浅色、深色和跟随系统。开启「减少透明效果」后再次打开面板并检查实色背景。强制停止应用并重开，确认外观选项仍生效。在窄屏和大字号下重复一次选书，检查长说明可换行、底部操作可滚动到达。
