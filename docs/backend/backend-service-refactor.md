# 足球经理后端重构方案与时间轴设计

> 2026-12-21 更新　后端已切换至单一时间轴。本文保留设计过程，当前入口和旧库处理以[重构记录](backend-refactor-status.md)为准。

**状态**　基于 `7e55bd7` 的实施设计。B0 已接入现有后端，B1 与 B2 的开局、查询和转会已在独立库跑通。下文第 1–7 节描述目标，当前范围见[实施记录](backend-refactor-status.md)。新约定见 [AGENTS.md](../../AGENTS.md)。当前 [GRF 经理模式](../grf/grf-manager-status.md) 仍需显式开启。

**比赛部分更新**　实施 B3 前先审阅[Scala 比赛服务精简审计](scala-matches-simplification-audit.md)。新方案取代本文比赛侧的独立报名、计划、出场和事件细表建议，采用版本化单场对象、独立正式报告、续跑快照及纯坐标回放，并给出旧类型和 API 的逐项退役清单。

**决策**　保留 Scala 3、Cats Effect、Circe、SQLite、单进程和一个事务入口。保留足球领域类型。每项事实确定一个写入服务。一次业务由发起它的 API 调用其他服务的 API 完成。取消“取出整个世界 → 自行修改 → 交回整个世界”的协议。时间轴保存版本、时刻和变化，历史对象由各服务按版本提供。

以一次换人检验这套设计。教练提交草稿时能回查草稿，当时球员仍在场。GRF 确认后才能查到实际换人。终场后可查询当时的阵容、球员能力和报告，即使球员后来转会、回放被删除，这些事实也保持不变。

**建议从 B0、B1 开始。** 先让事务失败可以可靠地撤销，再用一次转会验证新时间轴。等到单项写入和历史查询都成立，再迁移 GRF。第 2–4 节是服务、API 和表的对照，第 5 节给出 SQL，第 6–7 节说明业务流程与验收。

## 1. 参考示例与现状

课程材料位于本地工作区 `../samples/samples/`，材料不随本仓库发布。教学系统源码根目录为 `sample/18_*/backend/src/main/scala/`，房地产示例位于 `sample/20_*/Ts_project/backend/`，其 Scala 源码位于 `src/main/scala/`。

| 参考位置 | 采用的做法 |
|---|---|
| `rules.txt` 第 1、9、10、12、24、37 条 | 课程允许调用公开 API 和公开 Table。本项目选择跨服务只调用 API。服务内部按需复用 Table。领域值可作为公开契约传递 |
| `sample/backend-sample/src/main/scala/services/books/api/BorrowBookAPIMessage.scala` | 借书 API 调用用户 API 取得当前用户，用自己的图书表和借阅记录表完成操作。开赛 API 同样只取参赛资格、报名人员和指定战术 |
| 同示例 `routes/ApiRouter.scala`、`system/api/APIMessageRouter.scala`、`system/DatabaseSession.scala` | 系统负责组合路由和事务。各领域消息使用同一个 `Connection` |
| 教学系统 `microservices/dashboard/api/FetchDashboardAPIMessage.scala` | 只借鉴按页面返回课程摘要、任务和通知的做法。其跨表读取在本项目改由 API 组合 |
| 房地产示例 `ARCHITECTURE.md` 和 `services/analytics/api/messages/GetManagedListingAnalyticsApiMessage.scala` | 共享数据库、分领域维护表。查询分析前通过身份和房源接口确认资格 |

### 1.1 真正需要拆掉的依赖

