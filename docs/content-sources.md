# 词书来源核查记录

核查日期为 2026-12-10。大纲、课标和备考建议用于核对学习范围。将其词表或配套材料收入 APK 需要独立的再分发依据。

## 考试和课标候选

| 候选 | 本轮核实的版本和词项出处 | 再分发依据与处理 |
| --- | --- | --- |
| CET-4 / CET-6 | 中国教育考试网现行大纲栏目仍列《全国大学英语四、六级考试大纲（2016 年修订版）》。书内附词表，编选参考大学英语教学文件、词频统计和学习型词典，也纳入了历年考试中出现频率较高的词。可查阅[大纲栏目](https://cet.neea.edu.cn/xhtml1/folder/16113/1588-1.htm)和[词表编写说明](https://ntce.neea.edu.cn/res/Home/1704/55b02330ac17274664f06d9d3db8249d.pdf#page=20)。 | 未查到允许把大纲词表、试题或配套媒体作为 App 内容再分发的授权。本版未提取。 |
| 初中 | 《义务教育英语课程标准（2022 年版）》自 2022 年秋季执行。7–9 年级对应三级，所列词汇见附录 3。可查阅[教育部通知](https://www.moe.gov.cn/srcsite/A26/s8001/202204/t20220420_619921.html?fromColId=193)和[课标 PDF](https://www.moe.gov.cn/srcsite/A26/s8001/202204/W020220420582349487953.pdf)。 | 未核实附录词表作为可再分发数据集的依据。教材单元词表、释义、例句和音频还需要分别核查。本版未提取。 |
| 高中 | 《普通高中英语课程标准日常修订版（2017 年版 2025 年修订）》属于 2025 年 10 月发布实施的日常修订。附录 2 在义务教育词汇基础上区分高中必修和选择性必修，给出拼写及层级标记。可查阅[课程教材研究所的实施说明](https://www.ictr.edu.cn/periodicals/jing/p/14.html)、[修订组解读](https://infadm.shisu.edu.cn/_s60/22/46/c17661a205382/page.psp)和[高校公开的课标附件](https://www.xxgc.edu.cn/fll/info/1088/5148.htm)。 | 未查到涵盖附录词表的再分发授权。课标附录也未提供可直接用作学习卡片的双语释义和例句。本版未提取。 |
| IELTS | IDP 2021 年的备考建议推荐 IELTS Academic 学习者参考 Averil Coxhead 的 Academic Word List。大学公开的 AWL 源于约 350 万词的学术语料，含 570 个词族，按语料统计分为十组。这些依据支持将 AWL 作为备考参考。可查阅[IDP 建议](https://ielts.idp.com/prepare/article-improving-your-vocabulary-and-spelling)、[AWL 研究论文](https://www.wgtn.ac.nz/__data/assets/pdf_file/0020/1626131/Coxhead-2000.pdf)和[大学词目下载页](https://www.wgtn.ac.nz/lals/resources/academicwordlist/awl-headwords)。 | IDP 的[网站条款](https://ielts.idp.com/legal-notices)限制复制和传播网站素材。AWL 另有出处，大学下载页未给出将词表随第三方 APK 再分发的授权。本版未提取。 |

## 历史词书与升级

1.0.2 从生产目录移除「基础高频词」10 条、「日常场景词汇」10 条和「校园与项目协作」24 条。仅设备测试使用独立样本。升级和还原按三本旧书的固定 ID 处理，保留个人学习历史及关联词条。个人导入书不按名称或长度筛除。

### 旧版「校园与项目协作」

词书 ID 为 `campus-and-projects`，内容版本为 `1`。共 24 个新拼写，每个拼写选取一个义项，均与原测试词条的拼写不同。

| 内容 | 来源与分发依据 |
| --- | --- |
| 词表拼写 | Alan Beale 编制的 12dicts 官方包 6.0.2，包内 `Special/2of5core.txt`。上游从五部词典标为重要的词中，保留至少两部均标为重要的词。WordNest 依据校园和小组项目场景独立选取并编排 24 个词，逐个核对上游原表。作者将该子表置于公共领域并请求署名。授权说明中的 `2of12inf` 和 `2+2+3` 系列例外不涉及这个子表。见[上游 README](https://wordlist.aspell.net/12dicts-readme/)和[原始发布包](https://sourceforge.net/projects/wordlist/files/12Dicts/6.0/12dicts-6.0.2.zip/download)。 |
| 词性和释义 | WordNest 本次编写，使用常见义项及中英文简释，作为本项目内容随应用提供。 |
| 英文例句和中文翻译 | WordNest 本次编写。每句使用该词的所选义项，场景包括课程安排、小组报告和项目复盘。 |
| 音频 | 本词书未包含音频。 |

上游 ZIP 的 SHA-256 为 `64ac1d35acb66b550c7ebc56e080b62e0bad8f5984d72059dc2e05ac48780e52`。其中 `Special/2of5core.txt` 的 SHA-256 为 `c89531e451a4841da4452618201d7d6ccb88aafee62fa829fdcdc73ed29bdc62`。旧版 APK 中的词书 JSON 自带来源和署名。上游 ZIP 和完整子表仅用于本地核验。

词条 ID 对应拼写和义项，学习计划、复习和收藏引用这些 ID。发布内容修订时需验证旧 ID 的含义和关联。1.0.2 起不再安装这本书。个人导入词书另有版本校验与修订流程，详见[个人词表说明](self-use.md#导入个人词表)。

## 分级英语 A1 至 C2

1.0.2 的「大学」分类选用已有的 B1、B2、C1，不新增数据文件或考试词表。封面采用本项目绘制的几何图案，个人书按稳定 ID 分配图案。

2026-12-17 核对 [Word Atlas 原始数据与字段说明](https://github.com/designfuchen/word-atlas/blob/a921543afba6b9600030f85617ef0a11c6f4ac55/docs/dataset.md)。**Word Atlas contributors — [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/)**。[许可、改编范围和审校局限](../NOTICE.md#分级英语词书) 同样适用于 APK、源文件和导出的分级词条。这些是独立的英语分级练习材料，不能标为官方考试词表。

| 本地 ID | A1 | A2 | B1 | B2 | C1 | C2 |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 词条数 | 785 | 1,039 | 1,465 | 2,127 | 1,608 | 274 |

上游版本为 `a921543afba6b9600030f85617ef0a11c6f4ac55`。[输入 JSON](https://raw.githubusercontent.com/designfuchen/word-atlas/a921543afba6b9600030f85617ef0a11c6f4ac55/data/word-atlas.json) 的 SHA-256 为 `c892cccac179b3812693282b84f9f0c4653b224f302a111cd2f980e091c91ca5`。执行 `python tools/prepare_atlas.py 文件路径` 可重复生成 6 份分册 TSV 和随包查词索引。`python tools/prepare_atlas.py --check` 在离线环境核对 7,298 条记录、13,733 个义项、14,596 条例句及索引位置。文件采用 UTF-8 和 LF 换行，索引中的字节偏移以解压后的内容为准。应用以 `atlas-` 拼接原始 ID，首次选择时在同一事务中安装对应等级。既有词书按原 ID 保留，词形相同的不同来源条目不合并。六本当前内容版本均为 1。

### 自有内容

七篇离线短文及译文、[夜空漫步示例](examples/night-sky.tsv) 和湖景图形为本次自编内容。个人导入文件留在用户设备。明文备份包含个人词书、笔记以及保存的阅读材料。用户选择带着原文向 DeepSeek 提问并发送后，所选内容会作为参考文本提交。
