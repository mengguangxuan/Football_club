# 战术类型精简与 GRF 经理模式接入方案

> 2026-12-21 更新　后端已切换至单一时间轴。本文保留设计过程，当前入口和旧库处理以[重构记录](../backend/backend-refactor-status.md)为准。

2026-12-21 · 基线 `8dec9ba` · 以下为目标方案，进度见下。依据[原生战术审计](grf-tactics-audit.md)、[比赛服务精简方案](../backend/scala-matches-simplification-audit.md)和[后端实施记录](../backend/backend-refactor-status.md)。

**2026-12-21 T1 至 T3 已在独立库贯通。** 19 个战术类型收敛至 5 个。登记、查询、开赛和调整通过版本化 API 完成。经理模式使用协议 2，旧非经理入口仅接受默认指令。恢复必须匹配构建、原生快照格式与开场指纹。默认 HTTP 仍在旧库。构建与环境变量见[经理模式实施记录](../grf/grf-manager-status.md)。

- [原生测试](../../backend/tools/test_grf_manager.py) 在预备阶段检查两队不同的输入，核对 0 和 1、错误字段、越界、重复提交、恢复、换边与客队中场调整。同一死球快照分别空确认、重发相同槽位、重发原指令，后续 180000 毫秒内的状态、事件和 5000 毫秒采样坐标一致。
- 固定种子 42，在比赛 1800 毫秒、主队控球时读取 C++ 球队 AI 针对十名外场球员的目标坐标。防守宽度从 0 到 1 时，客队目标横向跨度从 26.12 增至 35.41。进攻纵深从 0 到 1 时，主队目标纵向跨度从 11.78 增至 13.65。此对照只说明这组固定输入下的站位响应。诊断字段仅在原生测试请求中读取，不进入正式统计或回放。
- [VersionedTacticsSmoke](../../backend/src/test/scala/services/system/VersionedTacticsSmoke.scala) 开场主队使用 0.62、0.43，客队使用默认值。在 258480 毫秒的死球确认第 2 版，防守宽度改为 0.85。确认后注入失败再重试，只记一次生效，无换人。终场后保存第 3 版，仍能查到本场的第 1、2 版。以下示例时间和参数用于说明设计。

**第一批验收一场能从开球带入战术、在死球调整、读档后继续执行、终场可回查的比赛。** Scala 管理战术版本、执教权限和本场生效记录。GRF 根据阵型、位置角色及球队指令决定球员行为。先接通防守宽度和进攻纵深，保留引擎原有的比分、时间和控球自适应逻辑。本批只改接入所需的协议、初始化和状态读写，不改 AI 决策算法。

以一次调整检验全程。主队以战术第 1 版开球，防守宽度 0.70，进攻纵深 0.34。教练保存第 2 版，把防守宽度调到 0.85。保存后本场仍用第 1 版。教练提交第 2 版作为草稿，在第 63 分 17 秒的死球窗口确认。原生接受后，第 2 版从该窗口起生效，进攻纵深仍为 0.34，换人名额不变。以后保存第 3 版或删除回放，都能查出这场比赛先后用了哪两版。

## 1. 战术目录从 19 个对象收敛到 5 个

沿用 [matches/objects/tactics](../../backend/src/main/scala/services/matches/objects/tactics)。以下为目标结构，每个类型独立成文件，伴生对象负责 Circe 编解码。保留当前 Tactic.version 的整数语义、Formation.slots 的有序性及字符串槽 ID。

```scala
final case class TacticId(value: String)

final case class Tactic(
  id: TacticId,
  version: Int,
  formation: Formation,
  instructions: TeamInstructions
)

final case class Formation(slots: Vector[FormationSlot])

final case class FormationSlot(id: String, position: Position, point: PitchPoint)

final case class TeamInstructions(defenseWidth: Double, offenseDepth: Double)

object TeamInstructions:
  val default: TeamInstructions = TeamInstructions(0.70, 0.34)
  // 同一伴生对象中提供 Encoder、Decoder。
```

