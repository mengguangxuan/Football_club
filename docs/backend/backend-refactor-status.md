# 后端服务边界重构实施记录

## 2026-12-22 Scala 与 GRF 的适配层

[ManagerMatchEngine](../../backend/src/main/scala/services/matches/utils/grf/ManagerMatchEngine.scala) 按顺序准备请求、调用 GRF、校验回执并组织结果。请求、状态、事件、回放和快照通过私有类型传递。GRF 在 C++ 中验证统计，Scala 用单一 `MatchReport` 保存结构版本 9 的报告。旧 ManagerProtocol 和旧调用入口已删除。[模块索引与复测方法](../grf/grf-manager-status.md#scala-适配层)列出各文件职责。

## 2026-12-22 报名、出场与赛后结算

以 `e785b91` 为起点。比赛版本只保存开场名单和 GRF 确认的球员状态。报名时冻结的 Athlete 继续保留。赛前改阵只改开场计划，未上场者不产生首发或出场事实。开球后的查询按球员 ID 关联回执，缺失、重复和越过比赛时钟的记录均不接受。

- GetMatchPlayersMessage 按球队返回完整名单。GetRecentMatchPlayersMessage 和 GetSettledPlayersMessage 返回 PlayingTime。三者从版本表提取开场计划、球员状态、时钟和结算校验字段，跳过冻结资料和整段事件历史。
- athlete 按本次终场版本处理实际入场者，含终场时刻才上场的替补。dressingroom 只在有正出场时长时解除用人不满。旧版详赛格式停用，见[后端说明](scala-backend.md)。
- 仍按每次提交保存整场版本。赛程和正式报告查询仍有读取完整 Match 的步骤。

## 2026-12-21 战术历史与更衣室结算

以 `569c6e5` 为起点。赛前修正更新 openingPlans 和报名名单。首次推进后，GRF 继续使用开场顺序映射球员索引，Python 用同一份开场输入校验快照身份。原生续跑游标还要计入射门等未公开的事件，不能用公开时间线长度替代。

- DetailedMatch.currentPlan 读取该队最后一次确认的 MatchPlan，无变更时返回开场方案。草稿只保存在 pending。改阵与换人可发生在同一毫秒，各有事件序号。删除按下标关联两套历史记录的 PlanApplied。
- ManagerMatchEngine 分开核验球员、事件和报告。连续改阵保留红牌锁定的空位。名单数组重新排序且人员、槽位、战术相同时不产生新草稿。
- ReviewMatchParticipationMessage 只接收时间轴步骤与参赛教练任期，通过 GetRecentMatchPlayersMessage 读取出场历史。更衣室不再拆解 Match 的状态和战术记录。

## 2026-12-21 比赛推进、出场和终场报告

以 `430ad4e` 为起点。AdvanceMatchMessage 在同一事务内直接处理续跑状态、坐标和正式报告。MatchWrite 根据比赛状态变化生成时间轴事件，追加比赛版本，调用 athlete 和 dressingroom 的结算消息。移除保存回调。GRF 仍由 C++ 判定规则及采集统计，Scala 按事件序号、时钟、球员索引、阵容变化和进球归属核验回执。新库只保存一份正式报告。

单队单场名单由 GetMatchPlayersMessage 提供。更衣室调用 GetRecentMatchPlayersMessage，按版本投影球员记录和执教任期，遇到简略赛果或任期变化结束连续记录。无任期参数时只查最近一场。体能结算仍由 GetSettledPlayersMessage 限定到发生终场的确切版本。三种查询的历史范围不同。

## 2026-12-21 单一路径切换

以 `958debb` 为起点。[项目约定](../../AGENTS.md) 要求同一业务只保留一条执行路径。HTTP 与内部调用使用同一个版本库、同一组领域消息和同一条时间轴。旧库处理和公开接口变化见 [后端说明](scala-backend.md)。前端尚未适配。

- [Main](../../backend/src/main/scala/services/system/Main.scala) 装配领域路由。[RouteAccess](../../backend/src/main/scala/services/system/RouteAccess.scala) 校验账号和存档身份。单版本写操作通过 [TimelineWrite](../../backend/src/main/scala/services/timeline/api/TimelineWrite.scala) 处理归属、重试、版本、事件和回执。开局和多步骤日历推进各自组织时间轴消息，数据库事务由 system 管理。
- 排期、保存战术、开赛、改阵、推进和简略结算全部使用版本表。删除 WorldFrameTable、CareerState、CareerSnapshot、CareerChange、WriteMatchFrameMessage 和 forFrame / forActor 分支。玩家只能改自己执教球队的阵容。战术由本队持有，开局为每队生成默认版本。
- training 按训练 ID 保存排期和结算版本，athlete 写入体能变化。dressingroom 按队保存关系版本和谈话，球员主动行动从 timeline 查询。终场同一事务追加比赛、GRF 报告、出场体能及关系变化。转会、换帅和追加赛季均使用同一时间轴。
- [边界回归](../../backend/src/test/scala/services/system/BoundaryRegression.scala) 原有 33 项白名单已清空并删除。扫描主源码的跨服务表、内部工具引用及已退役的世界对象名称。没有批准任何跨服务共享 Table 方法。此检查不能替代业务权限和事务测试。

## 早期实施记录

以下按当时进度记录。旧库、双路径及分阶段切换的说明已被上面的决定取代。

**2026-12-21 B3 比赛写消息**　HTTP 和独立版本库共用 StartMatchMessage、ChangeMatchPlanMessage、AdvanceMatchMessage 和 ResolveMatchSummaryMessage。四项操作各有一份比赛逻辑。[MatchWrite](../../backend/src/main/scala/services/matches/api/MatchWrite.scala) 统一追加单场版本，推进时一并保存续跑状态、坐标和报告。两种事务各自保留原来的请求键，重复请求直接返回回执。

- HTTP 由 当时的 WriteMatchFrameMessage 校验操作和世界版本，只提供本场所需的数据。在同一事务写入一个世界帧，推进时保留原有体能和更衣室处理。HTTP 仍可提交双方的阵容调整。
- 独立库调用同一条消息的 `forActor(actor).plan(connection)`。身份来自可信调用方，HTTP 请求体不能指定。开赛要求玩家执教其中一队，改阵要求当前任职与该队原任职一致且由玩家执教。时间轴分配提交版本，终场按版本扣减体能。

**剩余边界**　当时的遗留依赖清单 从 44 项降至 33 项。matches 中还剩 ScheduleMatchMessage、SaveTacticMessage 两处调用方，共 6 项。HTTP 的世界帧事务尚未切换至独立时间轴，战术来源和赛后更衣室处理仍有差异。下文较早的实施记录描述当时的状态。

**2026-12-21 B3 比赛存储与查询**　删除 `CareerState.matches`。开局、排期、开赛、改阵、推进和结算只向本库的 `match_versions` 追加比赛版本。HTTP 仍由 WorldFrameTable 管理写事务，比赛和世界帧在同一事务使用相同的提交版本。日历、积分、转会、换帅和更衣室按读版本调用 matches API。单场、球队赛程和正式报告共用一套查询，见 [HTTP 说明](scala-backend.md)。

**2026-12-21 B3 单场状态与续跑**　详赛只保存一种 DetailedMatch。报名和赛前改阵直接生成比赛名单，开球后由 GRF 确认。续跑表独立保存原生快照、物理步和事件游标，终场清除。原回放分段 API、MatchReplayTable 和世界快照中的回放拼接已移除。含旧详赛格式的快照返回停用提示。现有数据库不自动迁移。可选坐标回放按版本保存，见[API 说明](scala-backend.md)。HTTP 世界写入和独立版本库仍分别存在，使用相同的比赛模型与 GRF 适配器。

**2026-12-21 B3 详赛规则与旧回放边界**　新旧开赛消息共用报名查重与比赛初始化，改阵共用 GRF 阶段、锁定槽位和换人校验，推进共用确认后的赛况、实际出场及终场事件。新库保留任职和身份校验。体能计算由 athlete 的 [CalculateMatchFatigueMessage](../../backend/src/main/scala/services/athlete/api/CalculateMatchFatigueMessage.scala) 负责，新库在同一版本内校验终场并防止重复扣减。

旧库的回放分段表已收回 matches。career 通过 AppendArchivedReplaysMessage 和 GetArchivedReplaysMessage 读写，按生涯、版本和比赛 ID 隔离。只传归档事件和坐标，不传 CareerSnapshot。边界清单从 47 项降到 44 项。旧 HTTP 写入仍使用 WorldFrameTable，赛后更衣室处理仍传入全量状态。未切换数据库、路由或前端。

**2026-12-21 B3 正式报告**　旧库 HTTP 与新库内部 API 的新详赛均使用同一 GRF 经理协议。HTTP 仍使用旧库，尚未迁移到按版本组织的服务 API。移除了 Scala 的旧模拟入口与回放统计推断。现有非经理比赛只读，旧版报告不自动转换。新报告记录构建、规则、结构版本、提交版本及统计覆盖情况。新库按查询版本读取并核对赛果。详见[精简审计](scala-matches-simplification-audit.md)。

**2026-12-21 B3 战术 T2/T3**　[经理协议](../../backend/src/main/scala/services/matches/utils/grf/protocol/GrfRequest.scala) 使用协议 2。开场按双方冻结版本传入参数，调整只传变化的阵型或指令和必要槽位。C++ 在创建球队 AI 前初始化指令，确认时返回生效毫秒，Scala 核对回执并记录方案。重发原值不再刷新 AI，单独调整指令保留动态站位。升级与验证见[经理模式实施记录](../grf/grf-manager-status.md)。

**2026-12-21 B3 经理模式详赛**　独立库已能从开球推进到原生 FullTime，使用原有 Python 适配器和 C++ 经理模式构建。Scala 按队内编号绑定报名身份，保留出场毫秒、入退场时刻、罚下、原生体能和牌数。快照、正式报告与单场版本分开存储。旧库的 HTTP 接口仍照常运行。内部开赛命令接收可信调用方准备的双方阵容，尚未接入电脑选人。

**2026-12-21 B2 类型归属与换帅**　[球员类型](../../backend/src/main/scala/services/athlete/objects/athlete) 的 9 个定义及 GRF 能力编解码测试迁入 athlete。球员资料、位置、能力、体能、伤停由 athlete 维护，球队、管理层、教练、任职和球员归属由 squad 维护。新旧开局共用球员与阵容校验规则。SquadRules 和 GetSquadAtMessage 已移除 CareerState 参数，边界清单从 49 项降到 47 项。旧查询仍需传入归属、任职和球员集合，新库只用读版本、球队 ID 和生效时间查询。

**2026-12-21 B3 赛季与简略结算**　独立库已支持导入赛季、按球队读取赛程、推进到开球、简略结算和按版本计算积分。比赛侧的赛程准备、赛程规则和简略比分计算已去掉对 CareerState 的依赖，边界清单从 52 项降到 49 项。当时详赛和默认 HTTP 入口仍使用旧库。

**2026-12-21 战术 T1**　独立库新增 tactic_versions（2026-12-24 已迁至 tactics 服务），开局每队有一个默认战术。按读版本查询、同队追加、操作重试、并发竞争、故障回滚与跨存档隔离见 [VersionedTacticTest](../../backend/src/test/scala/services/system/VersionedTacticTest.scala)。TacticRules、LineupRules 和 PrepareTacticsMessage 已移除对 CareerState 的依赖。HTTP、训练和正式比赛尚未切换新库，详见[战术接入方案](../tactics/grf-tactics-implementation-plan.md)。

## 已经接入现有后端

- [Database](../../backend/src/main/scala/services/system/Database.scala) 的 `runTransaction` 让 `Either` 跨过事务边界。只有成功结果才提交。业务拒绝、异常、取消和提交失败都会回滚。HTTP 和两条导入命令使用相同语义。普通 `run` 在编译期排除直接返回 `Either` 的调用。每个 SQLite 连接启用外键。
- 启动和命令行调用服务初始化消息。选队、列出俱乐部改调 `HasCareerMessage` 与 `GetOpeningTeamIdsMessage`，账号服务不再读取生涯表。
- [边界检查](../../backend/src/test/scala/services/system/BoundaryRegression.scala) 对照当时的待清理清单检查主源码中的跨域 Table、内部工具和旧全量状态依赖。清单从 71 条减到 55 条，含 13 条跨域 Table 引用。这是按文件和符号记录的历史债务，不授权新增调用。该检查基于源文本，无法识别所有别名、动态 SQL 或改名后的全局对象，仍需代码评审。

## 独立存储已验证的路径

[VersionedStore](../../backend/src/main/scala/services/system/VersionedStore.scala) 通过各服务初始化消息建表。独立测试库没有旧世界快照和旧回放表。每个测试结束后释放临时库。

1. [CreateVersionedCareerMessage](../../backend/src/main/scala/services/career/api/CreateVersionedCareerMessage.scala) 接收已核验身份和一次性 `CareerSetup` 或带完整联赛数据的 `ImportedOpening`，复用现有球员与球队类型。创建生涯元数据，由球员和阵容服务分别写入资料、球队、教练、归属和任职，提交版本 0。完整开局的来源 ID、赛季、比赛和默认战术与这些记录一起提交，非法赛程会回滚整个事务。
2. [时间轴 API](../../backend/src/main/scala/services/timeline/api) 实现操作去重、版本分配、按顺序追加事件与回执、按版本或时刻解析、固定上界分页查询。数据表仅限 `timeline` 使用。回执按存档和操作 ID 区分，规范化请求只留摘要。新路径的球员身份、体能与 22 项能力不保存在时间轴中。
3. [TransferAthleteMessage](../../backend/src/main/scala/services/squad/api/TransferAthleteMessage.scala) 核验存档所有者、球员、目标球队、比赛状态和未生效归属。只更新本队员的归属记录和时间轴。若上一段归属恰在当前时刻开始，则追加撤销记录，保留旧版本可见的归属。
4. [GetRegisteredSquadMessage](../../backend/src/main/scala/services/squad/api/GetRegisteredSquadMessage.scala) 用同一读版本查归属、任职，跨域调用球员可用性 API。转出和转回可发生在同一日历时刻，通过版本号区分。
5. [competition](../../backend/src/main/scala/services/competition) 负责 CompetitionSeason、SeasonId、PointsRule、Standing。当前按存档和赛季保存一份不可变的赛季记录，含参赛队和初始积分，按创建版本限制可见性。暂未单拆 SeasonTeam 表。排名由同一版本下的初始积分和 matches.GetSeasonResults 返回的正式赛果推导。旧入口也通过 competition 的 API 计算排名。
6. [matches](../../backend/src/main/scala/services/matches/api) 按比赛和提交版本追加单场 JSON，查询时先确定每场最后可见版本。赛程查询使用左闭右开区间，积分查询只提取终场比分。简略结算按开球时的可用阵容和能力计算，写入 Finished、事件和回执，不生成出场或详细报告。
7. [timeline.AdvanceWorldMessage](../../backend/src/main/scala/services/timeline/api/AdvanceWorldMessage.scala) 允许到达最早未结算开球时刻。同期开球的场次全部处理后才能越过该时刻。当前只处理比赛阻塞，训练与球员行动留待 B4。
8. [AppointCoachMessage](../../backend/src/main/scala/services/squad/api/AppointCoachMessage.scala) 验证存档归属、比赛状态、球队和教练的当前及未来任职。同一瞬间替换刚开始的任期时追加撤销版本，其他情况下关闭旧任期。相同教练和控制方式的重复任命会被拒绝，原操作重试仍返回原回执。通过 [VersionedCoachTest](../../backend/src/test/scala/services/system/VersionedCoachTest.scala) 验证历史查询、回滚、战术权限和伤停截止时刻。
9. [StartMatchMessage](../../backend/src/main/scala/services/matches/api/StartMatchMessage.scala) 在同一读版本核对比赛、任职、可用阵容和球队战术，冻结报名球员。[ChangeMatchPlanMessage](../../backend/src/main/scala/services/matches/api/ChangeMatchPlanMessage.scala) 只允许调整玩家执教的球队。赛前修正保留全体报名，开球后草稿在 GRF 确认窗口后生效。
10. [AdvanceMatchMessage](../../backend/src/main/scala/services/matches/api/AdvanceMatchMessage.scala) 将单场版本、续跑快照或终场报告、体能变化和时间轴回执放在同一事务。[ApplyMatchFatigueMessage](../../backend/src/main/scala/services/athlete/api/ApplyMatchFatigueMessage.scala) 仅接收写入步骤和比赛 ID，回查当次结算的实际出场，按首发 12、替补登场 7、未登场 0 扣减生涯体能。按球员和比赛登记来源防重。场上体能由 GRF 单独管理。
11. [VersionedManagerSmoke](../../backend/src/test/scala/services/system/VersionedManagerSmoke.scala) 用独立临时库和真实 GRF 子进程验证赛前修正、草稿撤销、普通死球、中场、过期窗口、终场后注入失败再重试、历史版本、积分、换人及转会限制。同一分钟两次开启采样的推进按提交版本分别查询。

## 复测

从 `backend/` 使用 JDK 21 和 sbt。最后四条涉及完整比赛的命令需按 [GRF 实施记录](../grf/grf-manager-status.md) 配置 WSL 和经理模式引擎。开局核对命令还需要已生成的 `target/manager-opening.json`，会读取完整开局。其他单项测试无需该文件。

```powershell
sbt compile
sbt "Test / runMain services.system.BoundaryRegression"
sbt "Test / runMain services.athlete.AttributeRegression"
sbt "Test / runMain services.squad.RegistrationRulesTest"
sbt "Test / runMain services.system.TransactionRegression"
sbt "Test / runMain services.system.RouteTransactionRegression"
sbt "Test / runMain services.timeline.TimelineTableTest"
sbt "Test / runMain services.matches.PlayingMatchTest"
sbt "Test / runMain services.system.TimelineRegression"
sbt "Test / runMain services.system.TrainingRevisionTest"
sbt "Test / runMain services.system.VersionedCareerSmoke"
sbt "Test / runMain services.system.VersionedCoachTest"
sbt "Test / runMain services.tactics.TacticRulesTest"
sbt "Test / runMain services.system.VersionedTacticTest"
sbt "Test / runMain services.system.VersionedSeasonTest"
sbt "Test / runMain services.system.VersionedOpeningCheck target/manager-opening.json"
sbt "Test / runMain services.system.VersionedTacticsSmoke"
sbt "Test / runMain services.system.VersionedManagerSmoke"
sbt "Test / runMain services.system.FootballBackendSmoke"
sbt "Test / runMain services.system.ManagerMatchSmoke"
```

本轮先在旧实现复现了返回业务拒绝仍写入数据库的故障，修复后通过上述分层验证。时间轴测试覆盖并发同版本竞争、重复提交、同一时刻多版本、分页中新写入、缺回执和回滚。独立开局检查核对 20 支球队、625 名球员、250 场赛程和开局积分。[赛季回归](../../backend/src/test/scala/services/system/VersionedSeasonTest.scala) 覆盖开局回滚、同期开球、重复终场和历史积分。原有生涯流程和 24 人出场的 GRF 无回放流程也通过，二者仍使用原存档格式。

## 下一批工作

- 由后端提供电脑球队的自动选人。开赛目前仍要求提交双方名单。
- 后续工作台改用分领域查询和固定读版本。旧快照库没有自动迁移。
