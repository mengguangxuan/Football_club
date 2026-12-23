# GRF 比赛统计重构草案与交接

2026-12-17 · 项目基线 `a240540` · 分支 `main` · 当前仅完成规划，以下新协议、表和模块均未实现。

## 给下一个上下文

项目位于 `D:\2026autumn\software_making\football`。先读 [AGENTS.md](../../AGENTS.md) 和课程原文 `D:\2026autumn\software_making\samples\samples\rules.txt`。这份文档记录最新的比赛统计方向。旧 [handoff.md](../handoff.md) 只用于了解项目背景。

**目标是让 GRF 在推进比赛时产出统计，终场时把完整报告和赛果一起存入 SQLite。前端通过 Scala API 读取已保存的报告。** 足球经理系统已经存在，不重新设计生涯、球队、转会、训练或更衣室。保留 `matchplay` 服务比赛展示、回放和现有教练操作所需的内容，逐步解除统计对它的依赖。

**第一轮只做第 0、1 阶段。** 从一场含中场换人的真实比赛开始，打通引擎输出、事务落库、独立读回和无回放验证。先让新旧结果并行可对照，暂不切换正式页面，不删除旧类型。遇到无法确认的引擎语义或会破坏存档的选择，先停下向用户说明证据及影响。

### 已确定和待评审的边界

| 已确定 | 本稿建议，实施前可调整 |
| --- | --- |
| 统计不靠赛后遍历 `matchplay` 重算 | 把 C++ 原生采集和 Python 统计模块合起来作为引擎侧 |
| 比赛结束后数据库已有统计，前端直接查询 | 由 Scala 持有数据库写权限，使用既有生涯事务统一提交 |
| 现有半场停顿、换人、历史比赛和二维回放仍可用 | 中场保存带版本的累计统计状态，终场输出累计报告 |
| 不继续为每一种统计关系增加 Scala 领域类型 | 首版每场一份带版本报告，跨赛季查询按实际需求再加索引 |

最重要的验收条件是**在测试库中移走该场比赛的事件、关键帧和播放帧，停掉 GRF，重启后仍能查到同一份完整报告，打开速览、球队和个人三页，并导出统计。** 缺失回放时允许回放区显示不可用。测试不得删除用户存档。

## 1. 为什么要改

本机上游源码位于 `backend/football`，当前提交为 `3d9e754720a95621bba6475c4d3b0d56fe919014`。GRF 能推进比赛，也能提供比分、控球人、位置、运动和体能等观测。它的原生 `MatchData`、`SharedInfo` 没有现成的完整个人助攻、关键传球和失权报告。工程量主要来自统计口径、动作证据、上下半场衔接、身份对应和旧数据迁移。

已有材料各自回答不同问题。

- [GRF 领域模型与采集草案](../grf/grf-domain-and-facts.md)记录 C++ 证据和局限。沿用它的源码调查，调整其第 5、6 节的职责分配。动作识别、控球关系和统计归属尽量留在引擎侧。
- [统计需求](../statics.md)是目标清单。[当前统计口径](match-statistics.md)是迁移时的行为基线。现有口径存在近似值，不能一概作为正确答案。xG、xA、评分和医学预测暂不做。
- [Scala 后端说明](../backend/scala-backend.md)记录构建和启动方式。[球场类型设计](match-field-types.md)用于查旧类型和兼容关系，不再按其中的方向扩建统计类型。

### 需要拆开的四条实际依赖

