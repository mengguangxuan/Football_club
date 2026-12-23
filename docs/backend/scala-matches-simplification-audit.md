# Scala 比赛服务精简审计与实施方案

审计基线为 `3962cf5`。本次逐项审查 `backend/src/main/scala/services/matches/` 的 97 个对象文件、25 个 API 文件、18 个工具文件和 5 组表。对照本地 GRF 源码 `3d9e754720a95621bba6475c4d3b0d56fe919014`、项目的两个 C++ 补丁、`docs/statics.md` 以及 [GRF 重构设计](../grf/grf-refactor-implementation-plan.md)。下文清单描述审计基线及目标。

**2026-12-22 GRF 适配层**　原 ManagerProtocol 已拆分，ManagerMatchEngine 只编排推进。当前目录和职责见[经理模式实施记录](../grf/grf-manager-status.md#scala-适配层)。下文审计表中的旧路径与保留建议对应当时版本。

**2026-12-22 报名与出场**　以 `e785b91` 为起点。开场阵容确定报名和首发，GRF 确认真正的入退场、在场位置、罚下及场内体能和牌数。赛前不生成球员回执。球员持久化字段从 10 个减为 6 个。名单、近期用人、终场体能共用版本表的出场读取逻辑。matches 主代码 77 → 79 个文件，matchplay 仍为 27 个，apiTypes 从 5 个变为 7 个。新增的两个查询结果分别面向名单展示和跨服务时长判断，不写入比赛版本。

**2026-12-21 战术历史**　以 `569c6e5` 为起点。开场方案固定 GRF 名单顺序，后续生效方案直接记录为带时钟的 MatchPlan 事件。删除 PlanApplied、planIndex 和 MatchPlan.effectiveAt。草稿没有生效时钟。更新第 3.1 节和下方类型表。matches 主代码 78 → 77 个文件，objects 38 → 37 个文件。详见[实施记录](backend-refactor-status.md)。

**2026-12-21 比赛事实与报告**　以 `430ad4e` 为起点。删除重复保存的主客队换人次数、犯规坐标、原生报告列、MatchWrite.Change 和延迟写入回调。TimelineFact 的编解码与联合类型放在一起。保留独立的进球、换人、判罚和阶段事实。GRF 事件在协议边界解码为带字段名的私有记录，射门用于核验报告。matches 主代码从 79 个文件降至 78 个，objects 从 39 个降至 38 个，api 仍为 23 个。文件数包含编解码文件，不能直接当作领域类型数。旧库限制见[后端说明](scala-backend.md)。

**2026-12-21 退役旧写入路径**　以 `958debb` 为起点。HTTP 与内部调用共用时间轴。删除 SaveRegisteredTacticMessage、ValidateOpeningTacticsMessage、InstallOpeningFixturesMessage。战术保存统一为 SaveTacticMessage，开局排期由 PrepareFixturesMessage 校验步骤后写入。MatchWrite 只负责单场操作，移除两套上下文和身份分支。matches 主代码从 82 个文件降至 79 个，其中 api 23 个，objects 39 个。详见[实施记录](backend-refactor-status.md)。

**2026-12-21 比赛写消息收敛**　以 `7c1b478` 为起点。删除独立库专用的开赛、改阵、推进和简略结算四条消息。HTTP 与独立库共用四条比赛消息、同一份 GRF 推进及持久化逻辑。matches 主代码从 85 个文件降至 82 个，objects 保持 39 个。两种事务的权限和赛后处理差异见[实施记录](backend-refactor-status.md)。

**2026-12-21 比赛存储收敛**　以 `7ac5eb7` 为起点。移除世界快照中的比赛列表，统一使用 MatchVersionTable。删除 InitializeMatchVersionsMessage、GetRegisteredMatchMessage 和 GetRegisteredMatchReportMessage。补充开局赛程写入与近期出场查询，matches 主代码从 86 个文件降到 85 个，objects 仍为 39 个。剩余写入口见[实施记录](backend-refactor-status.md)。

**2026-12-21 单场状态收敛**　以 `8400fcd` 为起点。ManagerProgress 业务字段并入 DetailedMatch，删除分段恢复、ArchivedFact、ArchivedReplay、ManagerProgress 及按战术推算出场的 MatchParticipation。旧格式停用，原库保留。时钟为毫秒与顺序，出场与罚下从 Player 派生。私有续跑记录保存原生快照和游标。可选坐标采样独立存入 football_match_coordinates，查询按版本区间。matches 主代码从 94 个文件降到 86 个，objects 从 42 个降到 39 个，matchplay 从 31 个降到 29 个。下列记录按时间倒序，先前的旧回放兼容方案已退役。

**2026-12-21 新旧消息共用规则**　以 `0c9c06b` 为起点，matchplay 仍为 31 个文件。移除 MatchFitness，体能计算归 athlete。为拆开旧库跨服务回放存取，新增两个内部 API 和一个 ArchivedReplay 传输类型，matches 主代码从 92 个文件变为 94 个。旧库退役后这两个 API 与旧分段表可一起移除。GRF 经理比赛继续不写回放分段。

**2026-12-21 第三批清理**　以 `80819ad` 为起点，删除 18 个动作、判罚、控球与运动观测类型，增加 ArchivedFact 保留已知旧事件和分段偏移。matchplay 从 48 个文件降至 31 个，objects 从 58 个降至 41 个，matches 从 109 个降至 92 个。新时间线不生成触球或射门对象，保留原生事件序号。正式报告校验每位球员的射门数。重启类型取自 GRF 停窗信息，不能当作已罚出的事件。MatchFrame 按第 3.4 节收窄，经理模式尚未写坐标帧。旧库 HTTP 与新库内部消息仍待合并。

**2026-12-21 第二批清理**　以 `d7ae1f1` 为本批起点，移除 Scala 的 GrfMatchEngine 和 10 个统计工具、10 个统计结果类型、5 个 matchplay 类型，增加 StatCoverage。matches 主代码从 134 个 Scala 文件降至 109 个，objects 从 72 个降至 58 个，其中 matchplay 48 个、战术 5 个、API 结果相关 5 个。下文清单和数量保留审计时的口径。

新详赛只走经理模式。报告读取不再调用 RecordedMatch，旧档、简略比赛或损坏的报告无法提供正式统计时返回不可用。旧事件和坐标类型仍用于读取旧档。TeamPossession 和 Turnover 已无业务调用，待清理。新库内部消息与旧库 HTTP 消息仍并存，后续随存储切换整理。

**2026-12-21 第一批清理**　已删除第 6 节的九个旧统计消息和 MatchQuery，统一读取 GetMatchReport。已移除 5 个 legacy 事件、RefereeDecision、PlayerDistribution、PlayerTracking、ScoringRelations、ScoringShot、KeyPass 和 Assist，共 12 个对象文件。旧详细比赛仍在内部汇总统计，经理比赛仅认正式报告。尚未完成 S1–S4 的单场模型、原生适配和存储切换。

**决定保留四项职责**。Scala 管理单场比赛与战术的业务生命周期，冻结生涯球员数据并映射身份，保存 GRF 的正式结果和统计，提供坐标回放与查询。比赛实际规则、动作判定、换人执行、统计采集和统计关联均由 C++ 完成。

本次以足球经理的业务需求和原生引擎证据决定保留范围。前端长期未更新，其旧字段及接口调用只作为切换时的依赖清单。历史存档兼容不要求维持旧引擎及旧统计。计划在独立新库中完成切换，保留原库文件。

## 1. 现状与根因

| 现有组成 | 数量 | 主要问题 |
| --- | ---: | --- |
| `objects/matchplay` | 63 | 经理运行状态、物理动作事实、旧版回放及统计计算的中间结构混在一起 |
| `objects/tactics` | 19 | 绝大部分教练指令尚无实际 GRF 映射 |
| `objects/apiTypes` | 15 | 统计结果、从回放推导的中间量、专项查询包装并存 |
| `api` | 25 | 18 个 HTTP 路由，另外 7 个内部文件或查询基类。旧报告查询与原生报告并行 |
| `utils` | 18 | 旧模拟适配器和回放统计工具占大量代码。经理适配器又依赖旧类的 role 和 invoke |
| `tables` | 5 组，共 10 文件 | 旧回放块重复保存事件，按分钟存回放。新版 MatchVersionTable 目前只支持是否进行中的查询 |

`MatchQuery.scala`（已删除） 是典型冲突。先查询已保存的报告，缺报告时读取比赛回放并构造 `RecordedMatch`。后者的 `reliable` 依赖完整帧、比赛阶段和控球观测，而跑动、传球、失权和得分关系继续通过 Scala 工具推导。这继承自旧架构。

[DetailedMatch.scala](../../backend/src/main/scala/services/matches/objects/matchplay/DetailedMatch.scala) 同时放了 `clock`、`score`、`plans`、报名全对象、`appearances`、两队换人次数、事件、帧及可选经理状态。`ManagerProgress` 里又有精确毫秒、人员状态、罚下和草稿。两套时间及出场表示造成重复校验和旧分支回退。

新的 [ManagerMatchEngine.scala](https://github.com/mengguangxuan/Football_club/blob/3962cf52488286df617902dd119ce3b6292a5cb7/backend/src/main/scala/services/matches/utils/ManagerMatchEngine.scala) 已经可以取得原生回执和终场报告。它目前仍将每次 C++ 射门变成带 `TouchKind.Unknown` 的 Scala 动作，还会读取原生出场毫秒再舍入为秒，丢掉进入、退出的具体时刻和体能。回放帧暂不接入。应完成这条链路的精简并退役旧链路，再迁移比赛存储。

## 2. GRF 源码证据与职责边界

GRF 原生对象已经具备清晰的边界。下列文件路径均相对于 `backend/football/third_party/gfootball_engine/src/`，当前源码位于 [GRF Fork](https://github.com/mengguangxuan/football) 子模块。下文保留审计时的能力记录。

| 原生位置 | 已存在的对象与事实 | Scala 处理 |
| --- | --- | --- |
| `utils.hpp:38`、`data/playerdata.hpp` | `PlayerStat` 22 项及 `PlayerData` | 复用 `AthleteAttributes`，按报名身份传入。能力的生涯维护归 athlete |
| `defines.hpp:215`、`gamedefines.hpp:256` | 10 种 `e_PlayerRole`、`FormationEntry`，有 position、start_position、role、lazy、controllable | 将教练的阵型槽、位置映射到原生输入。角色用于引擎，不另建一套球员能力 |
| `data/teamdata.hpp:27`、`onthepitch/teamAIcontroller.cpp:56` 和 UpdateTactics | `TeamTactics.userProperties`，有实际被 AI 消费的宽度与纵深等系数 | 只接受有明确原生消费路径的战术字段 |
| `onthepitch/match.hpp`、`gamedefines.hpp:121` | `Match::GetScore`、`GetMatchTime_ms`、比赛阶段、比赛状态 | 正式比分和阶段直接来自原生回执。经理补丁增设 HalfTime、FullTime |
| `onthepitch/team.hpp`、`onthepitch/player/player.hpp`、`playerbase.hpp` | 球员队伍、位置、速度、牌、疲劳、控球时长、触球信息 | C++ 负责物理和原生统计。Scala 只需要报名、当前上场资格、出场证据和报告 |
| `gamedefines.hpp:113`、`PlayerCommand`、`TouchInfo`；`onthepitch/player/humanoid/humanoid.cpp` | 触球类别、意图、动作实际执行、目标 | 判定传球、接球、射门和失权应在 C++ 动作发生处完成 |
| `onthepitch/referee.hpp:32`、`referee.cpp` | `RefereeBuffer`、`Foul`、重启位置、越位观察及判罚 | 判罚和重启统计由 C++ 处理。Scala 仅保存可以展示的确认事实和合法操作窗口 |
| `defines.hpp:253,292` | `PlayerInfo`、`SharedInfo` 中球与球员坐标、速度、阶段、控球观测 | 前端回放只取时间、坐标及身份。SharedInfo 是快照，不能代替完整动作记录 |

### 2.1 当前经理补丁已经提供什么

实际导出见 [manager_bindings.hpp](https://github.com/mengguangxuan/football/blob/bbf98e7fcc0ce0bde9646f75f53dc67f3989aa11/third_party/gfootball_engine/src/manager_bindings.hpp)、[manager_rules.hpp](https://github.com/mengguangxuan/football/blob/bbf98e7fcc0ce0bde9646f75f53dc67f3989aa11/third_party/gfootball_engine/src/manager_rules.hpp)、[manager.cpp](https://github.com/mengguangxuan/football/blob/bbf98e7fcc0ce0bde9646f75f53dc67f3989aa11/third_party/gfootball_engine/src/manager.cpp) 和 [grf_manager.py](../../backend/tools/grf_manager.py)。

- `set_squads` 对每队 11–23 人、22 项能力、一个首发门将做校验。原生 `Player` 按 squadIndex 在整个比赛中稳定。冻结报名身份、阵型及输入指纹后启动，Scala 不需要同步 C++ 的全部 Player 对象。
- `advance_manager` 与 `resume_manager` 负责推进、自然死球、中场、终场和换人确认。原生负责活动槽位、红牌锁槽、不得重新上场及最多五次换人。队内序号不是生涯 ID。
- `manager_status` 返回阶段、停止原因、窗口 ID、比赛毫秒、实际毫秒、物理步、比分、半场比分、重启种类、名单槽、已使用换人名额和球员 `entered/left/dismissed/playedMs/cards/fitness` 等。现有 Scala 解码忽略其中的体能、牌和重启种类，出场区间压成秒。需保留经理所需的原始精度。
- `take_manager_events` 的七元组为 kind、side、actor、other、ms、tick、sequence。补丁实际写入 Goal、OwnGoal、Shot、Foul、Yellow、Red、In、Out、HalfTime、FullTime。没有完整传球、扑救、越位、受伤等事件流。阶段由 C++ 确认。射门意图通过原生动作执行接入，乌龙及无法归属得分有单独计数。
- `manager_report` 当前版本 1，含正式比分、半场比分、队级射门和进球归属情况、已上场球员的进球、射门、精确毫秒、原生事件以及指标 coverage。覆盖明确为 goals、shots complete，shotsOnTarget notCollected。犯规和牌已有事件，团队及个人完整统计、覆盖验证仍需扩展。
- Python worker 已能按 `sampleMs` 返回坐标帧。它把时间、物理步、三维球位置和双方可见球员的队内序号与二维位置发给 Scala。现有经理适配器没有发送 sampleMs，也没有解码 frames。补齐读取与存储即可，无需引入控球或动作解释。
- 临场原生 `Resume` 支持阵型、角色和两个战术参数 `defenseWidth/offenseDepth`（0–1）。当前 Scala 只发送原生阵型，并拒绝改队级指令等字段。Python 首次构建也没有传入这两个系数。要支持它们，需要开场配置和临场映射都接上，并验证快照恢复和实际 AI 行为。

### 2.2 统计原生实现尚未具备的证据

`SharedInfo.ball_owned_team/player`、Player 的控球及运动信息、裁判和球的预测接口可以作为 C++ 统计模块输入。它们各自有局限。球被碰撞与有意抢断不同，目标预测会被下一次触球改写，攻守位置会随比分和阶段改变。原生 `AddPossessionTime` 的差值累计也不能给双方独立控球时长。

因此不得用从 Scala 回放抽样到的轨迹补齐统计。未来 C++ 按真实物理步、动作/动作关联、官方判罚和有效比赛区间产生累计指标，或输出必要的事件证据。相关实现见 [C++ 统计设计](../statistics/grf-cpp-statistics.md)。所有高级指标按统计需求逐批增加，不要求本次服务迁移同时创造全部指标。

## 3. 目标 Scala 模型与存储

### 3.1 单场业务状态

复用现有类型，集中必要的变化。

- `Match` 继续保存比赛 ID、赛季 ID、双方、开球日历时间和 `MatchState`。保留 Scheduled、Playing、Finished；简略赛果无详细报告。正式开赛及结算权限由比赛 API 验证。
- `DetailedMatch` 成为实际单场状态，保留正式比分、已生效计划、冻结报名、双方实际出场、阶段、操作窗口、换人名额、待确认计划与关键事件。取消 `manager: Option[ManagerProgress]`、`simulation`、`shotTrackingComplete`、`contactTrackingComplete` 和 `frames`。进度在唯一一处表达。
- `MatchClock` 以原生比赛毫秒和同一时间内的事件顺序为准；显示分钟和秒由其推导。物理步仅用于回执校验、诊断及必要排序。兼容性不再需要三套时间字段。生涯版本与比赛时钟各有用途。
- `PlayerState` 记录球员 ID、GRF 确认的状态、入退场毫秒、场内体能和牌数。按 ID 关联开场名单。出场时长由退场时间（仍在场时取当前时钟）减入场时间得到，与原生 playedMs 校验。罚下和正常换下分开记。开场报名含未出场替补，草稿不能改变出场记录。
- 复用 `Athlete` 作为开赛时冻结的报名资料，不新增第二套球员能力类。冻结资料只保存于比赛域，后续转会或训练不影响这场比赛。首发和替补顺序固定后才能组成原生输入。2026-12-21 已迁至 `services.athlete.objects`，各服务引用同一个类型。
- 保留 `Timed[A]` 与一套精简的 `TimelineFact`，它只表示经理界面和业务所需的正式事件。比赛阶段与 HalfTime/FullTime 时间线事实用途分别为当前状态与发生时刻，继续共用原生证据。关键事实不能从画面反推。射门等高频统计事件留原生统计报告，只有产品需要单条展示时才投影。
- 原生 build、snapshot version、输入指纹、物理步与事件序号由私有续跑存储或适配器持有。它们与单场业务状态同事务提交，不能向玩家传递快照内容。将 `ManagerProtocol` 的字符串/整数错误提前约束在解码处。用最小私有 DTO 对应原生返回值，避免把七元组暴露到领域 API。

示意形状（复用名称，具体编解码以落地为准）：

```scala
final case class DetailedMatch(
  clock: MatchClock,
  phase: ManagerPhase,
  score: MatchResult,
  openingPlans: Vector[MatchPlan],
  participants: Vector[Athlete],
  playerStates: Vector[PlayerState],
  events: Vector[Timed[TimelineFact]],
  windowId: Option[Int],
  restart: Option[RestartKind],
  pending: Vector[MatchPlan]
)
```

`MatchState.Finished(result, detail)` 的比分与详细比赛的终场比分必须相等。保留暂时停窗和赛前修正的业务区分，禁止用分钟整除判定终场。停止原因确实需要返回时，可在已有 `ManagerPhase` 与窗口上增加封闭的原生停止原因值，不另建一套平行阶段。

### 3.2 战术收敛到原生能力

保留 `Tactic(id, version, formation, instructions)`、`Formation`、`FormationSlot`、`PitchPoint` 和现有 `Position`。GRF 原生 role 有 GK、CB、LB、RB、DM、CM、LM、RM、AM、CF，现有 Position 到这些值的映射在旧适配器 `role` 中，先提取并复用。左右边位当前按槽的 y 决定，保持该约定并测试半场镜像和左右槽位。若将来需要精确区分生涯位置熟练度与 GRF 角色，才加入明确的十种原生角色值。

`FormationSlot` 首版只保存 ID、位置和一套阵型坐标。已有 `inPossession` 可暂时沿用名称并逐步改成中性坐标字段。`outOfPossession` 未被传入引擎，暂时删除。训练战术仍使用 TacticId、版本及槽 ID。战术自身版本不可修改历史，轮换方案只引用已保存版本。

`TeamInstructions` 收敛为可实证的宽度、纵深两个 0–1 系数。默认采用 GRF 默认值。参数若尚未接入开场路径，产品应暂时禁止编辑或标记不可用。将该原生映射实现、初始输入冻结、临场生效、复原快照与前端控制在同一批验收。其余教练指令的产品意图继续在需求文档保存，未来每当明确映射到 TeamTactics/AI 控制并通过对照测试，再添加必要字段。不能只根据类型名称认定 GRF 能执行它。

### 3.3 存储只拆有独立生命周期的数据

此前 [后端重构方案](backend-service-refactor.md) 第 4 节提出 MatchRegistration、MatchPlan、Appearance、MatchFact 等多张表。经过审计应将这些记录先合并到一场比赛的类型化版本数据中。当前没有足够业务或性能依据要求每项再建表。以下方案覆盖 B3，取代原先比赛的细粒度拆表建议。

| 表 | 键与内容 | 用途 |
| --- | --- | --- |
| `MatchVersionTable` | (world_id, match_id, revision)。保存版本化 Match JSON，带 season_id、双方、kickoff、state 等查询列 | 每次有意义的经理提交仅追加这一场比赛的版本；直接按最后可见版本读取整场，批量读取本队赛程及正式结果。状态与索引列同一条记录同步编码 |
| `TacticTable` | (world_id, tactic_id, version)，含创建生涯版本及必要的所有者/权限信息，战术内容用现有类型编解码 | 按教练所需版本读取。训练通过本域 API 访问，不接触表 |
| `MatchEngineStateTable` | (world_id, match_id)。最新原生私有快照，构建、输入指纹、物理步和已确认事件序号 | 续跑专用，终场删除。历史阅读不需要它 |
| `MatchReportTable` | (world_id, match_id)，结算版本、构建、schemaVersion、rulesVersion、coverage 与正式报告 | 插入一次且不可覆盖；复杂报告在一列中保存类型化结构。目前 native_report 和 report 可收敛为一份映射到生涯 ID 的正式报告，原始原生回执如需保留仅作有明确用途的诊断资料 |
| `MatchPlaybackTable` 新格式（使用不同物理表名） | (world_id, match_id, revision)，段内有序坐标帧 | 只新增本次推进的采样数据。按 afterRevision/throughRevision 读取。关闭回放时完全没有该表写入 |

同一事务中提交比赛版本、报告、续跑状态、可选回放、球员体能及关系的 API 副作用和时间轴回执。球员、赛季和更衣室的数据只可通过其 API 获取或更新。新表方法全部使用 `private[matches]`。暂无跨域共享 Table。

`MatchVersionTable` 的当前最小实现只有 state 列和 HasPlaying 查询。扩展前先写独立测试，按最大可见版本筛选后再判断状态，不能先筛 Playing 导致历史进行中记录被误读。积分榜查询只取最新正式结果。近期出场 API 读取真实 Player，不加载回放。只有实测因历史查询、单场版本体积或出场索引出现瓶颈时，才把可独立查询的记录拆出，仍保证唯一事实归属。

### 3.4 坐标回放

复用 `MatchFrame`，精简为：

```scala
final case class MatchFrame(
  clock: MatchClock,
  ball: PitchPoint,
  ballHeight: Option[Double],
  players: Vector[PlayerPosition]
)
```

球高度保留供绘制悬空球。每个 PlayerPosition 含 AthleteId 及二维位置，按已冻结的 (side,squadIndex) 映射。取同一固定展示坐标系。段内位置排序可用原生 tick 和样本序号确定；同毫秒的换人和重启断开插值。球或可见名单突变时可直接切帧，不需要 `PlayPhase` 或 `BallControl` 来解释。比分条和事件跳转用正式时间线按时钟叠加。回放表不记录动作种类、持球状态、速度、运动指标或战术推导信息。
## 4. 97 个类型逐项处置

表中“暂删”表示本次移除旧定义及引用，产品需求继续在第 5 节保留。将来 C++ 提供相应事实后，可恢复合适的精简结构。无需为可能的未来指标维持尚无原生输出的类。所有结论均按所属文件名称列出，包含 96 个领域/响应文件和 1 个编解码器文件。

### 比赛与报名（16）

| 对象文件（省略 .scala） | 决定 | 理由与迁移目标 |
| --- | --- | --- |
| `DetailedMatch` | 精简 | 单场唯一状态，见 3.1。移除帧、旧追踪标志和可选引擎分支。 |
| `ManagerPhase` | 保留 | 原生五阶段。PreMatch、FirstHalf、HalfTime、SecondHalf、FullTime，外部 wire 映射沿用。 |
| `ManagerProgress` | 合并后删除 | 业务字段并入 DetailedMatch；build、physicsTick、nextEvent 转入私有续跑记录。 |
| `Match` | 保留 | 赛程及单场状态。赛季归 competition，比赛归 matches。 |
| `MatchId` | 保留 | 生涯、球员行动、赛季及报告的关联 ID。 |
| `MatchResult` | 保留 | 正式比分。乌龙及归属不明计入受益队，不由个人累计再次算比分。 |
| `MatchSimulation` | 删除 | 只有 Grf 一个枚举成员。详赛统一 GRF，简略赛果由 Finished 的 detail 区分。 |
| `MatchState` | 保留 | Scheduled、Playing、Finished。终场 detailed 分支须有报告。 |
| `Lineup` | 保留 | 首发槽和替补名单，是教练提交的方案。 |
| `LineupAssignment` | 保留 | 槽位与球员 ID 的关联。锁槽时相应位置为空。 |
| `LineupStatus` | 精简修正 | OnField、Substitute、Withdrawn，新增明确的 Dismissed。不得把罚下当普通换下。 |
| `MatchPlan` | 保留 | 队、教练任期、战术版本和阵容。生效时钟由 Timed 记录。 |
| `MatchSelection` | 保留 | 提交的战术 ID、版本及名单。它的输入语义与已生效 MatchPlan 不同。 |
| `PlanApplied` | 已删除 | 确认后直接写入 `Timed[MatchPlan]`，同毫秒用事件序号区分。 |
| `PlayerState` | 存储 | GRF 回执。没有回执时为空列表。 |
| `Player` | 名单查询 | 保留原单场球队名单接口的字段，按查询版本计算首发和时长。 |
| `PlayingTime` | 跨服务查询 | 球员 ID、首发标记和可选的出场毫秒。未出场与零毫秒出场分开表达。 |
| `Substitution` | 保留 | 同一次确认的出场及退场集合，不随草稿扣名额，也不凭换位猜换人。 |

### 动作与裁判（18）

| 对象文件（省略 .scala） | 决定 | 理由与迁移目标 |
| --- | --- | --- |
| `BallContact` | 删除 | Touch、Pass、Shot、Clearance 的联合用于旧 Scala 触球流。原生侧维护接触类型。 |
| `Clearance` | 删除 | 现仅包装 Touch，且当前经理未导出解围事实。未来解围次数在原生报告中提供。 |
| `LocatedReception` | 删除 | 从回放定位接球的中间结构，原生持有接球位置。 |
| `Pass` | 暂删 | 传球意图、目标或接球的统计关系在 C++ 建立；有明确报告导出需求时可复用其领域语义。 |
| `PassEnd` | 暂删 | 传球结局在 C++ 处理，旧推导枚举不直接等于原生结果。根据报告中确切原因再建窄类型。 |
| `PassOutcome` | 暂删 | 当前专项查询以回放推导传球过程。常用传球成功率与网络通过汇总报告提供；逐传球导出待原生支持。 |
| `Recovery` | 暂删 | 当前经理事件没有 Recovery。夺回位置和次数由 C++ 直接报告，需关键事件时按确认的数据结构加入。 |
| `Shot` | 暂删 | 当前适配器用 Unknown Touch 伪装射门对象。报告直接使用原生射门数，逐射门事件待射门质量等需要时再输出。 |
| `ShotTarget` | 暂删 | 当前 C++ 报告没有目标与射门轨迹字段。未来原生射正/xG 能提供确切证据后重用三维点。 |
| `Touch` | 删除 | Scala 已无物理接触处理责任，C++ 记录真实动作。 |
| `TouchKind` | 删除 | 原生 e_TouchType 留在 C++，Unknown/Unverified 是旧推导补偿。报告若需分类，以原生输出为准。 |
| `AdvantagePlayed` | 暂删 | 经理过滤掉 AdvantagePlayed；裁判延迟决定由 C++ 处理。未来有展示需求且原生确认后再提供。 |
| `CardColor` | 保留 | Yellow、Red，为经理时间线及球员状态提供明确类型。 |
| `CardShown` | 保留 | 原生出牌后展示。注意卡牌与实际退场生效时间可不同。 |
| `Foul` | 保留并收窄 | 原生已有犯规方与球员引用；坐标在新协议尚未返回。可选位置只有原生提供时填入。 |
| `RefereeDecision` | 删除 | 旧联合中混有尚未返回的 AdvantagePlayed。直接在精简 TimelineFact 列确认的犯规及牌。 |
| `RestartKind` | 保留 | 原生 e_GameMode 的六类重启与界面停窗提示；作为 status 中的封闭值解码。Normal 代表运动战，不是重启。 |
| `RestartTaken` | 暂删 | 当前 manager_status 的 restart 代表准备重启，非实际已罚出。以后原生确认重启统计时按需输出。 |

### 坐标与旧版（14）

| 对象文件（省略 .scala） | 决定 | 理由与迁移目标 |
| --- | --- | --- |
| `BallControl` | 删除 | 完全移出坐标回放。控球的语义归 C++ 统计。 |
| `BallMotion` | 合并后删除 | 仅坐标与高度并入 MatchFrame。位移和速度当前无独立业务价值。 |
| `ControlReading` | 删除 | 采样间控球和阶段补记为旧控球统计服务。 |
| `MatchFrame` | 精简 | 时钟、球二维坐标及可选高度、可见球员坐标。 |
| `PitchDirection` | 删除 | 旧位移、带球方向推导类型。C++ 自行使用向量，前端可由相邻样本插值绘制。 |
| `PitchPoint` | 保留 | 二维坐标值，沿用 0–100 展示/阵型坐标转换；报告坐标系需明确。 |
| `PlayerMotion` | 删除 | 用于旧跑动统计的位移。原生按物理步统计跑动。 |
| `PlayerPosition` | 保留 | 回放最小可见身份及位置。 |
| `PlayPhase` | 删除 | 旧控球/阶段观测，原生生命周期状态与当前重启提示已满足经理需求。 |
| `Carry` | 删除 | legacy 目录。渐进式带球交给 C++ 汇总。 |
| `Kickoff` | 删除 | legacy 目录；开赛和当前阶段有正式回执，重启由 RestartKind 表示。 |
| `Pressure` | 删除 | legacy 目录。压迫指标从 C++ 证据得到。 |
| `Progression` | 删除 | legacy 目录，渐进式传球和带球由 C++ 计算。 |
| `Stop` | 删除 | legacy 目录，原生停窗与比赛阶段已足够。 |

### 控球、进球与时间线（15）

| 对象文件（省略 .scala） | 决定 | 理由与迁移目标 |
| --- | --- | --- |
| `TeamPossession` | 暂删 | 旧回放逐步划分控球期。报告保留原生双方控球时间和需要的样本量；需要逐控球回合导出时再定义。 |
| `Turnover` | 暂删 | 丢球是必须的需求，但当前依赖 TeamPossession、Timed[Pass]、Timed[Touch]。新版优先原生原因、责任人、区域及后果，不迁旧结构。 |
| `TurnoverImpact` | 暂删 | 原生失权与后果关联待实现。届时按 statics.md 给明确的类型与证据，不能用回放生成 shots/goal/afterCarry。 |
| `Assist` | 暂删 | 原生 C++ 负责助攻关系。报告首版加入助攻计数及必需证据时按已确认原生输出建模。 |
| `Goal` | 保留 | 经理必须知道进球归属队和归属人，时间线由原生记录。 |
| `GoalCredit` | 保留 | ScoredBy / OwnGoalBy；没有可信归属保留 None。 |
| `KeyPass` | 暂删 | 关键传球与射门关系由原生逻辑判断，当前 Scala 关联类型无新报告。 |
| `ScoringRelations` | 删除 | 旧专项查询的总包装，统一进入报告或原生证据导出。 |
| `ScoringShot` | 暂删 | 射门与进球的关联在 C++ 保存，输出后按需要表达引用。 |
| `FullTime` | 保留 | 时间线正式终场边界，结算仅发生一次。 |
| `HalfTime` | 保留 | 时间线正式中场边界。与阶段状态共用一个原生来源。 |
| `MatchClock` | 精简 | 用原生比赛毫秒及顺序；分钟、秒派生。球员行动仍可引用。 |
| `Timed` | 保留 | 时间线事实与时刻的类型组合，物理步仅按诊断和必要关联保留。 |
| `TimelineFact` | 精简 | 列 Goal、CardShown、Foul、MatchPlan、Substitution、HalfTime、FullTime 等正式经理事件；按原生新增事件逐步扩充。 |
| `TimelineFactCodec` | 精简 | 同步联合类型编解码，删除 legacy、球接触与旧判罚分支。未知协议事件按明确错误处理。 |

### 教练战术（19）

| 对象文件（省略 .scala） | 决定 | 理由与迁移目标 |
| --- | --- | --- |
| `Tactic` | 精简 | 删除 positions 字段；版本、阵型、已接入原生 instructions 保留。 |
| `TacticId` | 保留 | 比赛、训练动作及时间轴的稳定引用。 |
| `Formation` | 保留 | 明确 11 个稳定槽位，场上有效人员可因罚下少于 11。 |
| `FormationSlot` | 精简 | 保留 slot ID、Position 和一套阵型坐标；删当前未被 GRF 使用的 outOfPossession。 |
| `TeamInstructions` | 替换内容 | 由有球、无球、转换等抽象枚举收敛到两项原生可验证的宽度和纵深参数，初始化映射完成后启用。 |
| `DefensiveBlock` | 暂删 | 目前 High/Mid/Low 没有防线调整的原生映射；未来在实测功能接入时恢复。 |
| `DefensiveInstructions` | 暂删 | 组合了未接入的防线和逼抢触发，不随现阶段战术持久化。 |
| `InPossessionRole` | 暂删 | HoldPosition/Overlap/RunBehind 等没有对应消费路径。原生角色映射独立。 |
| `Mentality` | 暂删 | 没有明确映射到原生 AI 参数。 |
| `OnLoss` | 暂删 | 反抢和回收两种策略尚未接入。 |
| `OnRegain` | 暂删 | 反击与保持球权的指令尚未接入。 |
| `OutOfPossessionRole` | 暂删 | MaintainShape/Press/Cover 没有具体引擎映射。 |
| `PassingStyle` | 暂删 | 短传/长传偏好尚未作为经理参数发送。 |
| `PositionInstruction` | 暂删 | 两个角色指令均无消费路径。其 slotId 已由 FormationSlot 表达。 |
| `PossessionInstructions` | 暂删 | 传球风格和重点区域的组合尚未产生原生效果。 |
| `PressingTrigger` | 暂删 | 逼抢触发条件未接入原生 AI。 |
| `ProgressionFocus` | 暂删 | 进攻侧重未接入原生 AI。 |
| `TeamWidth` | 合并后删除 | 枚举宽度未发送给 GRF；使用具体已验证的 defenseWidth 系数。不能将该系数误认为全队攻守宽度。 |
| `TransitionInstructions` | 暂删 | 丢球、夺回时策略尚未接入。 |

### 报告响应（15）

| 对象文件（省略 .scala） | 决定 | 理由与迁移目标 |
| --- | --- | --- |
| `MatchReport` | 精简 | 唯一统计结果查询。系统版本、结算版本、比分、半场及覆盖范围、双方原生汇总和球员结果；移除旧 possession 容器的计算职责。 |
| `MatchPlayerAnalysis` | 精简 | 保留身份、精确出场、已采进球、射门等。其它指标按原生协议逐项加入或明确未知，避免当前大量 None 和空热图。 |
| `TeamAnalysis` | 精简 | 保留队 ID、正式/半场进球、射门、乌龙送分、未归属进球和覆盖；后续按原生指标分组扩充。 |
| `FieldStats` | 暂删 | 混合触球、犯规、出牌、射门区域和进攻分布，旧回放推导字段。C++ 具备证据后按需求重组。 |
| `HighPressSamples` | 暂删 | 原有 opponentsPasses/interceptions/fouls 不是充分的 PPDA 定义；未来原生提供限定区域内传球/防守动作计数、覆盖范围。 |
| `KeeperDistribution` | 暂删 | 门将传球策动需要原生动作关联；未来作为原生门将专项结果。 |
| `PassConnection` | 暂删 | 传球网络需要同类 (receiver,count) 数据，待 C++ 采集后可直接恢复，不保存旧结果。 |
| `PassProgress` | 暂删 | 按区域、逼抢和渐进式数据有需求，但现有样本口径来自回放。原生协议具备分子分母后恢复必要字段。 |
| `PlayerDistribution` | 删除 | 单球员传球专项包装，可从报告的球员行读取。 |
| `PlayerMovement` | 暂删 | 平均位置、样本量、渐进带球、跑动都是需求，依 C++ 物理步结果恢复。 |
| `PlayerPassing` | 暂删 | 传球成功率和分类为需求，原生目前未提供。避免继续维护旧统计结果结构，待原生回传再规范化。 |
| `PlayerTracking` | 删除 | 重复包装 movement 和 heatmap 的专项查询。可直接读报告球员数据。 |
| `RunningSamples` | 暂删 | 总距离、冲刺、加减速等需 C++ 按有效运动物理步计算。 |
| `TeamPossessionStats` | 替换，不迁旧字段 | periods、steps、turnovers 是旧控球回合汇总，不等于所需控球率。以后采用 C++ 的双方有效控制时长、可控总时间和明确的分母。 |
| `ZonePassing` | 暂删 | 传球区域比较仍需要；待原生计算 attempts/resolved/completed 后可复用这种统计值。 |

## 5. 对照 statics.md 的完整统计需求

统计需求清单保存在本地 `docs/statics.md`（该文件当前未纳入 Git）。保留清单中的产品能力，按下表区分现有原生证据、将来新增的 C++ 计算和服务归属。不因为某项统计当前缺失而用回放凑出数据。也不因为删除旧 Scala 类型就删除统计需求。

| 需求组 | 当前 GRF 证据与缺口 | 实现与 Scala 输出方式 |
| --- | --- | --- |
| 比分、半场比分、进球、射门、射正、重大机会 | 正式比分、半场、归属、射门已有。射正明确未采集。重大机会无定义、无计数 | 当前报告保留前四项；C++ 按射门轨迹、目标门框和防守干预认定射正，重大机会另定口径 |
| 进球、红黄牌、伤病、换人、危险失误、关键扑救的事件时间线 | 进球、牌、换人和阶段已有原生事件；伤停由生涯模块，失误后果、关键扑救尚未采集 | 比赛关键事实只保存正式事件；C++ 后续给出带时刻和球员归属的危险失误、扑救。医疗事实由 athlete 负责，只有真实发生时才记录 |
| 助攻、关键传球、传球成功率、触球、传中 | `PlayerCommand`、`TouchInfo`、touch type 及实际接触可作证据，目前 manager_report 无这些指标 | C++ 保存一次传球的开始、接收、对方夺回、出界等结果，关联射门和进球；原生报告返回人数、成功分子分母、网络边及分区结果 |
| 抢断、拦截、解围、封堵、被过、对抗及成功率 | 原生存在动作、球体碰撞、控球变化，当前没有确认这些统计的专门计数 | 在 C++ 明确尝试、成功及控制变化。不可把所有碰撞当有效对抗；证据不足保留未知 |
| 犯规、黄红牌、角球、越位 | 已有 Foul、Yellow、Red 事件；RefereeBuffer 与越位检查有原生证据；重启窗口不代表实际执行。当前报告没有完整计数覆盖 | C++ 按最终判罚、实际出牌及重启事实计数，区分犯规候选与确认；不能从暂停次数推角球 |
| 控球率、场势倾斜、进攻三区传球占比 | Player/Team 控球、场上位置及实际游戏时间可作为输入，但现有差值累计和快照不足以给完整分母 | C++ 累计有效控制时长、总有效时长及区域样本，正式报告提供分子分母。场势按明确的进攻三区控制或传球口径；无样本不输出 0% |
| 丢失球权及原因 | 必须区分传球失误、带球被断、对抗失败、停球失误、越位。旧 Turnover 只能按前后控球回合和触球推断 | 用 C++ 的传球、触球、实际控制转换、越位确认等事实分配原因及责任。每次失权只计一次，保留未知原因；按后场、中场、前场分类 |
| 丢球后果（普通、反击、导致射门/进球）、被反击次数 | 当前原生未维护失权后连续攻防关系及判定窗口 | C++ 以控制转移和随后的动作维护路径，按相同证据关联反击、射门和进球，跨推进分段不截断关系。报告给各类次数和需展示的时刻，不能加载回放重算 |
| PPDA、高位夺回次数及位置图、压迫被穿透 | AI 行为、实际触球与犯规、位置可供采集。目前只有待验证定义，HighPressSamples 不足 | C++ 依据规定区域和有效控球期统计对方传球数与防守动作数、夺回区域和后果。比例及样本由报告提供 |
| 渐进式传球/带球、向前传球、进攻左中右、边路传中与中路渗透 | 原生有物理坐标、角色、方向、球动作；缺完整动作结果 | C++ 统一攻击方向与米制坐标，明确进攻三区、向前、渐进、传中口径及区域。报告导出计数和分布样本 |
| 防守禁区内射门占比、防线平均高度、越位陷阱成功/失败 | 原生位置和裁判判断可采集，但仅被判越位无法证明采用越位陷阱 | C++ 按真实射门位置、防守样本及明确战术/候选证据统计。没有陷阱意图或有效反事实时未知 |
| 传球网络、平均站位、热区图 | 需要实际接球和有效物理步位置，原生具备基础数据。当前未实现累计 | C++ 输出队内身份对应的网络边、平均位置与网格；记录坐标系、样本量。Scala 只映射到 AthleteId，前端绘图 |
| 区域/压力下的传球成功率、机会创造、xA | 需要原生传球关联、压力口径和经验证的机会模型 | C++ 先采集位置、压力、结果及射门关联，明确样本；xA 待模型确定，不能用一次助攻直接替代 |
| 跑动总距离、冲刺、高强度跑、加减速、个人基线 | PlayerBase::GetMovement/Position 及疲劳可采；目前报告没有这些指标 | C++ 按有效物理步、真实米制运动累计，排除开球复位位移。单场报告提供上下半场和样本；跨场基线由报告查询汇总 |
| 门将扑救、阻止进球、出击、传球策动、高空球 | 原生门将控制、动作、球路和触球可以记录；扑救、射门质量及出击定义尚待实现 | C++ 将射门及干预关联。阻止进球依赖独立质量模型；非射正进球拦截不能伪造数值。保留具体门将数据分组 |
| 体能剩余、疲劳、伤险、恢复建议、神经肌肉疲劳 | status 已返回 `GetFatigueFactorInv`，当前 Scala 忽略。真实医疗及负荷模型未具备 | C++ 报告返回比赛体能与运动负荷证据。athlete 负责生涯体能、伤停、恢复影响；没有医疗模型时不给精确伤险或 CMJ |
| xG/xGA、定位球 xG、对手射门质量、阻止进球 | GRF 无当前可使用的已验证概率模型。球路和射门上下文只能提供输入 | 单独设计并校准模型，保持版本与样本提示。暂显示未采集，模型确定后由统计侧给结果 |
| 三条洞察、位置定制评分与评分依据、替补前后效果、针对性战术是否奏效、样本警告、训练/轮换/转会建议 | 需要原生各项指标与实际生效的战术时间区间，部分还需跨场样本及位置基线 | 分析展示从正式报告及业务事实组合。允许 Scala 查询与汇总已经确认的统计值；规则应有明确证据及阈值，禁止从帧重建动作。评分、建议在证据具备后提供，可解释且按位置 |
| 士气、更衣室、球迷、媒体评价 | 不属于 GRF 运动物理；部分现有更衣室规则可复用 | athlete 管球员主动行为/状态，dressingroom 管真实关系/谈话，其他业务服务在模型实现时提供反馈。matches 提供当场正式出场与赛果引用 |
| 三屏、核心/进阶/硬核展示、tooltip、下钻和导出 | 面向 UI 的呈现需求，不决定统计应如何采集 | 从同一份类型化报告按用途选取数据。以后若原生提供逐事件导出，单独读取报告证据时才需要相关 API |

### 5.1 报告契约

当前 [MatchReport.scala](../../backend/src/main/scala/services/matches/objects/apiTypes/MatchReport.scala)、MatchPlayerAnalysis、TeamAnalysis 保留名称，先精简为真实可用字段。

- 报告带 `schemaVersion`、`rulesVersion`、结算版本、正式比分、半场比分、球员与球队统计，以及明确的覆盖。原生构建信息与比分身份核对在入库前完成。逐次物理事件仅在用户需要事实证据时才映射。
- 球员进球与计数按实际身份，含替补首次上场及不足一秒的出场。正常进球与乌龙归属、未知归属分开；球队比分必须等于原生正式值。赛事积分不从个人统计累计。
- 已采指标的零值和未采数据有不同语义。现有 `heatmap: Vector[Vector[Int]]`、`possession: Vector[...]` 用空向量表示未知容易误判。报告可用 `Option[A]` 表示未提供，并通过覆盖枚举说明完整、部分或尚未采集。对明确不支持的字段直接从当前响应 schema 移除；前端根据版本和覆盖提示未提供。如果该报告缺失或版本不支持，用明确错误，不能 fallback 到坐标重算。
- 未来增加 PassConnection、ZonePassing 等产品确需的窄类型时，对应原生已产出的结构和指标证据即可。不要为每一个 Dashboard 区块再设计传输对象，更不要默认所有现有 15 个报告类型都要复刻进 C++。
- 单场统计采集与计算在 C++。跨场合计、读取所需人员行、百分比显示、排序、单位转换及基于统计事实的经理业务分析可在 Scala 或前端实现，复用已确认分子分母，不重新分析播放序列。

## 6. 全部 API 的精简与迁移

当前共有 25 个 API 文件（其中 `MatchQuery` 是基类，不是消息）。下表逐项覆盖。对外查询的选择按独立业务含义、权限与数据成本决定，前端有没有现有调用不构成保留或删除的依据。

| 现有 API 文件（省略 .scala） | 决定 | 目标职责或替代方式 |
| --- | --- | --- |
| `SaveTacticMessage` | 保留 | 校验球队执教权限、阵型与支持的原生参数，向本域战术表新增版本，记时间轴 |
| `ScheduleMatchMessage` | 保留 | 用 competition API 校验赛季、参赛双方和日期，本域检查同期开球冲突，写 MatchVersion |
| `StartMatchMessage` | 保留并精简 | 核对比赛待开赛和生涯时间；读阵容、能力及战术，冻结报名，默认唯一经理模式，删除 manager 参数 |
| `ChangeMatchPlanMessage` | 保留 | 赛前修正或保存本队待确认草稿；保持原生确认逻辑。仅本域数据，替换全局状态回调 |
| `AdvanceMatchMessage` | 保留 | 目标比赛时刻、死球停下和窗口确认。向 C++ 请求模拟；按回执更新状态和提交报告。终场调用 athlete、dressingroom API。只在新协议留有实际含义的参数 |
| `ResolveMatchSummaryMessage` | 保留 | 非详细比赛的轻量赛果，只供赛季日历等业务使用。通过公开球员 API 获取所需能力；不伪造人员出场和报告。禁止对正在进行的场次简略结算 |
| `GetMatchMessage` | 保留 | 按本域表和固定 revision 读取指定详赛或简略赛果，操作与界面均可使用 |
| `GetMatchPlaybackMessage` | 保留并改入参 | 按 afterRevision/throughRevision 返回纯坐标段，避免同一分钟多次保存丢数据。独立于 MatchReport |
| `GetMatchReportMessage` | 保留并重写 | 只读取终场正式报告，明确未完赛、简略赛果无报告和详细赛缺失报告。支持固定 revision |
| `GetMatchPlayersMessage` | 保留并改输入 | 内部 `(at: ReadAt, matchId, teamId)` 查询真实出场，另提供近期出场批量查询供球员/更衣室使用，取消从调用者传入 DetailedMatch |
| `HasPlayingMatchMessage` | 保留 | 现有 B2 的状态检查，使用新版 MatchVersionTable。供转会、日历等服务调用 |
| `PrepareFixturesMessage` | 保留并迁移 | 开局批量建赛程，接受 WriteStep 与比赛输入，逐项检查所属赛季及冲突，返回本步骤实际结果 |
| `PrepareTacticsMessage` | 保留并迁移 | 开局批量保存战术，接受 WriteStep 与战术值，同一套校验和持久化逻辑 |
| `InitializeMatchesMessage` | 保留 | 唯一的本服务初始化入口，初始化所有新版比赛表 |
| `InitializeMatchVersionsMessage` | 合并后删除 | 与前一入口重复，只是 B2 独立库过渡初始化。将 MatchVersion 初始化并入前者 |
| `GetMatchAnalysisMessage` | 删除 | 只转发 GetPlayerMatchStatsMessage 的重复接口，统一通过 GetMatchReport 查询 |
| `analysis/GetPlayerMatchStatsMessage` | 合并后删除 | 当前按人员过滤整份报告，无独立采集责任。后续若需跨场球员统计，用明确的跨场 API |
| `analysis/GetTeamMatchStatsMessage` | 合并后删除 | 当前单场球队数据是报告的一部分。球队长期统计按赛季聚合需求另建查询 |
| `analysis/GetPassOutcomesMessage` | 删除 | 旧逐传球回放推导。原生 P8 有逐传球证据并需导出时，再设计读取该证据的 API |
| `analysis/GetScoringRelationsMessage` | 删除 | 助攻与关键传球关系由 C++ 报告提供，旧推导查询退役 |
| `analysis/GetPossessionsMessage` | 删除 | 旧控球回合分段推导。单场控球时长由报告提供 |
| `analysis/GetTurnoversMessage` | 删除 | 产品需失权原因、区域、后果，这些放在原生报告而非旧回放查询中 |
| `analysis/GetPlayerMovementMessage` | 删除 | 旧帧运动统计，原生报告提供跑动/平均站位/热区 |
| `analysis/GetPassingNetworkMessage` | 删除 | 旧帧传球网络，原生报告提供确认的关联边 |
| `analysis/MatchQuery` | 删除 | 同时支持新旧统计、缓存 RecordedMatch 的抽象随旧链路整体退出 |

精简后约 14 个原有 API 文件保留（包括初始化入口与内部命令）。增加的查询只服务真实跨域需求，建议先提供以下五个（消息名称可用已有规范统一）。

| 新查询 | 用途 |
| --- | --- |
| `GetTacticMessage(at, tacticId, version)` | 明确获取战术版本，供训练及比赛。可选的战术列表查询按编辑功能实际需要提供 |
| `GetTeamFixturesMessage(at, teamId, range)` | 近期赛程、正式赛果、日期，避免从完整世界读取 |
| `GetNextKickoffMessage(at, through)` | 日历下一次需处理的开球，阻止越过尚未结算的场次 |
| `GetSeasonResultsMessage(at, seasonId)` | competition 计算积分榜所需的正式比赛结果，禁止从报告推算比分 |
| `GetRecentAppearancesMessage(at, teamId, athleteId/limit)` | 球员独立行动与更衣室需要的实际出场。读稳定版本，简略赛果标记无详细事实，未报名、报名未上场与实际出场区分 |

这些内部 API 以 `ReadAt` 查询、`WriteStep` 提交，使用同一 Connection。复用 WorldWrite/WorldUpdate、已有去重与回滚组件。赛程和历史读取结果保持类型安全。开赛、换人、推进使用明确的业务消息，不暴露任意 Match 写入或通用 JSON 更新。进程调用与 C++ 返回解码放私有工具中，跨服务不调用它们。

## 7. 工具、私有协议与表的收尾清单

18 个工具文件逐项审计如下。移除整个旧统计链路，避免为保留其中某个工具继续维持旧的事件联合类型。少量纯计算如果确有跨场报告需求，再以报告为输入实现。

| 工具文件 | 决定 | 原因 |
| --- | --- | --- |
| `BallContacts` | 删除 | 从 Scala 时间线分类触球、传球、射门 |
| `DirectScoring` | 删除 | 从旧触球与回放关联关键传球、射门、进球 |
| `FixtureRules` | 保留并改参数 | 赛程、开赛、状态与冲突规则，传单场和真实必要的查询输入，去掉 CareerState |
| `GrfMatchEngine` | 提取共用代码后删除 | 旧 worker、旧协议和事件转换。现有 role（位置映射）与 invoke（进程执行）转移到唯一的经理适配器或所属协议工具 |
| `LineupRules` | 保留并精简 | 经理输入校验、资格与方案引用。C++ 为实际换人的最终执行者及权威回执来源。删旧模式兼容分支；只传 Tactic、SquadAt、报名及必要当前状态 |
| `ManagerMatchEngine` | 保留，统一命名可为 GrfMatchEngine | 唯一真实 GRF 进程适配，映射身份、校验原生回执和快照、投影已确认信息。删除旧 Report 组装空字段和伪 Shot/Touch |
| `ManagerProtocol` | 保留并精简 | 私有协议和纯转换校验；明确封闭事件类型与精确时间；接入 frames |
| `MatchFitness` | 移入 athlete 后删除本文件 | 生涯体能更新由球员服务负责，GRF 的比赛内体力与生涯体能由各自领域维护 |
| `MatchParticipation` | 删除旧推导，剩余查询简化到表/API | 只使用已确认 Player 区间及状态；首发、实际登场和罚下不按计划时间推算 |
| `MatchSequence` | 删除 | 回放中补齐控球和时间顺序的旧分析序列 |
| `MovementAnalysis` | 删除 | 从采样坐标推导平均站位、跑动 |
| `Passing` | 删除 | 旧传球结果及传球统计推导 |
| `PitchAnalysis` | 删除 | 场地、进攻、压迫、门将等旧空间统计和坐标定位 |
| `PlayerHeatmaps` | 删除 | 从回放推导球员热区 |
| `Possessions` | 删除 | 旧控球回合、失权计算 |
| `RecordedMatch` | 删除 | 旧回放与事件统计计算的共享上下文 |
| `TacticRules` | 保留并改参数 | 非全局状态的阵型、战术版本和原生参数校验 |
| `TurnoverEffects` | 删除 | 旧回放失权后续与丢球责任推导 |

除 97 个对象文件之外，还有私人协议类型。旧 `GrfMatchEngine` 的 EventKind、Slot、Request、Sample、Reading、Observation、Event、Response 随旧 worker 删除。新 `ManagerProtocol` 的 Event、Appearance、Side、Status、Response 保留实际协议所需的信息；七元组的传输形状与正式领域联合类型分离，解析时验证 kind、队内序号、范围与必要字段。补齐原生的精确 `playedMs`、`entered/left`、`dismissed/cards/fitness/restart` 和 `frames`。其中只将经理实际使用的部分投影到 Player、Match/Report；其他诊断数据由续跑协议持有。ManagerMatchEngine.Result 作为一次推进的私有返回值，若需要字段名可换成一个 case class，避免多个解包顺序混淆。

现有 5 组表的两个文件（Table、Initializer）实行相同处置。

| Table | 决定 |
| --- | --- |
| `MatchEngineStateTable` | 复用，快照及其元信息封装成一个私有可验证记录。终场清理 |
| `MatchPlaybackTable` | 用新格式替代，键改为生涯、比赛和 revision。字段只保留坐标回放数据。不能只用 CREATE IF NOT EXISTS 改主键 |
| `MatchReplayTable` | 删除，及 world frame 的 append、restore、withoutReplay 等旧跨域耦合。经理关键事件随 Match 版本保存 |
| `MatchReportTable` | 复用约束并精简为独立正式报告，校验 schema、rules、build、结算版本及覆盖。报告的唯一键阻止重复结算 |
| `MatchVersionTable` | 扩充为版本化单场记录，不再只是状态查询用的占位结构；新增 TacticTable |

旧世界表依然承担其他尚待迁移服务的历史路径。删除 `MatchReplayTable` 前应完成新库比赛、日历及旧路由的整体切换，或者先删旧存档中的回放读写逻辑并使旧世界入口返回明确的停用提示。避免两个比赛入口都允许产生正式生涯赛果。开发时用独立临时库复测，不修改现有数据库。

### 7.1 唯一原生路径

退役 `tools/grf_match.py`、旧事实队列和推断逻辑，保留 `tools/grf_manager.py`。两份 C++ 补丁已经迁入 GRF Fork。退役旧事实队列时要保留经理模式使用的动作发生点、进球归属、正式犯规、出牌和射门意图标记。

如果仅实施 Scala 侧迁移，可先保持对 C++ 构建的依赖关系，切换完成后紧接着清理原生旧桥接。不要在中间阶段把 `manager=true/false` 作为长期对外选择。简略赛果仍为显式产品功能，无需使用旧 GRF worker。

## 8. 实施顺序、验证与删除条件

当前 B0–B2 的新存储已经在临时库跑通开局与转会；球员类型归属迁移及球员主动行动尚待实现。在此状态下直接继续为旧比赛类型设计新表会扩大依赖。建议按可验收的小批次收敛。

| 批次 | 实施范围 | 退出条件 |
| --- | --- | --- |
| S1 球员边界和精简契约 | 迁移 Athlete 及行动类型至 athlete；落实球员读取、体能、公开发言及关系影响的服务边界。建立唯一的 Match/DetailedMatch、Player、报告及回放契约；编解码用固定输入 | 类型所有权与实际业务 API 一致；包含未上场、零秒出场、罚下、未知归属、未采指标、同一时刻多事件、阵型权限 |
| S2 经理适配与旧统计退役 | 只使用 ManagerMatchEngine。提取旧 role/invoke，解码精确身份、时间与原生报告，接通 sampleMs 坐标。整体移除旧 Scala 统计、旧对象及专项查询，更新相关测试和 TS 类型/入口 | 报告能够在零帧情况下读取；仅含坐标的回放能渲染；原生比分、出场、射门计数保持一致。逐项核对上表的删除清单和已移除的 route |
| S3 本域存储与跨服务写入 | 扩充 MatchVersionTable、新建 TacticTable、复用报告及续跑存储、新回放表；用 timeline 固定读版本及提交。competition 提供赛季验证，athlete 接赛后体能、球员反应及 dressingroom 关系 API | 不接收 CareerState/CareerChange、不读其他表；草稿不占用额、确认原生窗口后生效；重复操作只返回原回执、故障全回滚、同一分钟两次推进、历史版本恢复正确 |
| S4 正式入口与余下旧链路 | 新开局、日历、比赛中心、终场分析使用同一套经理路径；战术参数只保留已验证字段。删除旧 worker/原生绑定时整合仍依赖的接入点，更新文档与交接 | 新库从开局到比赛结束、换人、积分及训练日历正常。代码不存在兼容分支、旧统计推导、跨域回放表访问、重复初始化与无用类。旧档给停用提示 |
| S5 原生统计逐批扩展 | P8 按第 5 节先基础、动作与失权，再战术空间、跑动和门将等专项，最后校准模型及建议 | 每个新增报告字段有原生正例/反例、覆盖与断点恢复测试；Scala 只加对应的窄响应类型或展示映射 |

S2 和 S3 需要联合完成一条可运行的比赛路径才能发布，不保留另一个长期过渡实现。已有测试中同时验证过旧引擎的规则，需区分有效行为和过时的实现断言。先在固定输入验证类型和原生回执，保留经理模式的真实 C++ 确认测试，再替换旧生涯比赛测试。前端过时的状态读取、分钟切换及统计结构会在 S4 按新架构调整，不能反过来要求后端保留废弃类型。原生 P8 与 S1–S4 可先后独立验收，不能因为高级统计暂缺而把旧推导重新加入。

### 8.1 从小到大测试

1. **纯类型与规则**。对 22 项能力、原生 10 种角色映射、阵型坐标、两参数范围、五阶段、精确出场、红牌锁槽、事件顺序、统计覆盖、JSON 编解码做小输入测试。拒绝非法身份、负计数、重复事件、旧窗口和错误版本；未知指标与零区别。保留已定义的 [ManagerProtocolTest](../../backend/src/test/scala/services/matches/ManagerProtocolTest.scala)，改为精简契约。
2. **表和协议协作**。独立 SQLite 库验证单场版本、固定读版本、正式比分查询、报告唯一键、回放 revision 范围和团队/球员跨生涯隔离。关闭或删掉回放表后测试报告及比赛历史查询。快照缺失、构建不匹配、终场报告写入失败、重复操作及并发写入均验证回滚。
3. **真实 GRF**。先 C++ 小例和固定 fixture，再跑真实推进。复用 `tools/test_grf_manager.py` 的能力、invalid、interval、restart、restore、switches、full_match 等测试。测试同一开场输入与快照连续推进和跨进程恢复；回放开关与采样频率不能改变比分和报告；原生红牌、换位及连续更换同槽球员用例须保留。
4. **业务联调**。复用 [ManagerMatchSmoke](../../backend/src/test/scala/services/system/ManagerMatchSmoke.scala)，更新为新库及唯一入口。验证双方死球、中场、草稿取消、错误确认、正式终场、重复请求和球员反应。比赛结束后再验证积分和转会许可，球员后续能力改变后历史报名仍一致。
5. **全流程**。按 AGENTS.md 运行 sbt compile、独立单元测试、FootballBackendSmoke 和 npm run build，再实际操作新开局、比赛中心及报告界面。要覆盖已有真实行为，移除仅针对已退役旧算法的测试，而不是用测试数量替代覆盖。检查无 `RecordedMatch`、旧 wrapper、旧 worker 或旧全局读写依赖，统计和回放互相隔离。

### 8.2 规模

97 个对象文件逐项处置以第 4 节为准。初期保留或精简 38 个，其中 1 个为编解码器；其余 59 个包括 20 个直接删除、3 个合并后删除和 36 个暂删。目标规模还包括少量必要的私有原生 DTO。随着 C++ 实际提供统计，报告值类型可逐步增长。删掉 9 个旧统计/重复查询、合并初始化入口并去掉旧基类，仍会补回真实跨服务查询。减少代码的目标是移除双轨模拟、重复状态和错误的统计职责，数量只用于检查是否仍有不必要的旧对象。

Scala 比赛迁移的主要工作为确认数据映射、保存本场状态及调用其他服务，已实现的原生引擎和统计不需要重写。完整 `statics.md` 的指标扩展仍由后续 GRF C++ 工作承担。只有需要产品确实使用的统计字段时，Scala 增加对应的报告值类型即可。

## 9. 与旧文档的关系

- [后端重构方案](backend-service-refactor.md) 的服务边界、事务和时间轴原则仍适用。其比赛部分的独立报名、出场、事件等细表建议以本文第 3.3 节为新方案，按单场版本落盘。
- [GRF 实施记录](../grf/grf-manager-status.md) 说明真实经理链路和当前限制。继续复用 P0–P6 原生工作，P7 坐标回放接入与 S2–S4 一起完成，P8 对照统计需求逐批原生采集。
- [世界类型设计](../overview/football-world-types.md) 中以回放组织动作及全局生涯状态的旧存储路径，在新库完成时同步修改。领域类型的基本身份与有效关系保持连续，不把移除旧回放统计误解为删除足球领域本身。
