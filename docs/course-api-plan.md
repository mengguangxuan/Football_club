# 课程验收 API 开发计划

2026-12-31 · [项目交接](handoff.md) · [课程审计](course-code-audit.md) · [服务约定](../AGENTS.md) · [战术操作目录](tactics/tactics-api-catalog.md)

这份清单维护课程版的范围、顺序和进度。先消除书面规范偏差，再让教练能查明「哪套战术真正上过场」和「换掉一名球员会留下什么空缺」。保留玩家的首发决定权。假期再改 GRF 和复杂战术表达。

## 1. 验收顺序与统计

| 批次 | 完成标准 | 状态 |
| --- | --- | --- |
| P0.1　无请求消息 | 第 25、26 条。公开的 ListClubs 和 14 个内部消息统一用无参消息类。前端仍发 `{}`，启动、导入、选队与市场扩充保持原行为 | [已验证](#6-验证记录) |
| P0.2　AI 调用 | 第 20、21 条。文本和结构化生成遵循统一消息入口，数据库事务内只准备任务，释放连接后才推理。返回时重新检查身份和版本，测试超时、失败和过期 | [已验证](#6-验证记录) |
| P0.3　数据访问 | 第 36、38 条。按[六个表的清单](course-code-audit.md#52-表sql-和事务)处理 8 处内联 SQL，核对 SQL 与方法顺序、参数绑定、提交和回滚 | [已验证](#6-验证记录) |
| P0.4　其余明确偏差 | 第 16、22、24 条。整理局部导入、显式读取时钟和财务资源、为按场分组的出场记录命名。按[审计第 5 节](course-code-audit.md#5-书面规范逐条核对)跟踪其余复核项 | [已验证](#6-验证记录) |
| P1　首批业务操作 | 战术版本追溯、阵容深度和排阵建议。用同一套数据演示保存、选人、比赛生效和赛后核对 | [已验证](#6-验证记录)，已新增 5/5 个消息 |
| P2　按时间选做 | 下表其余操作按完整场景交付。先保留轮换、训练调整和赛季分析，再考虑简化关系和转会预览 | 待开发 |

[审计基线](course-code-audit.md#1-各服务有多少类型和操作)有 126 个非 DTO 顶层类型、113 个消息文件，其中 52 个公开、61 个内部。课堂的 2～3 倍用于发现缺口，书面规范未规定计算方式。P0 只改现有实现。消息、路由和调用器合计一项，纯函数、测试、候选和已有消息的复用都不增加 API 数。

下表按所属服务计数，明细中的操作名省略 `Message`。战术编号沿用[原目录](tactics/tactics-api-catalog.md)，T01–T71 原有 9 项已实现、37 项扩展、25 项研究候选，仅纳入下文选定的项目。M03 与审计中的 `GetTacticUses` 是同一项。

| 服务 | 基线消息数（公开） | P1 拟增消息 | P2 选做消息 |
| --- | ---: | ---: | ---: |
| tactics | 11（9） | 1 | 2 |
| matches | 22（11） | 2 | 2 |
| athlete | 11（1） | 1 | 2 |
| squad | 14（6） | 1 | 1 |
| training | 5（2） | 0 | 4 |
| dressingroom | 8（4） | 0 | 2 |
| competition | 8（4） | 0 | 2 |
| finance | 5（3） | 0 | 2 |
| accounts、career、ai、timeline | 8（6）、9（2）、2（0）、10（4） | 0 | 0 |
| 合计 | 113（52） | 5 | 17 |

状态随代码更新为「待开发 → 后端通过 → 页面接入 → 已验证」。内部消息由实际调用方集成验证，跳过页面步骤。读操作共用 `ReadAt`，历史查询锁定生涯版本，时段按起含止不含处理。公开写入带 `WorldWrite`，路由提供可信身份，成功返回 `WorldUpdate`。内部写入复用发起方的事务和版本。表中返回值描述业务内容，多字段响应放在所属服务的 `objects/apiTypes/`。

## 2. P1 首批业务操作

### 战术版本与比赛生效

| 编号及操作 | 服务与入口 | 输入 → 输出 | 复用与验收 | 状态 |
| --- | --- | --- | --- | --- |
| T05 `GetTacticHistory` | tactics 公开读 | 球队、战术 ID、分页 → 版本号、提交版本、教练、下一页 | 版本选择器读 [TacticTable](../backend/src/main/scala/services/tactics/tables/TacticTable/TacticTable.scala)。同一日历时刻可有多版，翻页不混入后续提交，错队不可见 | [已验证](#6-验证记录) |
| T06 `CompareTactics` | tactics 页面纯函数，暂不计消息 | 两份 Tactic → 阵型、参数、条目、倾向和人数上限差异 | 用已有 GetTactic 读取两版。单纯改名或重排要与有效规则改变分开。出现跨服务调用需求再提升为消息 | [已验证](#6-验证记录) |
| M03 `FindMatchPlanUses` | matches 公开读 | 球队、战术版本集合、时段 → 场次及已生效区间、待确认计划 | 复盘读取 [DetailedMatch](../backend/src/main/scala/services/matches/objects/matchplay/DetailedMatch.scala) 的开场方案和正式调整，按 MatchClock 排序。pending 单列，简赛标明无详情 | [已验证](#6-验证记录) |

**演示**　赛前保存 v2、v3，用 v2 开场。中场提交 v3 后先查询一次，确认调整后再查一次。应能看见两版的差异及准确的生效分界。仅保存的版本、未确认的调整都不算上场。

### 阵容与推荐

| 编号及操作 | 服务与入口 | 输入 → 输出 | 复用与验收 | 状态 |
| --- | --- | --- | --- | --- |
| A01 `EvaluatePositionSuitability` | athlete 内部读 | 已读球员、位置集合 → 每人各位置适应程度、相关能力与缺项 | S01、M08 批量复用 AthleteProfile 和 AthleteAttributes。区分未记录与明确为零，列明评分依据，避免重复查库 | [已验证](#6-验证记录) |
| S01 `GetSquadDepth` | squad 公开读 | 球队、阵型、时点 → 各槽位可用人选、同时可覆盖的席位、空缺 | 一线队与转会中心复用 GetRegisteredSquad 读取的球员和 A01。两席只有同一名合适球员时最多覆盖一席 | [已验证](#6-验证记录) |
| M08 `RecommendLineup` | matches 公开读 | 球队、比赛、战术版本、锁定的 LineupAssignment → 首发、替补、缺口和理由 | 复用 S01 的候选与适配结果。全队共同分配，保留锁定人选，排除不可用球员，最多 12 名替补，其中至多一名门将。人数不足时不伪造完整阵容 | [已验证](#6-验证记录) |

**演示**　甲能踢中场和边锋，乙只能踢中场。即使甲排在名单首位，也应推荐乙踢中场、甲踢边锋。倒置输入顺序结果稳定。锁定甲踢中场时保留选择并提示边锋缺口。对手自动采用推荐，玩家主动采纳才替换草稿。开赛仍由 [StartMatch](../backend/src/main/scala/services/matches/api/StartMatchMessage.scala) 校验双方名单，推荐不写生涯。

## 3. P2 选做清单

下列编号只表示本计划的候选操作。实现前先核对是否已有足够数据供页面直接计算，若能复用就从拟增消息数中扣除。

| 编号及操作 | 服务与入口 | 输入 → 输出 | 调用场景与边界 | 状态 |
| --- | --- | --- | --- | --- |
| T21 `GetPlayerInstructions` | tactics 公开读 | 战术板、球员 → 适用条目和来源 | 助教交代任务。个人指令随原球员离场，槽位指令保留 | 待开发 |
| T26 `FindTacticalReplacements` | tactics 公开读 | 战术板、槽位、必需规则 → 候选和失效条件 | 换人预览复用 T21、S01。能踢该位置不保证满足持球门槛 | 待开发 |
| A02 `CompareAthletes` | athlete 公开读 | 球员集合、目标位置 → 能力差异和适配依据 | 阵容与转会对比复用 A01，同位置下可直接追溯到原始能力 | 待开发 |
| A03 `GetConditionHistory` | athlete 公开读 | 球员、时段 → 体能与伤停变化 | 轮换页读球员版本。区分生涯体能和 GRF 场内体能 | 待开发 |
| S02 `GetAthleteClubHistory` | squad 公开读 | 球员、时段 → 历次球队归属和有效期 | 球员档案读 SquadMembership，转回原队保留两段经历 | 待开发 |
| M09 `GetPlayerAppearanceHistory` | matches 公开读 | 球员、时段 → 逐场报名、首发、出场时长 | 轮换页复用 PlayerState、PlayingTime。未登场、登场零毫秒、简赛缺记录分别展示 | 待开发 |
| M10 `GetHeadToHead` | matches 公开读 | 两队、时段 → 交锋列表与战绩 | 赛前资料复用 MatchResult，主客场调换后仍按指定球队统计 | 待开发 |
| L01 `FindTacticSessions` | training 公开读 | 战术版本集合、时段 → 排期、结算、参与者与位置 | 战术页按版本反查 TrainingSession。计划名单与实际结算分列，不推断个人职责 | 待开发 |
| L04 `PreviewTrainingEffects` | training 公开读 | 课程、名单 → 预计体能变化和假设 | 训练页复用 TrainingRules。恢复不超过 100，预览不产生提前离场等正式事件 | 待开发 |
| L05 `CancelTraining` | training 公开写 | 训练 ID → 取消回执 | 日历仅允许取消未开始的课，保留取消历史，推进后不再扣体能 | 待开发 |
| L06 `RescheduleTraining` | training 公开写 | 训练 ID、新时段 → 改期回执 | 复用排期校验，排除自身。与其他课冲突则保留原计划 | 待开发 |
| D01 `GetRelationshipChanges` | dressingroom 公开读 | 球队、人物、版本范围 → 有向关系变化 | 工作台和更衣室区分甲对乙与乙对甲，缺证据时不归因于同期谈话 | 待开发 |
| D02 `EvaluateConversationImpact` | dressingroom 内部 | 谈话、任职、出场事实、原评分 → 有界变化建议和依据 | 先确定评分规则，再由谈话提交路径校验和记录。AI 回复不能直接改分，重试不重复计分 | 待开发 |
| C01 `GetRecentForm` | competition 公开读 | 赛季、球队、场数 → 最近战绩及主客场拆分 | 积分页复用正式赛果，未完赛剔除，场次不足按实际返回 | 待开发 |
| C02 `GetRelegationSituation` | competition 公开读 | 赛季、球队、降级名额 → 距安全区分差和剩余场次 | 工作台复用 GetStandings 和赛程。不同赛季单算，不能把实时积分回写开局预算 | 待开发 |
| F01 `PreviewTransferBudget` | finance 公开读 | 买卖双方、拟成交价 → 交易后双方余额和可再投资额 | 转会页复用 GetClubFinances 和结算规则，预览不写账，提交仍检查最新余额 | 待开发 |
| F02 `GetTransferHistory` | finance 公开读 | 球队或球员、时段 → 已支付交易和净支出 | 账本查询使用 TransferPayment。报价和谈判未成交不计，卖价与可再投资金额分列 | 待开发 |

## 4. 复用现有能力与延期范围

- **先接已有数据。** 单场传球、直塞与射门分析继续读取 GetMatchReport。单队训练明细、个人训练负荷和共同训练记录先用 GetTrainingSessions 筛选。战术覆盖 L03 先按完成记录汇总。版本浏览可用 GetRevisionPage。参考[尚无页面入口的调用器](course-code-audit.md#4-前后端对应和未接入的调用器)。
- **更衣室缩减方案。** 保留原文和方向，评分替换复杂关系分类前先确认竞争早退、出场不满、旧记录及测试的去留。D01 可先比较当前关系，D02 依赖评分规则。未实施前沿用现有关系模型。
- **假期再做。** 指定接球人与目标空间、跨事件配合、更多防守任务、任务熟练度、关系影响传球、生涯体能进入 GRF，以及需要引擎补录证据的 M04、M05。当前查询能说明哪版战术何时生效，无法据此证明某次传球由它引起。合同、租借和多赛季经营不列入本轮验收。

## 5. 完成一项怎样验收

1. 用两个应有不同结果的固定局面和一个缺失证据或边界局面测试规则，再验证跨服务组合。新消息只调用所属服务允许的接口，内部消息不注册 HTTP。
2. 公开消息同步注册路由和同名调用器，标明实际使用页面。校验读取版本、权限和空结果。写操作还须验证失败回滚及同一操作 ID 重试。
3. 按[项目验证约定](../AGENTS.md#五验证提交与推送)逐项执行针对性测试，每个功能模块集中做一次完整回归、联调和提交推送。更新本表的状态与证据，按[复算脚本](course-code-audit.md#6-验证记录与复算)更新实绩，保留原审计基线。

## 6. 验证记录

### P0.1 · 2026-12-30

15 个无输入操作均为 `final case class XxxMessage() extends NoRequestMessage[Response]`。12 个初始化消息、GetOpeningTeamIds 和 ExpandMarkets 只供后端调用。复算得到 113 个业务服务消息文件、52 条公开路由、52 个前端调用器，与基线一致。

| 验证层次 | 证据 |
| --- | --- |
| 单元与 HTTP | [ListClubsTest](../backend/src/test/scala/services/accounts/ListClubsTest.scala) 检查空对象往返与唯一公开路由。[账号集成测试](../backend/src/test/scala/services/system/AccountBackendSmoke.scala) 连续执行两次正式初始化，核对 20 家俱乐部、无开局时全部不可选、导入测试开局后仅对应两队可选 |
| 本地导入 | 在临时库运行 ImportRatedOpening，核对 2,991 条初始能力和 76 家引援俱乐部。用 ImportPremierLeague 再读同一开局，仍只有一条记录。在另一临时库单独运行 ImportRecruitmentSquads，导入 76 家俱乐部 |
| 后端回归 | `sbt compile` 和 [FootballBackendSmoke](../backend/src/test/scala/services/system/FootballBackendSmoke.scala) 通过，覆盖服务边界、临时库集成、GRF 演练和完整生涯。启动测试在空库执行市场扩充检查，未另行构造待扩充的旧存档 |
| 前端 | [请求测试](../frontend/tests/requests.test.mjs) 按实际调用方式省略 ListClubsApi 构造参数，检查 POST 路径与 `{}` 请求体。67 项测试及生产构建通过 |

### P0.2 · 2026-12-30

[文本生成](../backend/src/main/scala/services/ai/api/GenerateTextMessage.scala)与[结构化生成](../backend/src/main/scala/services/ai/api/GenerateStructuredMessage.scala)都通过 `plan(connection)` 准备任务。私聊、预算、转会和战术助教沿用[分阶段执行](backend/ai-service.md#事务边界)。复算仍有 113 个业务消息、52 条公开路由和 52 个前端调用器。逐个检查编译后的类，113 个均为实现或继承 `APIMessage` 的 final 类，并提供返回 IO 的 `plan(Connection)`。

| 验证层次 | 证据 |
| --- | --- |
| 生成和复核 | [AIRegression](../backend/src/test/scala/services/ai/AIRegression.scala) 和 [TranslationTest](../backend/src/test/scala/services/tactics/TranslationTest.scala) 检查准备时未发送请求、超时、异常、非法输出与分项复核。第二轮可追加校验反馈，原始上下文保持不变 |
| 身份与版本 | [DeferredReadRegression](../backend/src/test/scala/services/system/DeferredReadRegression.scala) 在任务开始时检查准备连接已经关闭，核对成功、超时 504、版本过期 409 和返回前注销 401 |
| 业务写入 | [OfflineAIRegression](../backend/src/test/scala/services/system/OfflineAIRegression.scala) 先准备私聊和询价，提交询价后再提交原私聊，确认旧回复未写入。战术翻译报告停用，财务按本地规则处理。重放预算申请沿用同一回执，询价与申请合计只推进 35 分钟 |
| 后端回归 | `sbt compile`、AIRegression、OfflineAIRegression 和 [FootballBackendSmoke](../backend/src/test/scala/services/system/FootballBackendSmoke.scala) 均通过，包括 GRF 演练与完整生涯。Python 适配层 3 项测试通过。另用本地模拟程序验证文本和结构化输出的跨进程调用，未访问真实模型 |

### P0.3 · 2026-12-31

[审计清单](course-code-audit.md#52-表sql-和事务)中 6 张表的 8 条 SQL 已提取为方法前的私有常量。对照 `ddb4041`，忽略排版空白后这 8 条语句和原来的参数绑定顺序一致。另将比赛报告的读写语句分别放到对应方法前，拆开快照的保存与删除，并为按球队、按球员及全部归属查询分别固定参数位置。复查 29 个 `*Table.scala` 文件，82 处 `prepareStatement` 均直接使用紧邻执行方法的私有 `...Sql` 值。

| 验证层次 | 证据 |
| --- | --- |
| 比赛存储 | [快照测试](../backend/src/test/scala/services/matches/MatchEngineStateTableTest.scala) 检查覆盖、删除后回滚、重复删除与不同生涯和场次的隔离。[比赛报告测试](../backend/src/test/scala/services/matches/ManagerReportTableTest.scala) 核对历史可见性与不兼容数据。[赛程测试](../backend/src/test/scala/services/matches/PlayingMatchTest.scala) 检查空库、首次写入与另一生涯 |
| 归属与财务 | [VersionedCareerSmoke](../backend/src/test/scala/services/system/VersionedCareerSmoke.scala) 核对两次转会前后的历史阵容及市场名单。[FinanceRegression](../backend/src/test/scala/services/system/FinanceRegression.scala) 核对谈判、预算、交易回滚、重复提交和买卖双方余额 |
| 本地开局 | 通过 ImportRatedOpening 导入临时库。在副本中移除一名市场球员的能力记录，HTTP 开局返回 409，生涯、球员版本、赛程和归属表均为空。补回记录后开局成功，2,991 名球员中有 76 家引援俱乐部的 2,366 人。重复列入两队的球员只归属 Racing，重启后名单与版本不变 |
| 后端回归 | `sbt compile`、MatchEngineStateTableTest 和 [FootballBackendSmoke](../backend/src/test/scala/services/system/FootballBackendSmoke.scala) 通过。完整回归使用 `FOOTBALL_AI_ENABLED=0`，包括 GRF 演练与完整生涯 |

### P0.4 · 2026-12-31

业务服务内的局部导入已移到文件顶部。会话签发与校验在 IO 执行时读取时钟。财务资源首次读取后复用同一份不可变数据。按场分组的出场记录改用 [MatchAppearances](../backend/src/main/scala/services/matches/objects/apiTypes/MatchAppearances.scala)，供更衣室查询使用。复算有 53 个 DTO，业务消息仍为 113 个，公开路由和前端调用器各 52 个。

[BoardPolicyTest](../backend/src/test/scala/services/finance/BoardPolicyTest.scala) 验证重复读取、赛季切换、预算和转会估价。[PlayingMatchTest](../backend/src/test/scala/services/matches/PlayingMatchTest.scala) 验证分组、序列化和终场时刻替补上场，区分未登场与出场零毫秒。`sbt compile` 和 [FootballBackendSmoke](../backend/src/test/scala/services/system/FootballBackendSmoke.scala) 通过，覆盖账号会话、财务、更衣室、GRF 演练与完整生涯。

### P1 · T05 与 T06 · 2026-12-31

[战术版本历史](../frontend/src/pages/tactics/components/TacticHistory.tsx)接入新增的 [GetTacticHistory](../backend/src/main/scala/services/tactics/api/GetTacticHistoryMessage.scala)，复用 GetTactic 读取旧版详情。T06 在[页面内计算](../frontend/src/pages/tactics/functions/compareTactics.ts)，不增加消息。复算得到 126 个非 DTO 顶层类型、55 个顶层 DTO、114 个业务消息，其中 61 个内部、53 个公开。53 个调用器中有 46 个在生产源码直接实例化。

| 验证层次 | 证据 |
| --- | --- |
| 后端 | [TacticHistoryTest](../backend/src/test/scala/services/system/TacticHistoryTest.scala) 在同一日历时刻穿插另一套战术的保存，核对战术 V2、V3 分别对应生涯版本 1、3。保存 V4 后，原查询翻页仍只读到开局 V1。另测错队、独立生涯、非法游标和空页。[账号集成测试](../backend/src/test/scala/services/system/AccountBackendSmoke.scala) 覆盖跨账号 403、伪造 at 和指定历史版本。编译、独立测试与 FootballBackendSmoke 通过，包含 GRF 演练和完整生涯 |
| 前端 | [对比测试](../frontend/tests/tacticHistory.test.mjs) 区分改名、重排、条件、倾向、阵型和参数变化。去除重复规则，按组和跑动类型取最严格的人数上限。71 项测试、契约检查和生产构建通过。Vite 提示主包经最小化后仍超过 500 kB |
| 本机联调 | 使用临时开局库、Scala 后端与 Chromium。单版时未请求旧版详情。桌面端比较 V6 与 V7 的防守宽度、条目改名、传中倾向及套边人数上限。另一个请求保存 V8 后，原页面跨页比较 V1 与 V2，返回第一页仍以 V7 为最新。390 像素宽下可操作。草稿保留，查询未提交生涯。另核对 12 小时会话及过期后的 401 |

### P1 · M03 · 2026-12-31

[FindMatchPlanUses](tactics/match-plan-api.md#findmatchplanusesmessage) 已接入「战术设置 → 版本历史 → 比赛使用记录」。按原脚本复算有 126 个非 DTO 顶层类型、59 个顶层 DTO、115 个业务消息，其中 61 个内部、54 个公开。54 个前端调用器中有 47 个在生产源码直接实例化。

| 验证层次 | 证据 |
| --- | --- |
| 区间与权限 | [MatchPlanHistoryTest](../backend/src/test/scala/services/matches/MatchPlanHistoryTest.scala) 覆盖同毫秒事件排序、同版换人、切回旧版、对手隔离、简赛和序列化。[账号集成测试](../backend/src/test/scala/services/system/AccountBackendSmoke.scala) 核对跨账号 403、空版本集合与无效时间范围 400、开球时间上下界和历史可见性 |
| GRF | [VersionedTacticsSmoke](../backend/src/test/scala/services/system/VersionedTacticsSmoke.scala) 在真实确认窗口检查事务回滚、重复提交、仅保存与待确认。终场后读取旧版本仍可还原确认前的状态。`sbt compile`、独立测试及 FootballBackendSmoke 通过 |
| 本机验收 | 临时生涯中曼联对考文垂，开场采用 V2，中场提交 V3。确认前 V3 只有待确认记录。确认后分界为 2,700,000 毫秒、第 23 个事件。终场查询得到 V2 从 00:00 到 45:00，V3 从 45:00 到 90:00，两版合查计一场。未采用的 V1 无生效记录 |
| 前端 | [页面测试](../frontend/tests/matchPlanUses.test.mjs) 覆盖上海日期边界、缺少证据、场次计数和时钟精度。74 项前端测试、契约检查和生产构建通过。Vite 提示主包经最小化后仍超过 500 kB。Chromium 联调使用四个时点的测试库副本，核对报名、待确认、确认后和终场，以及日期筛选和 390 像素宽显示 |

### P1 · A01、S01、M08 · 2026-12-31

[阵容深度与排阵建议](frontend/frontend.md#阵容深度与排阵建议)已接入一线队、转会中心和比赛中心。[评分与分配规则](backend/scala-backend.md#阵容深度与排阵建议)在后端统一计算。按原口径复算，现有 126 个非 DTO 顶层类型、63 个顶层 DTO、118 个消息，其中 62 个内部消息含 12 个初始化消息，56 个公开消息均有前端调用器，49 个调用器在生产源码直接实例化。

| 验证层次 | 证据 |
| --- | --- |
| 位置与覆盖 | [PositionSuitabilityTest](../backend/src/test/scala/services/athlete/PositionSuitabilityTest.scala) 区分零分与未记录，核对能力变化和编解码。[DepthRulesTest](../backend/src/test/scala/services/squad/DepthRulesTest.scala) 检查一人多位、顺序稳定、锁定后缺口和总分最优 |
| 名单与报名 | [LineupRecommendationTest](../backend/src/test/scala/services/system/LineupRecommendationTest.scala) 在临时库验证伤停、人数不足、跨位补缺、非法锁定、历史版本、正式报名和只读性。三个消息共用一次后端编译和 FootballBackendSmoke，均通过 |
| 页面与联调 | [页面测试](../frontend/tests/lineupAdvice.test.mjs) 与其余测试共 77 项通过，生产构建通过，Vite 提示主包超过 500 kB。Chromium 联调验证草稿保留、锁定与主动采纳、390 像素宽转会页面、双方报名和跨账号访问控制 |
| 修正复测 | 曼联开局首次联调出现三名替补门将。限制为至多一名后，[LineupBenchTest](../backend/src/test/scala/services/matches/LineupBenchTest.scala)、名单集成测试和浏览器联调再次通过。实测 11 名首发、12 名替补，其中一名替补门将 |