| 位置 | 当前行为 | 迁移目标 |
| --- | --- | --- |
| [GRF 适配器](https://github.com/mengguangxuan/Football_club/blob/a240540882612f9956f4b40382ec70ea992cf77e/backend/src/main/scala/services/matches/utils/GrfMatchEngine.scala) | 接收事件、帧和快照，按本段阵容槽位解析球员 | 额外接收独立统计，验证身份与结果。渲染帧不再充当统计输入 |
| [MatchQuery](https://github.com/mengguangxuan/Football_club/blob/a240540882612f9956f4b40382ec70ea992cf77e/backend/src/main/scala/services/matches/api/analysis/MatchQuery.scala) | 读取比赛和全部播放帧，再交给 [RecordedMatch](https://github.com/mengguangxuan/Football_club/blob/a240540882612f9956f4b40382ec70ea992cf77e/backend/src/main/scala/services/matches/utils/RecordedMatch.scala) 及多层查询派生统计 | 新报告查询只读统计表。关系计算逐项移到引擎侧 |
| [WorldFrameTable](https://github.com/mengguangxuan/Football_club/blob/958debb5e3c5ca7d2181d8ff853ce4941a1df784/backend/src/main/scala/services/career/tables/WorldFrameTable/WorldFrameTable.scala) | 读取生涯时会调用 `MatchReplayTable.restore`。经 `GetMatchMessage` 查状态也会间接恢复回放 | 优先按生涯与比赛键读取报告。未命中时用不恢复回放的轻量状态查询区分未完赛、简略赛果、旧比赛和异常缺报 |
| [赛后分析页](https://github.com/mengguangxuan/Football_club/blob/a240540882612f9956f4b40382ec70ea992cf77e/frontend/src/pages/coachDesk/components/MatchAnalysis/index.tsx) | 报告以外还读详情里的参赛人、比分、乌龙球、采集标志和事件。个人失权从球队记录按最后控球人筛选 | 报告包含独立展示所需的数据。回放加载失败不阻断统计。个人失权归属由引擎侧给出 |

## 2. 目标数据通路

```text
Scala 比赛 API ── 本段阵容映射、比赛配置、续跑状态 ──→ Python 适配器
                                                       │
                                                GRF C++ 推进比赛
                                                       │
                                     原生接触、判罚、比分、控制变化
                                                       │
                                         引擎侧统计模块随比赛更新
                                                       │
Scala 校验并在同一事务写库 ←── 赛果、统计、回放、续跑状态 ──┘
    ├─ 生涯状态与赛果                 → 教练、生涯、积分榜
    ├─ 独立统计报告                   → 速览、球队、球员、跨场查询
    ├─ 展示事件、关键帧、播放帧       → 时间线、二维回放
    └─ 中场引擎快照与统计状态         → 下一次推进，终场清理
```

建议保留现有 Scala → Python → C++ 通路。C++ 在原生动作执行或判罚处提供必要证据，Python 负责跨步统计、半场衔接和输出。已有观测足够的指标先在 Python 做，缺失证据才改 C++。如果性能测量表明某项必须在原生层完成，再单独下移。不要把当前 Scala 的全部中间类型逐个翻译到 Python。

**写库边界。** 引擎负责算完，Scala 负责提交。现有推进流程已经占用 SQLite 事务。若 Python 再开连接写同一个库，可能争用写锁，还会使赛果、统计与重试回执分开提交。前端沿用已有生涯鉴权，不连接数据库，也不提供上传正式统计的接口。

## 3. 先约定引擎输出

以下为协议草案，不要求每一行生成一个 Scala 类。先用一个可序列化的小样本和契约测试固定边界。

| 内容 | 最少要表达什么 |
| --- | --- |
| 版本与范围 | 协议版本、统计规则版本、引擎构建标识、本段起止、累计到何处、哪些指标完整或部分覆盖 |
| 比赛摘要 | 双方、半场与终场比分、进球归属和乌龙球、出牌与换人等速览条目。保留时间和显示所需身份，跳转回放的定位信息可选 |
| 球队统计 | 双方各一份，包含控球时长、进攻防守计数、分区、失权类别与后果。保存分子分母，避免平均两半场百分比 |
| 球员统计 | 每名出场者的本场身份、球队、首发与分钟、进球、助攻、传球、失权及归因、跑动与门将项目。每项区分已确认零次与未采集 |
| 图表数据 | 热区格计数、平均站位及样本数、传球人到接球人的成功次数、夺回位置、危险失权摘要。只保存界面确需的证据，不嵌入完整回放 |
| 统计续跑状态 | 中场保存累计量、必要的未决裁判关联、采集覆盖和最后处理顺序。中场截断运动战控球、待决传球和跑动区间 |

### 身份、时间与归因

1. **身份随阵容生效。** 现有 GRF 按球队和槽位返回球员。由 Scala 给本场参赛人分配稳定标识并传入本段槽位映射，引擎统计按该标识累计，Scala 写库时校验并映射回 `AthleteId`。标识可直接复用现有球员 ID，作为不透明值传递。禁止按终场阵容重解释上半场。同一槽位上半场是 A、下半场是 B，应得到两行统计。0 分钟纠正首发不产生出场记录。
2. **时间独立。** 用环境步与必要的步内顺序处理事实，比赛时钟用于展示。按现有约定先推进至中场，再推进至终场。第二段接收第一段累计量，返回全场累计值，Scala 不再相加。中场统计与续跑快照要匹配同一比赛、进度和协议版本。
3. **归因保留未知。** A 传给 B，B 触球后 C 得球。可以确认球队易主时先计一次。只有实际接球动作和控制变化足以支持时，才记 B 接球未控住。个人技术失误还需排除传球不可接、折射、干扰等。不能同时扣 A 和 B，也不能仅凭最后控球者判责。
4. **球队与个人统计分别校验。** 比分包含对方乌龙与未归属进球。个人进球之和未必等于球队比分。进球、助攻、传球连接、出场区间等应可相互核对。GRF 的疲劳观测与生涯结算体能继续分开，后者由 Scala 按现有规则结算并写入报告。

## 4. 数据库与失败处理

建议先在 `matches/tables/` 新建 `MatchReportTable/`，按课程要求放表方法与初始化文件。主键为 `(world_id, match_id)`，记录终场生涯版本、报告结构版本、统计规则版本、来源、完整性和报告正文。首版可使用 JSON 正文，避免在每个生涯快照内重复保存整份报告。后续有跨赛季检索需求时，再按球员或球队增加可索引的明细，确保只有一份权威结果。

- **中场** 在 [MatchEngineStateTable](../../backend/src/main/scala/services/matches/tables/MatchEngineStateTable/MatchEngineStateTable.scala) 所属的续跑存储中并存统计状态和 GRF 快照。中场数据不标为正式终场报告。中场换人修改下一段映射，不覆盖上一段累计。
- **终场** 在 [AdvanceMatchMessage](../../backend/src/main/scala/services/matches/api/AdvanceMatchMessage.scala) 中显式校验统计并随现有 `writeChanges` 传递。用 [WorldFrameWrites](https://github.com/mengguangxuan/Football_club/blob/958debb5e3c5ca7d2181d8ff853ce4941a1df784/backend/src/main/scala/services/career/tables/WorldFrameTable/WorldFrameWrites.scala) 的 `afterPersist` 在同一连接内保存回放、写入报告并清理续跑状态。该回调在数据库事务提交前执行，写入失败必须向外抛出并回滚。
- **重试** 沿用 `operationId`、请求内容和版本校验。已成功的重复请求返回原回执，不再运行 GRF。未提交就失败的请求只保证数据库不重复结算，不能假设重新模拟的轨迹一定相同。禁止无条件覆盖已确认报告。
- **异常** 新协议启用后，报告缺失、版本不支持、球员越界或比分矛盾时拒绝提交并保留上次可恢复进度。允许缺少明确标为可选的单项指标。旧协议和新协议要可区分，避免异常时静默降级为空报告。
- **历史** 终场报告绑定完成版本。若提供历史版本查询，早于终场的版本不能看到未来报告。统计读取始终使用已鉴权的生涯 ID，禁止跨生涯读同名比赛。

## 5. 分阶段实施与退出条件

| 阶段 | 工作与主要入口 | 做完如何判断 |
| --- | --- | --- |
| 0　固定基线 | 阅读 [grf_match.py](../../backend/tools/grf_match.py)、[原生补丁](https://github.com/mengguangxuan/Football_club/blob/3e5513e54c7f8ad19e8e4fa5833186b6144226ce/backend/tools/grf_facts.patch)、[MatchReport](../../backend/src/main/scala/services/matches/objects/apiTypes/MatchReport.scala) 及现有测试。列出现有页面和导出所需字段、来源、缺失值和版本 | 留下同一场比赛的新旧对照样本及字段表。GRF 当前配置不保证重复模拟一致，比较必须使用同一次运行的输出 |
| 1　最小闭环 | 先利用已有进球、射门、比分与阵容映射，增加中场累计、终场报告、SQLite 表及独立读取测试。暂时保留旧页面的数据来源 | 换人前后的进球和射门分别归属。重启后不加载回放可以读回这些字段。重试、写入失败回滚和跨生涯隔离测试通过 |
| 2　迁移已有统计 | 按传球与助攻、控球与失权、位置与跑动、门将和裁判分批迁移。每批记录旧口径与新结果的差异 | 现有三个页面和 JSON 导出的字段都有来源。差异能解释，未知值不伪装成零。通过数据量与推进耗时对比 |
| 3　补原生证据 | 对仍缺证据的指标集中调整原生导出。优先真实触球分支、直接控制变化、判罚与重启，再评估射正、扑救、抢断和对抗 | 每个新增指标有正例、反例和证据不足样例。开关采集不改变相同初始条件下的模拟行为。未经验证的指标不阻塞已覆盖项切换 |
| 4　切换读取 | 新比赛先读报告表，改造 [GetMatchReportMessage](../../backend/src/main/scala/services/matches/api/GetMatchReportMessage.scala)、球员和球队查询及三个前端视图。逐场标记来源以便回退 | 停引擎、隔离回放后，完整报告、个人筛选与页面展示均正常。普通赛后查询不执行回放 SQL |
| 5　兼容与精简 | 处理旧档，盘点调用者和持久化格式，移除新比赛不再需要的 Scala 推导路径。最后才精简 `matchplay` | 新版统计不依赖完整事件或帧类型。回放、旧档、教练操作、体能、更衣室和积分榜回归通过 |

### 旧比赛和八个独立查询怎么处理

- **旧完赛档** 可用现有算法一次性生成带旧口径和覆盖标志的报告。按场幂等，先在副本验证。无法还原的字段为未知，不补造新事实。迁移前隔离旧读取路径，新版已落库比赛不得回退到回放重算。
- **旧中场档** 优先在原版本完成比赛再迁移。缺失上半场累计量时不可把下半场冒充全场。无法兼容的快照给出清晰提示，保留原档。
- **简略结算** 继续只提供确有的赛果。区分无详细统计与正式报告损坏。未完赛保持 409，找不到比赛保持 404。
- **API** 保留前端一次请求整份报告的用法。`getmatchanalysis`、`getplayermatchstats`、`getteammatchstats`、`getplayermovement`、`getpassingnetwork` 可从报告选择数据。另四个查询 `getpassoutcomes`、`getscoringrelations`、`getpossessions`、`getturnovers` 返回逐条关系，无法从总数还原。逐一核对消费者，决定保留独立明细或版本化退役。未决定前保留兼容入口，不能无提示改成返回空数组。
- **类型** 现有 `TeamAnalysis.losses` 直接嵌入 `TurnoverImpact`，将现有报告原样序列化只能验证落库，不能算完成解耦。新统计只保留要展示的摘要和必要的时间定位。对 `matchplay` 内每个准备删除的类型，先查存档解码、事件列表、战术和更衣室依赖。

## 6. 下一次工作清单

1. 用 `git status -sb` 核对工作区。交接时已有用户的 `.gitignore` 改动，不纳入本次提交。遵守项目的分层测试与提交约定。
2. Windows 工程根目录为 `D:\2026autumn\software_making\football`。本机 WSL 发行版为 `Ubuntu-24.04`，解释器为 `/home/mengguangxuan/touchline-grf/venv/bin/python`。先确认有效。构建脚本 [build_grf_linux.sh](../../backend/tools/build_grf_linux.sh) 从 `backend/football` 的 Git 提交导出源码并应用补丁。不要只修改生成目录或未纳入构建的上游工作树。新引擎先用独立运行目录验证，保留旧快照所需环境。
3. 先跑现有 [Python 测试](../../backend/tools/test_grf_match.py)、[单元测试](../../backend/src/test/scala/services/system/FootballUnitTests.scala)、[集成测试](../../backend/src/test/scala/services/system/FootballIntegrationTests.scala) 和 [完整比赛测试](../../backend/src/test/scala/services/system/FootballBackendSmoke.scala)。命令和环境变量见 [Scala 后端说明](../backend/scala-backend.md)。新增测试按统计规则、协议、事务、真实比赛、页面的顺序组织。
4. 第一个可合并变更聚焦“同一场含中场换人的比赛，终场后从新表独立读回个人进球和射门”。用 [MatchReportSmoke](../../backend/src/test/scala/services/system/MatchReportSmoke.scala) 和 [旧档样例](https://github.com/mengguangxuan/Football_club/blob/958debb5e3c5ca7d2181d8ff853ce4941a1df784/backend/src/test/scala/services/system/ArchivedAnalysisRegression.scala) 做对照。不要先删除 61 个文件或先改页面。
5. 阶段交接记录已覆盖指标、缺失证据、测试输出、构建版本、回退入口及下一项。若新增统计需要修改 GRF 比赛行为、破坏旧档或改变对个人失误的归责标准，先报告，等用户决定。