- `point` 是球队视角下的基准阵型坐标。沿用 `PitchPoint` 的 0–100 表示。移除 `outOfPossession`，将 `inPossession` 改名为 `point`。GRF 依据局势调整实际站位，坐标回放另存。沿用 `Position`，把 [role](https://github.com/mengguangxuan/Football_club/blob/8dec9ba601409995b51439818ec28bf79d8b6686/backend/src/main/scala/services/matches/utils/GrfMatchEngine.scala#L144) 移至经理协议内部。十种原生角色只在适配处映射，左右边位沿用 y < 50 为左的约定，测试 y = 50、客队和换边。
- `TeamInstructions` 保存教练输入值。两项均为有限数，范围含 0 和 1。0.70、0.34 来自当前构建的用户默认值。0.5 代表修正量为零。Scala 不保存 AI 实时系数，不把输入换算成米、百分比或防线高度。默认值只由后端创建新方案时显式使用。外部提交缺项、未知键、非数字或越界均拒绝，禁止静默夹取或吞掉旧字段。
- 移除 `Tactic.positions`、`TeamInstructions.adaptToScore` 和旧字符串兼容解码。删除 `TeamWidth`、`Mentality`、`DefensiveBlock`、`PressingTrigger`、`PassingStyle`、`ProgressionFocus`、`OnLoss`、`OnRegain`、`InPossessionRole`、`OutOfPossessionRole`、`PositionInstruction`、`PossessionInstructions`、`DefensiveInstructions`、`TransitionInstructions`。保留战术训练项目及其战术版本和槽位引用。旧枚举与原生参数的差异见[逐项审计](grf-tactics-audit.md#三19-个-scala-类型的处置)。
- [TacticRules](../../backend/src/main/scala/services/matches/utils/TacticRules.scala) 改为只校验战术、上版和必要的归属信息。阵型有 11 个非空且唯一的槽 ID，恰好一个门将槽。固定 11 槽与实际在场人数分开。首版建议同一战术 ID 的后续版本保持槽 ID 及顺序稳定，允许修改角色和坐标。换用另一战术时按其槽 ID 提交完整阵容，赛中按原生槽序校验红牌锁槽，不能靠重排绕过罚下。每次确认必须仍有一名在场门将。

**类型职责。** `Tactic` 表达可复用方案，`Lineup` 表达本次人员分配，`MatchSelection` 指定战术 ID、版本和名单，`MatchPlan` 记录球队、教练、本场方案与真实生效时刻。草稿复用选择值并关联球队，不提前填正式生效时间。无需复制球员能力、原生 Player 或另一套阵型类型。

## 2. 保存、开局与跨服务访问

现有 [SaveTacticMessage](../../backend/src/main/scala/services/matches/api/SaveTacticMessage.scala) 使用 WorldFrameTable.write，[PrepareTacticsMessage](../../backend/src/main/scala/services/matches/api/PrepareTacticsMessage.scala) 接收并返回 CareerState。两处都要替换。新路径以 [TransferRegisteredAthleteMessage](https://github.com/mengguangxuan/Football_club/blob/958debb5e3c5ca7d2181d8ff853ce4941a1df784/backend/src/main/scala/services/squad/api/TransferRegisteredAthleteMessage.scala) 已验证的事务和幂等流程为参照。下表为目标输入，新增消息在实施时落地。

| matches 消息 | 输入和作用 |
|---|---|
| SaveTacticMessage | WorldWrite、可信 actor、teamId、完整 Tactic。校验存档归属、执教权限和下一版本，成功返回 WorldUpdate |
| PrepareTacticsMessage | 已分配的 WriteStep、各球队的初始战术。逐项复用本域规则，返回写入的球队及战术引用，由开局发起方统一提交 |
| GetTacticMessage | ReadAt、teamId、tacticId、version。按固定读版本取确切方案，用于报名、调整、训练和历史查询 |
| GetTeamTacticsMessage | 工作台需要列举方案时提供。按 ReadAt 返回本队每套战术最后可见的版本。历史查询禁止用它替换指定版本 |

1. 路由将令牌换成可信身份。保存先调用 GetCareerMessage 校验存档，再调用 BeginOperationMessage。为 [TimelineCommand](../../backend/src/main/scala/services/timeline/objects/TimelineCommand.scala) 加入保存命令，去重内容包含球队、战术 ID、版本和完整方案。相同操作重试返回原回执，不再次校验下一版或调用引擎。相同 ID 携带不同内容须拒绝。
2. 对待执行命令，在 op.base 通过 squad API 核验有效任职和玩家控制权。可复用 [GetRegisteredSquadMessage](../../backend/src/main/scala/services/squad/api/GetRegisteredSquadMessage.scala) 的任职结果。若无法证明操作者与任职的关系，补充所属服务的授权查询。禁止仅凭客户端 teamId 或“球队有教练”授予权限。
3. matches 私有 TacticTable 使用 `(world_id, tactic_id, version)` 唯一键，保存 team_id、创建 revision、创建教练及类型化战术内容。建议战术归队，创建者留作历史，同 ID 不跨队。首版为 1，以后严格加一。检查归属后 ReserveRevision，追加战术、TacticSaved 事件，再 FinishOperation。版本读取限制创建 revision 不晚于 ReadAt。查询列表先筛可见记录再取最大版本。重复和并发写由版本检查、事务及唯一约束共同防护。
4. 开局由 [CreateVersionedCareerMessage](../../backend/src/main/scala/services/career/api/CreateVersionedCareerMessage.scala) 在球队建立后调用 PrepareTacticsMessage。用同一个版本 0 的 WriteStep，内部消息不另开事务、不另发回执。默认阵型与参数由后端给出，每队有稳定且互不冲突的初始 ID。旧 StartImportedCareerMessage 接收的前端战术不能直接作为新库默认配置。
5. 训练按所选版本调用 GetTacticMessage 核对槽 ID，保存训练时的引用。比赛服务保存本场冻结方案和版本。timeline 记录提交顺序，比赛内部用原生毫秒和事件顺序。所有跨服务操作通过公开消息的 plan(connection)，不传 CareerState、CareerChange 或全局补丁，不读其他服务表。

**与 B3 的关系。** 当前版本库已有正式比赛写入路径。端到端接入要与 B3 的赛季、赛程、MatchVersionTable 及比赛 API 一起验收。单场版本、快照、报告和坐标回放沿用[比赛存储方案](../backend/scala-matches-simplification-audit.md#33-存储只拆有独立生命周期的数据)。不为战术另建一条整场写入通道，也不向旧世界快照双写。

## 3. 开球、调整和恢复共用一个协议

### 3.1 开球

在 [GrfRequestBuilder](../../backend/src/main/scala/services/matches/utils/grf/GrfRequestBuilder.scala) 两队各自的 `start.teams[i]` 中新增 `tactics`，与 formation、roster、squad 并列。首发和替补按最终赛前方案绑定。开球前可以在原报名集合内修正，第一次初始化引擎时冻结最终输入，包括双方阵型、角色、两项参数、名单顺序、22 项能力及种子。

```json
{"tactics":{"defenseWidth":0.70,"offenseDepth":0.34}}
```

该片段只展示新增字段。复用 [GrfRequest](../../backend/src/main/scala/services/matches/utils/grf/protocol/GrfRequest.scala) 生成开场与临场的同一格式。坐标换算留在 [grf_manager.py](../../backend/tools/grf_manager.py#L30)。Python 将两队参数传给 [SetSquads](https://github.com/mengguangxuan/football/blob/bbf98e7fcc0ce0bde9646f75f53dc67f3989aa11/third_party/gfootball_engine/src/manager_bindings.hpp#L35) 扩展的配置入口，C++ 一次校验两队后写入 ScenarioConfig。经理模式建队时，在球队 AI 首次读取参数前把两项值写入 TeamData 的 userProperties，并同步初始化快照记录的 managerWidth、managerDepth。不可通过伪造死球窗口或先推进一步来设置开场战术。

保留初始输入指纹。之后重新建环境时始终使用冻结开场值，恢复原生快照后以快照内的临场值继续。替换开场 JSON 中的参数会改变指纹。新构建要校验原生 build、输入协议和快照格式，分别处理不兼容情况。只有原生字节布局改变时才需要改变该布局的版本号。

### 3.2 临场

[ChangeMatchPlanMessage](../../backend/src/main/scala/services/matches/api/ChangeMatchPlanMessage.scala) 从 matches 读取固定版本的比赛和目标战术。赛前修正、赛中草稿、窗口确认分开处理。保存新战术不会自动调整正在进行的比赛。赛中重交当前生效方案撤销草稿，草稿可追加生涯版本，不能推动引擎或改写续跑快照。

确认时比较目标方案与该队最后生效方案。示例只改防守宽度，保持原有 11 名首发顺序。

```json
{"side":0,"slots":[0,1,2,3,4,5,6,7,8,9,10],"tactics":{"defenseWidth":0.85,"offenseDepth":0.34}}
```

| 变化 | 原生 changes 中的内容 |
|---|---|
| 无变更 | 该队不加入 changes。双方均无变更时允许用空数组确认合法窗口 |
| 只换人或换位 | side 和完整 slots。按冻结队内序号映射，保留锁槽，省略未改的 formation 与 tactics |
| 只改阵型或角色 | side、slots 和完整 formation。按原生实际接收的坐标和角色比较 |
| 只改一项球队指令 | side、slots 及完整两项 tactics。另一项取所选版本的确定值 |
| 同时调整 | 一次提交所有发生变化的部分，双方共用同一 windowId。不得先换人再开第二个窗口改战术 |

**处理原值重发。** [审计实验](grf-tactics-audit.md#四同一快照对照)中两组死球样本重发默认值产生额外轨迹差异。[ApplyTactics](https://github.com/mengguangxuan/football/blob/bbf98e7fcc0ce0bde9646f75f53dc67f3989aa11/third_party/gfootball_engine/src/manager.cpp#L43) 会立即刷新 AI。发送端只发变更字段，原生端对相同规范化值跳过重复刷新。还要检查 [Resume](https://github.com/mengguangxuan/football/blob/bbf98e7fcc0ce0bde9646f75f53dc67f3989aa11/third_party/gfootball_engine/src/manager.cpp#L244) 对 c.supplied 无条件调用 ApplyLineup 的行为，避免纯参数调整顺带重置动态站位。中场恢复、罚下锁槽和真实换人仍须执行。用同快照分别隔离空确认、相同槽位、原值重发、纯换人和纯指令五种操作。

[LineupRules](../../backend/src/main/scala/services/matches/utils/LineupRules.scala#L38) 移除旧指令必须完全相等的限制，替换为新字段和名单校验。C++ 先验证双方，再执行调整。经理回执已返回两队实际采用的用户参数和确认窗口的比赛毫秒，供 Scala 与目标方案对账。区分确认时刻和继续推进后的停止时刻。只在确认成功后写入正式 MatchPlan、PlanApplied；仅真实进出场产生 Substitution。纯战术变更不得改变出场区间或名额。

非法或过期确认保留原窗口和快照。推进途中发生红牌导致草稿失效时保留实际判罚和新窗口，提示重选。原生失败、回执不一致或数据库写入失败时不提交本次变化。重试使用相同操作 ID，已成功则直接返回原回执。

## 4. 实施与验收顺序

| 批次 | 交付内容 | 通过条件 |
|---|---|---|
| T0 固定基线 | 复用[原生测试](../../backend/tools/test_grf_manager.py)和审计脚本，记录构建、种子、两队输入、窗口与时刻 | 同快照重复执行一致，重现原值重发差异。区分战术刷新和槽位重置 |
| T1 类型和存储 | 5 个战术类型、规则、TacticTable、版本化开局与保存查询，更新所有构造点和测试夹具 | 编解码及 0、1 边界通过。拒绝越界、旧结构、重槽、错队、越权、过期版本。跨存档隔离、历史版本、并发、幂等及回滚通过 |
| T2 原生接入 | 开场配置、临场增量、原生确认及快照恢复。先测 C++ 和 Python，再测 Scala 协议 | 使用非默认且主客不同的参数，在首次模拟前核对两队值。单改一项不动另一项。纯换人不刷新指令。普通死球、中场、换边、客队和跨进程恢复均通过 |
| T3 比赛贯通 | 与 B3 新库比赛读写接合，接通开赛、草稿、确认、续跑和终场历史 | 跑通开头案例。确认后注入写入失败再重试，只生效一次。终场删除快照、关闭回放后仍可读取历史方案与正式报告。训练仍引用旧版槽位 |

T1 和 T2 可在独立测试库与引擎构建中分别验证。切换默认入口前必须完成 T3。以 Scala 小单元、独立 SQLite、原生协议、真实经理比赛、完整生涯的顺序验证。运行 sbt compile、FootballUnitTests、BoundaryRegression、FootballBackendSmoke、ManagerMatchSmoke 和新增专项测试。前端切换时同步调用类型并运行 npm run build，旧页面字段不决定后端契约。

**验证战术效果。** 固定局势和阵型，分别改变防守宽度和进攻纵深，在原生测试中检查对应阶段目标站位的横向和纵向跨度。剔除门将、定位球与边界夹取造成的干扰。坐标轨迹不同只能证明模拟受到影响。生效依据来自原生确认，正式统计不得由回放重算。

**升级与回退。** 采用独立新库、新开局和独立 GRF 构建。加载前识别旧战术格式及旧快照，给出明确提示。旧档保留供原程序读取，不自动把旧宽度枚举转换成防守宽度。回退时使用原程序、原构建和原库。

## 5. 后续扩展

下一批优先接入原生已有的进攻宽度、防守纵深，补齐绑定、恢复与行为测试后再扩展 TeamInstructions。中场倾向、阵型中心、局部聚拢和带球偏好先验证产品含义。短长传偏好、推进方向、逼抢、攻守转换、套边和补位需要开发或调整 AI 决策，留到后续，不预建空类型、通用参数表或未生效的开关。