[CareerState](https://github.com/mengguangxuan/Football_club/blob/958debb5e3c5ca7d2181d8ff853ce4941a1df784/backend/src/main/scala/services/career/objects/career/CareerState.scala) 同时承担存档格式、跨服务参数、业务写入结果和前端页面数据。单独删掉 `CareerTimeline` 解决不了后三项。基线有 11 个外部消息通过 [WorldFrameWrites](https://github.com/mengguangxuan/Football_club/blob/958debb5e3c5ca7d2181d8ff853ce4941a1df784/backend/src/main/scala/services/career/tables/WorldFrameTable/WorldFrameWrites.scala) 接收全量状态。它们是本次迁移的核对清单。

| 现有调用方 | 目标操作 |
|---|---|
| `tactics` 的 `SaveTactic` | 校验并追加战术版本 |
| `matches` 的 `ScheduleMatch、StartMatch、ChangeMatchPlan、AdvanceMatch、ResolveMatchSummary` | 写赛程或单场状态。球员体能由球员 API 更新，关系由更衣室 API 更新 |
| `squad` 的 `AppointCoach、TransferAthlete` | 只变更任职、归属。比赛是否进行中通过比赛 API 判断 |
| `training` 的 `ScheduleTraining` | 保存训练安排。完成训练时分开处理出勤、身体状态和日历 |
| `dressingroom` 的 `RecordConversation、TalkToPlayer` | 保存谈话，所需的任职与近期出场信息由其他 API 提供 |

还要消除三条旁路。[账号选队](../../backend/src/main/scala/services/accounts/api/ChooseClubMessage.scala) 和 [俱乐部列表](../../backend/src/main/scala/services/accounts/api/ListClubsMessage.scala) 直接读取存档表。世界表读写还会调用比赛回放表。[前端 useCareer](https://github.com/mengguangxuan/Football_club/blob/7e55bd79295d09c634b97c3ca1b700c4d9cbf249/frontend/src/pages/coachDesk/hooks/useCareer.ts) 在操作后重新拉取完整世界。这些调用也要替换，否则仍需保留全局存档。

## 2. 服务划分与领域类型

沿用 `backend/src/main/scala/services/<服务>/{api,objects,routes,tables,utils}`。先分出 `athlete、competition、timeline`，保留 `squad` 名称。现阶段教练只有身份、任职及谈话等场景，球队与任职一起校验。等教练拥有独立的履历、求职、成长等需要自行维护的事实，再评估拆出 `coach`。无需为了目录对称把 `squad` 改成 `team`。

| 服务 | 唯一写入责任与保留类型 | 明确边界 |
|---|---|---|
| `accounts` | `Account、AccountSession、ClubEntry`，账号、登录、选队 | 不读开局或存档表 |
| `career` | `CareerId`、存档归属、种子、开局来源和格式版本 | 负责创建存档、发起开局导入，不接管后续比赛、训练和积分 |
| `timeline` | 生涯时钟、版本、事件次序和操作回执。沿用 `WorldWrite、WorldUpdate、CareerEvent` | 仅管理时间和提交记录。不得修改球员、比赛等数据 |
| `athlete` | 从 `squad` 迁入 `Athlete、AthleteId、AthleteProfile、AthleteAttributes、AthleteCondition` 及相关值类型。从更衣室迁入 `AthleteAction、AthleteActionKind、PublicStatement` 及渠道、立场 | 负责个人状态和主动行为。所属球队以任期关系为准。提出转会申请不等于完成转会 |
| `squad` | `Team、TeamBoard、Coach、SquadMembership、CoachAppointment、SquadAt` 和招聘目录 | 负责归属及任职。可用性由球员服务判断 |
| `competition` | 从 `career` 迁入 `CompetitionSeason、SeasonId、PointsRule、Standing` | 维护赛季及初始积分，按正式赛果推导排名 |
| `tactics` | `Tactic、Formation、FormationSlot、FormationPoint、TeamInstructions、TacticalDirectives` 等 | 负责战术表达、版本和默认配置 |
| `matches` | `Match、MatchState、DetailedMatch、Player、MatchPlan、ManagerProgress、MatchReport` 等 | 负责赛程、战术生效、GRF、出场、报告和回放。不可写长期球员状态 |
| `training` | `TrainingSession、TrainingContent、TrainingState、TrainingEffect` | 训练计划、执行和实际效果。只提交训练依据，不设定球员最终体能 |
| `dressingroom` | `CoachConversation、Relationship、RelationshipPerson、RelationshipKind` | 记录谈话，评估行为对关系的影响。不能代写球员行动 |
| `system` | 现有 `APIMessage、APIRoute、RouteAccess、Database、Main` | 路由、可信身份、资源、事务。无足球业务表 |

**类型处理。** 保留 `Athlete` 与 `Player` 的区别，前者是生涯人物，后者表达某场比赛里的出场。保留原有 22 项属性及 `MatchClock`。公开类型直接引用，移动包时更新 import 和编解码测试，勿复制出第二套 ID、能力、位置、阵型或球员。跨服务引用公开值类型不授予写权限。已冻结的报名资料是比赛事实，允许包含当时的球员值，但不能写回生涯球员。

- `CareerSetup、ImportedOpening` 仅作为一次性的导入输入。导入时按领域拆分并校验，运行期不把它们当作当前状态。
- 取消 `CareerChange(state, events)`。保留 `CareerTimeline` 名称用于历史分页，元素改为轻量版本记录。停止对外提供带全量 `state` 的 `CareerSnapshot`。旧 `CareerState` 限于旧档读取或退役。
- 仅当原类型表达不了约束时新增类型。优先新增能区分读版本与写入凭据的内部类型、明确的训练反应以及少量 API 响应。不要为每张表复制领域对象。

## 3. API 设计

表内省略 `Message` 后缀。保留原消息名可继续使用同名小写路由。每个消息单独成文件，执行入口仍为 `plan(connection: Connection): IO[Response]`。写请求复用 `WorldWrite(worldId, expectedRevision, operationId)`，对外返回 `Either[CareerError, WorldUpdate]`，领域查询用各自的类型。多字段响应放所属服务的 `objects/apiTypes/`。

- **读**　`at` 表示已解析的 `ReadAt(worldId, revision, instant)`。一个组合查询只解析一次。资格判断的业务时刻另传 `effectiveAt`，不把未来训练时间当成已提交版本。
- **写**　`step` 表示时间轴为本次操作分配的版本及生涯时刻。只能在服务端创建，与同一连接上未完成的操作绑定。子消息收到它后不再申请版本。对外请求不得包含 `step`、任意事件列表或可覆盖现有状态的对象。
- **可见性**　外部命令由路由校验身份、存档和执教权限。内部消息仍是类型化 API，但无 HTTP 路由。其他服务不得从网络接受用户指定的“已验证”“已出场”等结论。批量读取按 ID 集合执行，结果按 ID 映射。需要完整集合时缺一项即失败。

### 3.1 消息目录

| 服务 | 对外或入口消息 | 关键内部消息与返回值 |
|---|---|---|
| `accounts` | 沿用注册、登录、退出、`ChooseClub、ListClubs` | `ResolveSession、GetAccount`。选队改调 `career.HasCareer(accountId)`，列表调 `GetOpeningTeamIds` |
| `career` | `CreateWorld、StartImportedCareer、GetCareer` | `HasCareer、GetOpeningTeamIds、GetCareerSeed`。命令行 `ImportOpening` 只登记模板。创建时调用各服务的批量初始化 API |
| `timeline` | `AdvanceWorld、GetWorldHistory、GetWorldAtTime、GetRevision` | `ResolveRevision、BeginOperation、ReserveRevision、AppendEvents、FinishOperation`，流程见第 5 节 |
| `athlete` | `GetAthlete、GetAthleteActions`，允许按球队、球员、时间、公开与否筛选 | `GetAthletes(at, ids) → Vector[Athlete]`，`GetAvailableAthletes(at, ids, effectiveAt) → Set[AthleteId]`，`ApplyMatchFatigue、ApplyTrainingEffects、SpeakPublicly、RequestTransfer、RequestMeeting` |
| `squad` | `GetSquad、AppointCoach、TransferAthlete` | `GetSquadAt(at, teamId, effectiveAt) → SquadAt`，`GetMemberships、GetAppointment、GetTeams`，沿用招聘导入 `ImportSquads` |
| `competition` | `AddSeason、GetStandings` | `GetSeason(at, seasonId) → CompetitionSeason`，`ValidateFixture` 校验参赛队与日期 |
| `tactics` | `SaveTactic、GetTeamTactics、GetTactic` | `PrepareTactics` 接受 `step` 和球队 ID |
| `matches` | 保留第 1 节五个比赛命令及 `GetMatch、GetMatchPlayback、GetMatchReport` 和球员、球队统计查询 | `GetNextKickoff、HasPlayingMatch、GetSeasonResults、GetRecentAppearances`。原 `PrepareFixtures` 改接受 `step` 与本域输入 |
| `training` | `ScheduleTraining、GetTrainingSessions` | `ListDueTraining(at, through)` 按结束时间、训练 ID 返回待办，`CompleteTraining(step, trainingId)` 每次结束一场训练 |
| `dressingroom` | `TalkToPlayer、RecordConversation、GetRelationships、GetConversations` | `PrepareTeamRelationships、ReactToTraining、ReviewMatchParticipation、ReactToStatement`。只传相关人员、场次、训练或行动引用 |

所有内部写消息都要接收 `step`。初始化同样遵守归属，例如 `career` 依次调用创建球队与教练、创建球员、登记归属与任职、创建赛季、赛程与战术、初始化关系的消息。每一步只收到本步骤所需的数据。原子创建失败时不留下半份存档。

**避免循环调用。** 一个业务流程只能有一个顶层命令。子 API 不重新调用顶层命令。例如 `AdvanceMatch` 调用 `ApplyMatchFatigue`，后者可以用只读的 `GetMatchPlayers` 取得已确认出场，不能再次调用 `AdvanceMatch`。每项提交只由顶层命令申请版本、追加事件和生成回执。就算多个服务都需要积分榜，也只调用 `competition.GetStandings`，不再增加通用转发服务。

### 3.2 从开赛看 API 的粒度

当前 [StartMatchMessage](../../backend/src/main/scala/services/matches/api/StartMatchMessage.scala) 调用 `GetSquadAtMessage` 后仍从 `state.athletes` 自行取人。目标代码的核心段如下，省略外层操作去重、错误处理和时间轴提交。所有查询共享同一读版本。这里的 `at` 为提交前读版本，`step` 为本次写入版本。和老师的借书示例一样，由发起操作的消息组织依赖。

```scala
// matches/api/StartMatchMessage.scala，示意。跨服务调用只传输入值和同一个连接。
for
  fixture <- EitherT(loadReadyFixture(connection, at, matchId))
  homeSquad <- EitherT(GetSquadAtMessage(at, fixture.home, at.instant).plan(connection))
  awaySquad <- EitherT(GetSquadAtMessage(at, fixture.away, at.instant).plan(connection))
  plans <- EitherT(validateSelections(connection, at, fixture, home, away, homeSquad, awaySquad))
  ids = plans.flatMap(p => LineupRules.players(p.lineup)).toSet
  players <- EitherT(GetAthletesMessage(at, ids).plan(connection))
  registration <- EitherT.fromEither[IO](freezeRegistration(fixture, plans, players))
  _ <- EitherT(MatchRegistrationTable.insert(connection, step, registration))
  _ <- EitherT(MatchTable.start(connection, step, fixture, plans))
yield CareerEvent.MatchStarted(matchId)
```

`loadReadyFixture` 从本域表读赛程并检查开球时刻、比赛状态与冲突。`validateSelections` 通过战术服务的 `GetTacticMessage` 读取选定版本，使用比赛服务自己的阵容规则。`freezeRegistration` 校验双方恰好覆盖报名 ID，不靠数据库返回顺序分配人员。先按首发槽位，再按替补顺序映射 `(side, squadIndex)`。赛前纠正首发保留原报名能力，并更新排列。首次推进后锁定顺序。GRF 续跑只读冻结资料和原生快照。

### 3.3 球员行动与更衣室反应

[现有反应规则](../../backend/src/main/scala/services/dressingroom/utils/RelationshipRules.scala) 把连续未上场、批评教练和关系变化放在一起。先保留触发阈值，分开处理三件事。

1. `matches.GetRecentAppearances` 返回相关场次和已有 `Player` 记录。没有详细名单的简略比赛不能当作坐满替补席，实际已出场但显示为零秒也不能当作未出场。
2. `athlete` 根据这些记录决定是否提出会面、发布声明或申请转会。内部 `SpeakPubliclyMessage(step, athleteId, teamId, statement)` 校验身份、原文、相关人物及比赛引用，写入一次 `AthleteAction`，返回行动引用。教练端无权任意代球员发言。
3. 发起流程拿到行动引用，调用 `dressingroom.ReactToStatement` 更新关系。谈话、公开发言和关系变化可以同版本发生，各有原始记录。避免让球员服务和更衣室服务递归调用彼此的写命令。

修复 [TrainingRules](../../backend/src/main/scala/services/training/utils/TrainingRules.scala) 中把第一个 `AthleteActed` 当作早退的做法。训练反应返回明确的早退人员集合和行动引用，只接受本次训练的 `LeaveTrainingEarly(trainingId)`，且必须属于实际参加者。公开发言不会让训练效果减半。

## 4. Table 与存储

每张表放在所属服务的 `tables/XXTable/{XXTable.scala,XXTableInitializer.scala}`。表对象使用 `private[服务名]`，SQL 私有，参数绑定和行映射留在表内。表函数返回 `IO[T]`。每个服务提供一个内部初始化消息，`system.Main` 只装配初始化消息与路由。命令行导入、测试夹具遵循同一边界，移除 [WorldFrameTableInitializer](https://github.com/mengguangxuan/Football_club/blob/958debb5e3c5ca7d2181d8ff853ce4941a1df784/backend/src/main/scala/services/career/tables/WorldFrameTable/WorldFrameTableInitializer.scala) 初始化比赛表的职责。

### 4.1 通用约定

- 下表列出逻辑表名，Scala 中按名称加 `Table`。除账号、招聘目录和导入模板外，业务表主键、唯一约束和查询都包含 `world_id`，表中简写为 `W`。`R` 为生涯提交版本，区别于战术自身的 `version`。沿用 SQLite 的秒、纳秒两列表示 `Instant`，比较时按二元组排序。
- 每个可变对象按 ID 追加版本，只写实际变化的对象。查版本 `r` 时先取该对象满足 `R <= r` 的最新行，再判断状态、有效期和过滤条件。删除写明确的终止行或结束时间，不能因早过滤而重新读到旧值。保留原 ID 的移动、重命名和任职变更均可追溯。
- 排序、外键、本域查询和约束用列。复杂的不可分值，如 22 项能力、战术内容、声明，使用现有 Circe 编解码并记录格式版本。禁止往一列放完整生涯或跨域可写对象。跨域 ID 在业务 API 中核实，本服务内用外键、唯一键和 `CHECK` 兜底。每个 SQLite 连接启用外键检查。
- 赛季、战术等不可变版本一次插入。多人训练批量查、批量写。每个球员同一版本只落一条最终状态。业务来源另设唯一约束，防止不同操作 ID 重复结算同一场比赛或训练。

### 4.2 表目录及主要方法

| 归属 | 逻辑表及主键 | 主要数据、方法和约束 |
|---|---|---|
| accounts | 沿用 `Account、Session、ClubCatalog` | 认证和俱乐部目录。不可从目录直接推断当前执教权限 |
| career | `Career(W)`、沿用 `Opening(id)` | `owner_id、seed、opening_id、format_version`。`create、get、findByOwner`。首版沿用一个账号一个生涯及现有 `worldId` 规则。模板只读，按版本选择 |
| athlete | `AthleteVersion(W, athlete_id, R)` | 资料、能力、体能、伤停。`getManyAt、insertBatch、appendChanged`。体能限制 0–100，22 项值按现有范围校验。批量查询先按人取最新版本 |
| athlete | `AthleteEffect(W, source_kind, source_id, athlete_id)` | 记录来源和落账版本，`claimOnce` 作为去重依据。实际体能见球员版本，训练前后值由 `TrainingEffect` 保存 |
| athlete | `AthleteAction(W, R, action_no)` | 球员、球队、发生时刻、类别、对象和原文。`insert、byAthlete、byTeam、getMany`。索引 `(W, team_id, kind, R, action_no)` 及 `(W, athlete_id, R, action_no)` |
| squad | `TeamVersion(W, team_id, R)`、`CoachVersion(W, coach_id, R)` | 含管理层及教练资料。`getAt、getManyAt、appendChanged`。保留 `RecruitmentClub、RecruitmentRoster` 作为外部目录 |
| squad | `SquadMembership(W, membership_id, R)`、`CoachAppointment(W, appointment_id, R)` | 参与双方、开始、结束、控制方式。`activeAt、close、start`。内部行号只用于串联同一段任期。区间左闭右开，按版本还原后检查球员归属、主教练任期不得重叠 |
| competition | `Season(W, season_id)`、`SeasonTeam(W, season_id, team_id)` | 创建版本、赛程范围、积分规则和开局积分。`insert、getAt、members`。不另存可独立修改的赛果和实时积分 |
| tactics | `Tactic(W, tactic_id, version)` | 按球队保存不可变版本和创建时的生涯版本。`append、read、latest` |
| matches | `Match(W, match_id)` | 记录创建版本。赛程保存赛季、双方、开球时间，索引 `(W, kickoff, match_id)`。`schedule、listThrough` |
| matches | `MatchVersion(W, match_id, R)` | 状态、比分、阶段、原生毫秒与物理步、窗口、草稿及用额。`getAt、advance、finishOnce`。从最后一条有效版本读正式比分，`Finished` 禁止再次推进 |
| matches | `MatchRegistration(W, match_id, team_id, athlete_id)`、`MatchPlan(W, match_id, plan_index)` | 报名球员快照一次保存，赛前修正及正式计划带写入版本。首发槽序和替补序从首次推进时有效计划确定。`freeze、listAt、appendApplied`。草稿不进入正式计划 |
| matches | `Appearance(W, match_id, team_id, athlete_id, R)`、`MatchFact(W, match_id, seq)` | 出场状态、原生出入场毫秒、罚下记录及关键事实。事实附写入版本和比赛时钟。`recordConfirmed、recentByAthlete、throughRevision`。使用原生区间，不能按计划或整秒反推 |
| matches | 沿用 `MatchEngineState、MatchReport`，各以 `(W, match_id)` 为键。回放新表 `MatchPlaybackV2(W, match_id, R)` | 续跑只留最新私有快照，终场删除。报告带结算版本、构建、规则版本，插入一次。回放只存坐标、显示身份和时间，按版本分页。旧 `MatchReplayTable` 限于旧路径 |
| training | `TrainingSession(W, training_id)`、`TrainingParticipant(W, training_id, athlete_id)` | 计划及创建版本、结束时刻、完成版本、实际效果。`schedule、listDue、completeOnce`。完成版本晚于查询版本时按未完成返回，隐藏效果。索引 `(W, ends_at, training_id)` 与参与者 |
| dressingroom | `Conversation(W, R, seq)`、`RelationshipVersion(W, relation_id, R)` | 谈话原文、双方及当时任职。关系保存球队、起点、终点、带参数的种类和生效或解除标记。`record、between、activeAt、applyChanges`。不同方向及不同偏袒对象可并存 |
| timeline | `TimelineHead、Operation、Revision、TimelineEvent` | 只维护第 5 节定义的版本、时刻、索引和回执 |

同一时刻发生转会和换帅时，按版本区分之前与之后。若任期开始当天同一瞬间即撤销，写撤销标记，避免存入零长度有效期。参赛资格取开赛时所在版本，后来变动不重算历史名单。

### 4.3 一次体能写入的边界

以球员体能为例，建议将文件放在以下位置。

```text
athlete/
  api/GetAthletesMessage.scala
  api/ApplyMatchFatigueMessage.scala
  api/ApplyTrainingEffectsMessage.scala
  objects/athlete/Athlete.scala
  objects/athlete/AthleteCondition.scala
  tables/AthleteVersionTable/AthleteVersionTable.scala
  tables/AthleteVersionTable/AthleteVersionTableInitializer.scala
  tables/AthleteEffectTable/AthleteEffectTable.scala
  tables/AthleteEffectTable/AthleteEffectTableInitializer.scala
  utils/FitnessRules.scala
```

| 层次 | 建议签名 | 约束 |
|---|---|---|
| 跨服务命令 | `ApplyMatchFatigueMessage(step: WriteStep, matchId: MatchId)` | 只接受比赛依据，核实本次终场和出场人员，不允许调用方传入任意目标体能 |
| 服务内读取 | `AthleteVersionTable.getManyAt(c: Connection, at: ReadAt, ids: Set[AthleteId]): IO[Vector[Athlete]]` | 比赛、训练共用本域批量读取。只返回请求范围，调用 API 核对缺失 ID |
| 服务内防重 | `AthleteEffectTable.claimMatch(c: Connection, step: WriteStep, id: MatchId, actor: AthleteId): IO[Boolean]` | 根据唯一键判断是否首次处理。重复来源应使新的结算命令失败，不允许部分人被扣两次 |
| 服务内写入 | `AthleteVersionTable.appendChanged(c: Connection, step: WriteStep, players: Vector[Athlete]): IO[Unit]` | 只接收球员服务已校验的结果，插入该版本的新记录，不覆盖历史 |

训练使用独立的 `claimTraining`，参数为 `TrainingId`。两种来源可以复用同一张表。对外不能提供 `SetFitness(athleteId, value)` 这种可绕过来源校验的写入口。

## 5. 时间轴的实现

**选择按版本保存领域事实，按事件检索历史。** 现有 [CareerEvent](../../backend/src/main/scala/services/career/objects/career/CareerEvent.scala) 中 `MatchFinished(matchId)` 无法还原一场比赛的报名、比分和体能。事件只需定位变化，查询时向事实所属服务读取该版本。日常写入不复制 625 名球员，也不要求从开局重演所有事件。

### 5.1 四张表

以下 DDL 可在空 SQLite 库中执行。实现时拆到四个 Initializer。前提是连接已启用 `PRAGMA foreign_keys = ON`。操作回执最后插入，延迟外键使遗漏回执的事务无法提交。

```sql
CREATE TABLE timeline_head (
  world_id TEXT PRIMARY KEY NOT NULL,
  revision INTEGER NOT NULL CHECK (revision >= -1),
  world_second INTEGER NOT NULL,
  world_nano INTEGER NOT NULL CHECK (world_nano BETWEEN 0 AND 999999999)
);

CREATE TABLE timeline_operations (
  world_id TEXT NOT NULL,
  operation_id TEXT NOT NULL,
  request_key TEXT NOT NULL,
  first_revision INTEGER NOT NULL CHECK (first_revision >= 0),
  last_revision INTEGER NOT NULL CHECK (last_revision >= first_revision),
  receipt TEXT NOT NULL,
  PRIMARY KEY (world_id, operation_id),
  FOREIGN KEY (world_id) REFERENCES timeline_head(world_id)
);

CREATE TABLE timeline_revisions (
  world_id TEXT NOT NULL,
  revision INTEGER NOT NULL CHECK (revision >= 0),
  world_second INTEGER NOT NULL,
  world_nano INTEGER NOT NULL CHECK (world_nano BETWEEN 0 AND 999999999),
  operation_id TEXT NOT NULL,
  PRIMARY KEY (world_id, revision),
  FOREIGN KEY (world_id, operation_id)
    REFERENCES timeline_operations(world_id, operation_id)
    DEFERRABLE INITIALLY DEFERRED
);
CREATE INDEX timeline_by_time ON timeline_revisions
  (world_id, world_second, world_nano, revision);
CREATE INDEX timeline_by_operation ON timeline_revisions
  (world_id, operation_id, revision);

CREATE TABLE timeline_events (
  world_id TEXT NOT NULL,
  revision INTEGER NOT NULL,
  seq INTEGER NOT NULL CHECK (seq >= 0),
  kind TEXT NOT NULL,
  team_id TEXT,
  athlete_id TEXT,
  match_id TEXT,
  payload TEXT NOT NULL,
  PRIMARY KEY (world_id, revision, seq),
  FOREIGN KEY (world_id, revision)
    REFERENCES timeline_revisions(world_id, revision)
);
CREATE INDEX timeline_by_athlete ON timeline_events
  (world_id, athlete_id, revision, seq);
CREATE INDEX timeline_by_team ON timeline_events
  (world_id, team_id, revision, seq);
```

- `TimelineHeadTable.current / advance` 维护最后提交的世界时间和版本。创建时在事务内插入 `-1` 和开局时刻，首个正式版本为 0。任何已提交存档至少有版本 0。
- `OperationTable.find / finish` 记录一次外部操作覆盖的首末版本及其原始回执。整个区间一次提交。身份和操作权限校验先于读取旧回执。
- `RevisionTable.insert / atTime / page` 对每个业务步骤写一行。一个版本可包含比赛结束、谈话或多条关系变化等事实。事件的写入次序由发起 API 明确决定，集合按稳定 ID 排序。
- `TimelineEventTable.appendBatch / list` 只接受封闭的 `CareerEvent`，由表编码 `kind、payload` 和查询列。可选的索引列表示主要对象，完整参与关系由领域 API 查询。公开发言正文只保存在球员行动表。把 `AthleteActed(action)` 的持久化改成 `AthleteActionRecorded(athleteId, teamId, actionNo)`，版本来自事件所在行。需要原文时按 `(W,R,actionNo)` 批量读取。谈话同理。既有依赖内嵌行动的消费者同步修改。
- `MatchFact` 记录比赛时钟、物理步与场内次序。生涯时间轴记录开赛、申请、确认、阶段变化和终场等摘要，引用相应比赛和版本。绝不把每个物理步或回放帧写成生涯版本。

### 5.2 一次提交的协议

外层 API 组织整次业务，时间轴只提供以下固定消息。不得提供 `modifyWorld(f)`、接受任意 SQL 的消息，或能写任意领域字段的通用命令。

1. **鉴权与去重**　保持 [RouteAccess](../../backend/src/main/scala/services/system/RouteAccess.scala) 的可信身份来源。确认存档归属及本次操作权限。进入同一 SQLite 写事务，`BeginOperationMessage(write, requestKey)` 先按 `(W, operationId)` 查回执。同键同请求返回原 `WorldUpdate`，不再调用 GRF。同键异请求返回 409。未命中才检查 `expectedRevision`。请求键包含消息名、操作者和规范化的类型化参数，集合有固定顺序，不保存令牌。
2. **确认读版本**　返回 `Replay(receipt)` 或 `Pending(operation, at)`。新操作用 `at` 读取参与资格、当前阶段等前置条件。权限检查应区分身份与可重复执行条件，重试已完成的比赛不能因当前已终场而先被拒绝。
3. **分配版本**　`ReserveRevisionMessage(operation, instant)` 使用下列条件更新。绑定新秒、新纳秒、W、上一步版本、同一新秒和新纳秒。影响行数必须为 1。向 `timeline_revisions` 插一行，返回 `step`。业务消息不能把任何客户端指定的时刻直接交给此接口。开局和日历推进之外一律沿用当前时刻。
4. **执行本步业务**　各服务使用同一连接写入本版本，只能写自己的表。本步查询默认读上一步完成的版本。需读取刚写入的出场记录等事实时，显式用 `step` 的读版本访问同一事务内的结果。领域消息返回实际产生的事实或引用，发起方调用 `AppendEventsMessage(step, events)` 写有序事件。一步完成后才开始下一步，下一步读取前一步在当前事务内的结果。单步操作不需要循环。
5. **完成**　`FinishOperationMessage(operation)` 从本事务的步骤核对版本连续、每步有事实、末版本与头一致，按序生成 `WorldUpdate(worldId, lastRevision, events)` 并插入回执。返回成功后由 `system` 提交。任何中途错误或提交失败都回滚。

```sql
UPDATE timeline_head
SET revision = revision + 1, world_second = ?, world_nano = ?
WHERE world_id = ? AND revision = ?
  AND (world_second, world_nano) <= (?, ?);
```

`operation` 和 `step` 为仅后端可用的凭据，构造入口限定在 `timeline`，不提供外部解码器。携带存档、操作、版本、时刻并绑定当前事务，不能仅靠外部传来的几个数值授权写入。各写消息核验凭据未结束、未跨生涯或跨连接使用。领域前置校验和来源唯一约束仍由各服务负责。

**先修复回滚语义。** [Database.run](../../backend/src/main/scala/services/system/Database.scala) 现在按 IO 成功与否决定提交，[APIRoute](../../backend/src/main/scala/services/system/api/APIRoute.scala) 会提前将 `Left` 转成正常 HTTP 结果。先引入 `runTransaction`，让业务失败保持 `Either[Failure,A]`，最外层遇到 `Left`、异常、取消或提交错误均回滚，仅成功的 `Right` 提交。提交成功后再发送响应。路由、命令行和测试都使用相同语义。可将失败转为仅供事务层识别的内部异常，在连接释放后恢复原业务错误。不要依赖字符串或 HTTP 状态码猜测是否提交。

首版沿用当前同步 GRF 调用和 SQLite `IMMEDIATE` 事务，记录等待时长。只在一次推进请求内持有连接，暂停等待玩家决定时释放。若实测长时间阻塞，再把模拟移到事务外，读取冻结输入后运行，提交时重新验证操作 ID、版本、快照标识和窗口，冲突时丢弃未提交结果。

### 5.3 按时间、版本和对象读取

`GetWorldAtTimeMessage` 返回解析出的 `ReadAt`。先拒绝晚于当前时刻的查询，开局前返回未找到。相同日历时刻默认取最新版本，要查看同一时刻早先的草稿，直接指定版本。

```sql
SELECT revision, world_second, world_nano
FROM timeline_revisions
WHERE world_id = ? AND (world_second, world_nano) <= (?, ?)
ORDER BY world_second DESC, world_nano DESC, revision DESC
LIMIT 1;
```

`GetWorldHistoryMessage(worldId, after, limit, throughRevision)` 首次读取时固定上界，按 `after < R <= throughRevision` 升序取 1–100 个版本。先分页版本，再批量取对应事件，不能对联接后的事件行直接分页。响应为 `CareerTimeline(worldId, throughRevision, entries, nextAfter)`，每项只有版本、时刻、有序事件。并发新增版本不会改变本轮分页。

按版本恢复球员的查询示例如下。两处 `world_id` 绑定同一生涯。查询报名子集时在内部查询中同时限制相关 ID。

```sql
WITH latest AS (
  SELECT athlete_id, MAX(revision) AS revision
  FROM athlete_versions
  WHERE world_id = ? AND revision <= ?
  GROUP BY athlete_id
)
SELECT a.* FROM athlete_versions a
JOIN latest v ON a.athlete_id = v.athlete_id AND a.revision = v.revision
WHERE a.world_id = ?;
```

查询历史工作台只组合需要的领域结果。所有子查询共用同一 `ReadAt`。历史赛果、报告、谈话等不可变记录须限制其创建版本不晚于读版本。读取一段历史无需接触 GRF 或回放表。浏览历史与从历史版本重新模拟是两项不同能力，首版只支持当前比赛的最新有效快照续跑。

### 5.4 具体例子

| 版本 | 生涯时刻 | 持久化结果 |
|---|---|---|
| 40 | 15:00 | 开赛。冻结 22 项能力和报名名单 |
| 41 | 15:00 | GRF 到达中场，产生窗口 3。A 仍在场 |
| 42 | 15:00 | 提交 B 换 A 的草稿。球员状态和已用名额不变 |
| 43 | 15:00 | 确认窗口 3 并推进。A 的退出和 B 的进入均以 GRF 回执中的 45:00 为准，扣一个名额 |
| 44 | 15:00 | 终场。赛果、报告、实际出场和体能一次提交，删除续跑快照 |
| 45 | 17:00 | 同一次日历推进中第一场到期训练完成 |
| 46 | 17:00 | 第二场到期训练完成。结束时刻相同，按训练 ID 决定顺序 |
| 47 | 18:00 | 日历到达目标。该操作的回执覆盖 45–47 |

按 15:00 查询得到 44，按 42 查询仍可看到草稿。45–47 对外一次提交，重试不会重复训练。如果目标时刻恰是最后一场训练结束时刻，复用最后一个版本，不再写空版本。

## 6. 四条端到端流程

### 6.1 开局与转会

- 开局复用 [StartImportedCareerMessage](../../backend/src/main/scala/services/career/api/StartImportedCareerMessage.scala) 的账号和球队校验。先确认开局支持 22 项能力，再调用第 3 节的批量初始化消息。一个事务写入版本 0 和 `Created`。已有存档通过归属和开局来源识别，不能重复初始化。
- 转会由 `squad.TransferAthleteMessage` 发起。调用球员 API 检查身份，调用比赛 API 排除进行中的比赛，校验目标球队、已有归属和未来任期。结束旧归属、创建新归属、记录 `AthleteTransferred`。不复制球员，不改历史比赛。已经安排的训练在实际执行时再按原规则检查资格。

### 6.2 比赛、统计与 GRF

1. `ScheduleMatch` 调用赛事 API 查日期和参赛资格，再由比赛服务检查双方同期开球冲突。按第 3.2 节开赛。只有 `matches` 调用 GRF。
2. `ChangeMatchPlan` 区分赛前修正和比赛中的草稿。草稿写 `MatchVersion` 并保留之前的续跑快照。窗口确认由 `AdvanceMatch` 同时提交双方方案，校验比赛、构建、冻结名单、原生阶段、窗口和事件顺序。换人、罚下、调位分别处理。用原生确认的时间和区间写出场记录。
3. `FullTime` 时先校验正式比分、个人进球、对手乌龙送分、未归属进球和射门合计，再写正式结果、报告及出场。通过 `ApplyMatchFatigueMessage(step, matchId)` 调取同一事务内已确认的出场，按现行规则首发扣 12、替补登场扣 7、未登场不扣，最低 0。只在 `athlete` 中应用一次。随后依据出场调用球员反应和关系 API，删除快照并完成时间轴提交。任何一步失败，仍能从原窗口或快照重试。
4. 简略赛果保留 `Finished(result, None)`，不伪造个人出场和详细报告。积分榜取 `initialStandings` 加同版本可见的正式赛果。报告始终读 [MatchReportTable](../../backend/src/main/scala/services/matches/tables/MatchReportTable/MatchReportTable.scala)，详细比赛缺报告应报错。禁用回放不影响任何业务事实。
5. 继续沿用 [GRF 分阶段计划](../grf/grf-refactor-implementation-plan.md) 的 P7/P8。把原生回执的 `entered、left、dismissed、playedMs` 存在比赛域，避免 [Scala 适配器](../../backend/src/main/scala/services/matches/utils/grf/ManagerMatchEngine.scala) 只保留展示秒数。P7 的回放按 `afterRevision / throughRevision` 加载，别再依赖全量世界存档重组画面。P8 新指标要有原生证据。

### 6.3 日历与训练

保留 [AdvanceWorldMessage](https://github.com/mengguangxuan/Football_club/blob/958debb5e3c5ca7d2181d8ff853ce4941a1df784/backend/src/main/scala/services/career/api/AdvanceWorldMessage.scala) 的业务语义，迁入 `timeline`。日历是有明确职责的业务操作。它只决定何时暂停和哪些到期任务要执行，不计算训练效果或赛果。

1. 目标必须晚于当前时刻。比赛进行中拒绝推进。通过 `matches.GetNextKickoff` 查最早未结算比赛，允许到达开球时刻，禁止越过。有多场同期开球时，未全部处理完不能继续前进。
2. 通过 `training.ListDueTraining` 取结束时刻不晚于目标且未完成的训练，按 `(endsAt, trainingId)` 固定顺序。逐次申请版本，调用 `CompleteTraining`。训练服务复核开训时可用、结束时仍在队的人员，再取明确的早退事实。
3. `ApplyTrainingEffectsMessage(step, trainingId, ...)` 接收校验过的训练内容、参加者与早退者。球员服务根据当前状态计算并限制体能范围，返回实际 `Vector[TrainingEffect]`，训练服务保存完成结果。复用原规则，恢复 +14、体能训练 −12、技术训练 −5、战术训练 −7，早退按原整数减半。训练服务不能写世界时钟。
4. [前端日历](https://github.com/mengguangxuan/Football_club/blob/7e55bd79295d09c634b97c3ca1b700c4d9cbf249/frontend/src/pages/coachDesk/functions/calendar.ts) 当前先取所有赛程再循环推进。迁移时改为请求“下一个需处理的开球”。非本队比赛调用现有简略结算命令，本队比赛停在比赛中心。每次外部命令用独立操作 ID 和上一步返回版本。跨请求失败时从最后成功版本续办。

### 6.4 工作台与历史

替换 [useDesk](https://github.com/mengguangxuan/Football_club/blob/7e55bd79295d09c634b97c3ca1b700c4d9cbf249/frontend/src/pages/coachDesk/hooks/useDesk.ts) 对 `snapshot.state` 的依赖。登录后先取存档摘要与当前版本。工作台并行请求该版本的任职、球队、近期赛程及战术。积分、谈话、统计按页面加载。写入成功后按回执中的事件刷新受影响数据，若切换生涯或版本，丢弃过期响应。

| 原入口 | 目标入口 |
|---|---|
| `GetWorld` | `GetCareer` 返回身份与来源，`GetRevision` 给出当前读版本。各页独立查询，必要时提供只读的工作台摘要 |
| `GetWorldAtTime`、`GetWorldHistory` | 返回读版本或分页时间轴。分离旧版和新版路由或在同一次切换中同步客户端，不能同名静默改响应 |
| `GetMatch` 先获取整个世界 | 在比赛域按比赛 ID 和版本组合本场资料，不读取其他比赛的回放 |
| `GetAthleteActions` 解析世界快照下的 JSON | 球员服务按行动表索引读取，保留球队、`publicOnly`，新增按个人和版本范围筛选 |

即使将来需要综合摘要，也只返回当前页面用到的只读字段。服务端不接受把摘要修改后整份交回。

## 7. 迁移顺序与验收

**建议采用新库、新开局分步开发。** 保留现有库及原 GRF 构建。首版不做历史档转换，不让新旧链路双写同一场比赛。不在生产表原地试验。测试开局使用现有 22 项属性模板。新路径用独立测试环境，达到最后一批验收再切换默认入口。

| 批次 | 改动范围 | 退出条件 |
|---|---|---|
| B0 固定基线 | 固定开局、训练、比赛和谈话样例。列出跨服务 Table 访问与 11 个全量写入口。为 [Database](../../backend/src/main/scala/services/system/Database.scala)、[APIRoute](../../backend/src/main/scala/services/system/api/APIRoute.scala) 补事务失败测试，修改事务边界 | 同一连接上先写后返回 `Left`、抛异常、取消、延迟外键提交失败均不留下数据。账户和旧路由回归通过 |
| B1 时间轴与存档 | 在独立库实现第 5 节、精简的 `career`、初始化消息、存档归属及内部 API。账号不再直接读取存档表 | 同一时刻多版本可查。跨生涯隔离。并发同预期版本只有一个新操作成功。相同请求重试返回同一回执 |
| B2 球员与球队 | 迁移领域类型及编解码，建立球员、球队、任期表。以两支球队和一次转会验证第一条完整写入。新路径先实现报名所需查询 | 转会前后及同一时刻的两个版本能查出不同归属。体能和伤停只能由球员服务更新。没有复制身份 |
| B3 赛事和比赛 | 接入赛季、战术、赛程、简略结算及 GRF。迁移报名、出场、快照、独立报告和体能结算。先关闭回放 | 双方换人、半场恢复、非法窗口、报告插入后失败、重复终场、无回放报告、历史能力和积分全部通过。更衣室副作用在 B4 联验 |
| B4 更衣室、行动与训练 | 接入谈话、个人发言、关系、训练、日历推进和全部开局数据。替换原先返回 `CareerChange` 的内部 API | 早退与发言不混淆。一次推进完成多场训练，中途失败全部回滚。赛后关系及行动只记一次。开局、训练、比赛、下赛季可连续运行 |
| B5 工作台与退役 | 前端改用领域查询和时间轴，完成 P7 的界面及回放联调。移除全量写协议、旧世界查询、跨域 Table 依赖和无用回放拼接。更新类型及运行文档 | 所有新路径只通过 API 跨域，同一生涯只选一种格式。确认旧档明确提示、新开局能运行后才切换。旧库保留，回退时使用原程序和原库 |

### 7.1 防止再出现全局可写状态

- 编译期用 `private[athlete]` 等限制表及内部工具。检查 import 和全限定引用，拒绝跨域 `.tables.` 与 `.utils.`。检查各服务 SQL 引用的表归属，禁止把跨域查询藏进本服务 SQL。路由只注册对外消息，系统初始化通过所属服务的初始化消息完成。
- 迁移期用基线文件清单约束旧代码，新增依赖立即失败，逐批缩减至零。扫描新业务 API 的参数、结果及回调，禁止 `CareerState、CareerChange`。代码评审还需检查换名后的整份状态、通用 JSON 补丁和能代写其他领域的 API。
- 对照测试使用公开 API 和固定输入。单服务表测试只测试本域。跨服务故障注入通过测试夹具进行，不能为测试增加生产环境全局写入口。

### 7.2 从小到大验证

1. 纯类型与规则。沿用 22 项属性、阵容、任职、出场及 GRF 协议测试。新增行动匹配、有效期边界、事件顺序与分页测试。
2. 单表与事务。空 SQLite 库执行 DDL。验证同 ID 不同生涯、历史版本、请求冲突、约束失败、未写回执、业务拒绝及回滚。对比一次仅改战术时的行数，球员版本表应零新增。
3. 模块协作。固定两队测试开赛、转会、谈话、两次同刻训练与联合失败。再接真实 GRF，复用 [ManagerMatchSmoke](../../backend/src/test/scala/services/system/ManagerMatchSmoke.scala) 场景。逐步替换依赖完整世界的断言，保留原先的业务保证。
4. 完整生涯。跑 `sbt compile`、新增的分项入口和 `sbt "Test / runMain services.system.FootballBackendSmoke"`，前端跑 `npm run build`。真实联调账号、选队、首发、草稿、死球和中场确认、终场报告、历史分页及第二赛季。记录 625 人开局下的响应体、写入量和等待时间。

**设计阶段验证范围。** 已用内存 SQLite 验证第 5 节四表 DDL 和三段 SQL。最小球员版本表使用 `(world_id, athlete_id, revision)` 主键及受范围约束的体能列。验证了相同时刻版本排序、两个生涯同名球员隔离、历史值、过期版本与时间倒退、重复操作键、缺失回执及模拟写失败后的回滚。Scala 实现的验证结果单独记在[实施记录](backend-refactor-status.md)。
