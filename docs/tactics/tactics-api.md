# 战术方案的保存与预览

[总体设计与首期验收](tactics-api-design.md) · [逐项消息目录](tactics-api-catalog.md)。本文细化 T01–T04，M01 单列于比赛预览文档。

[课程版方案](tactics-v1.md) · [战术类型](tactics-v1-types.md) · [本场预览与应用](match-plan-api.md) · [当前可用接口](../backend/scala-backend.md#战术数据)

**预览和保存共用 [TacticProposal](../../backend/src/main/scala/services/tactics/objects/apiTypes/TacticProposal.scala)。** 教练可以先设计一套没有首发名单的战术，保存后供多场比赛和训练选用。临场调整只影响指定比赛。方案校验和本场人员预览分别归战术与比赛服务。战术板的假设局面另见 [T42](tactics-api-design.md#局面判定)。单条战术的翻译、收藏与评价见[教练战术工作流](coach-tactics.md)。

## 教练可以做什么

| 教练的操作 | 服务与消息 | 成功结果 | 变化 |
| --- | --- | --- | --- |
| 浏览球队的方案 | tactics · GetTeamTacticsMessage(at, teamId) | Vector[Tactic]，每套取当时最新一版 | 扩展返回的 Tactic |
| 打开或比较指定版本 | tactics · GetTacticMessage(at, teamId, tacticId, version) | Tactic | 同上 |
| 检查未保存的方案 | tactics · PreviewTacticMessage(at, teamId, proposal) | TacticPreview | 新增，只读 |
| 新建或修订方案 | tactics · SaveTacticMessage(write, actor, teamId, proposal) | WorldUpdate，含 TacticSaved(id, version) | 使用 proposal 入参 |
| 看本场谁会执行 | matches · PreviewMatchPlanMessage(at, matchId, teamId, selection) | MatchPlanPreview | 新增，只读 |
| 报名、改阵、确认执行 | matches · StartMatchMessage、ChangeMatchPlanMessage、AdvanceMatchMessage | WorldUpdate | 保留入参，扩展执行内容 |

消息签名省略通用的 `APIMessage[Either[CareerError, A]]` 和 `plan(connection)`。按现有 [路由](../../backend/src/main/scala/services/system/api/APIRoute.scala) 用 POST，两条预览路径为 `/api/previewtactic`、`/api/previewmatchplan`。查询传顶层 worldId 和可选 revision，由服务端解析 at。写入传 WorldWrite(worldId, expectedRevision, operationId)，actor 由认证边界填入。预览也校验生涯访问权限。

## 草稿与版本

以下是 Scala 签名。Tactic 已含 entries。新提案中 entries 必填，执行所需的 TacticalDirectives 由条目推导。提案保留用户提交的规则顺序和冲突项，才能指出哪两条互相矛盾。

```scala
enum TacticProposal:
  case Create(id: TacticId, draft: TacticDraft)
  case Revise(id: TacticId, baseVersion: Int, draft: TacticDraft)

final case class TacticDraft(
  formation: Formation, instructions: TeamInstructions, entries: Vector[CoachTactic])

final case class Tactic(
  id: TacticId, version: Int, formation: Formation,
  instructions: TeamInstructions, entries: Vector[CoachTactic])
```

- Create 要求该生涯中 ID 未占用，服务端分配 v1。Revise 要求同队、基版正好是最新版，服务端分配下一版。复制方案使用新 ID。回退时将旧内容作为新草稿，以当前最新版为基版提交，保留已有比赛引用。
- 每次提交完整方案。前端在本地修改一条指令，保留其余指令、限制、阵型和全部 16 个参数。草稿解码要求 16 项齐全，避免局部提交把其他值重置为默认值。空集合明确表示清除。第一版不提供逐字段补丁、草稿表或发布状态枚举。
- Codex 只翻译教练正在编辑的一条战术。客户端保留原始基版、球队和 ID，展示与原稿的差异，玩家确认后提交同一提案。无法表达的要求单独列出，不能推定玩家同意删除原指令。手动编辑与 AI 提案走同一条路径。

## 预览能发现什么

```scala
final case class TacticPreview(at: ReadAt, review: TacticReview)
enum TacticReview:
  case Rejected(problems: NonEmptyVector[TacticProblem])
  case Ready(candidate: Tactic, notices: Vector[TacticNotice],
    directives: TacticalDirectives, sources: DirectiveSources)

final case class DirectiveSources(
  rules: Vector[NonEmptyVector[RuleRef]], limits: Vector[NonEmptyVector[LimitRef]])

final case class RuleRef(entryId: CoachTacticId, index: Int)
final case class LimitRef(entryId: CoachTacticId, index: Int)
enum TargetUse:
  case Executor(rule: RuleRef)
  case Carrier(rule: RuleRef)
  case RunGroup(limit: LimitRef)

enum TacticProblem:
  case DuplicateEntry(id: CoachTacticId, indices: NonEmptyVector[Int])
  case WrongSize(count: Int)
  case GoalkeeperCount(count: Int)
  case DuplicatePosition(id: FormationPositionId)
  case OutsidePitch(id: FormationPositionId)
  case ChangedPositionOrder
  case EmptyEntry(id: CoachTacticId)
  case BlankText(id: CoachTacticId)
  case TooManyDirectives(rules: Int, limits: Int)
  case UnknownPosition(at: TargetUse, id: FormationPositionId)
  case UnresolvedPlayers(requested: Vector[AthleteId])
  case ConflictingRules(first: RuleRef, second: RuleRef)
  case InvalidInstructions
  case InvalidVersion

enum TacticNotice:
  case NoMatchingPosition(at: TargetUse, kind: Position)
  case PlayerOutsideSquad(at: TargetUse, id: AthleteId)
  case DuplicateRule(duplicate: RuleRef, retained: RuleRef)
  case CombinedLimits(inputs: NonEmptyVector[LimitRef], effective: RunLimit)
```

Ready 的 sources 两列按 directives.rules 和 directives.runLimits 顺序逐项对齐，引用对应条目的原始下标。输入条目 ID 重复时先报告原数组位置。

1. 先解码字段、枚举和数值。错误分支、空选择集合、非法能力门槛、空 ID、非正基版等直接拒绝。按条保留输入，校验条目 ID 唯一、原话非空且每条至少含一项偏好或限制。
2. 对照同一生涯版本检查归属与基版。阵型沿用 [TacticRules](../../backend/src/main/scala/services/tactics/utils/TacticRules.scala) 的十一人、唯一位置、单门将、坐标和顺序约束。修订可改位置类别和坐标。新建允许 5-0-5 等自定义布局。
3. 遍历执行者、持球人过滤和跑动上限三处引用。具体位置必须在阵型中。按类别选人时允许暂时无人匹配。汇总个人 ID，通过 GetAthletesMessage 验证存在性。该消息遇到缺失只报告整批失败，返回 UnresolvedPlayers 标明待核对的集合，不将整批判为不存在。通过 GetRegisteredSquadMessage 读取本队成员。离队球员保留个人指令并提示，伤停与本场报名留给比赛检查。
4. 复用 [TacticalDirectives.from](../../backend/src/main/scala/services/tactics/objects/directives/TacticalDirectives.scala) 的去重、冲突与最严上限规则。预览收集结构化诊断，保存重复执行相同校验。引用下标从 0 开始，指向对应条目内的原始数组。Ready 展示保留来源的候选版本，未占用版本号。

## 一次修订怎样调用

假设已读到本队战术 `current`，教练希望移除选中的一条战术，其他字段不变。以下按消息构造顺序示意，读写各自使用请求事务。

```scala
val draft = TacticDraft(current.formation, current.instructions,
  current.entries.filterNot(_.id == selectedId))
val proposal = TacticProposal.Revise(current.id, current.version, draft)
val preview = PreviewTacticMessage(at, teamId, proposal)
// 仅在 Ready 且玩家确认后提交。write.expectedRevision 取返回的 at.revision。
val save = SaveTacticMessage(write, actor, teamId, proposal)
```

从 WorldUpdate.events 取 TacticSaved 的 ID 和版本，用返回的 revision 重新查询。将该版本与候选名单组成 MatchSelection，调用 [PreviewMatchPlanMessage](match-plan-api.md)。若只想保存供下轮使用，到保存成功即可结束。

## 提交与失败处理

- 预览可跳过，不写表、不保留令牌。保存沿用 [TimelineWrite](../../backend/src/main/scala/services/timeline/api/TimelineWrite.scala)，以球队和完整提案构造操作键。重试相同操作返回原回执，重用 ID 改内容返回 409。新操作在事务内检查执教权并重做预览校验，追加版本、事件和回执一起提交或回滚。
- 查询不到指定版本返回 404。解码失败或直接保存无效草稿返回 400。预览发现可修正的方案问题返回 200 Rejected。版本过期、ID 占用或状态冲突返回 409。生涯 revision 与战术 version 独立，冲突时重读并展示差异，禁止自动覆盖。预览通过也不授予写权限。
- 假设生涯 r40 打开 v3，预览得到候选 v4。此时训练提交产生 r41，沿用 r40 保存会失败。重读后若 v3 仍最新，可用 r41 重新预览提交。若他人已保存 v4，须先合并改动。比赛引用 v3 时仍按 v3 执行。
- [SaveTacticMessage](../../backend/src/main/scala/services/tactics/api/SaveTacticMessage.scala) 已切换到 `{write, teamId, proposal}`。旧调用方须同步更新。历史版本的存储和读取格式保持不变。
