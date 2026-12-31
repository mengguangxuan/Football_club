# 战术在一场比赛中怎样生效

[总体设计](tactics-api-design.md) · [消息目录 M01–M07](tactics-api-catalog.md#服务内部与跨服务) · [战术方案 API](tactics-api.md) · [战术规则与限制](tactics-v1-types.md) · [现有比赛写入](../../backend/src/main/scala/services/matches/api/MatchWrite.scala)

**[本场预览](../../backend/src/main/scala/services/matches/api/PreviewMatchPlanMessage.scala)已可调用。已有比赛写入已接入[GRF 条件指令](grf-directives.md)。** 本场名单、红牌、实际生效时刻由 matches 持有。在此服务新增单队预览，战术库继续允许无名单保存。换人后接替者能否继承指令，应由实际分配和指令目标决定。

## PreviewMatchPlanMessage

```scala
final case class PreviewMatchPlanMessage(
  at: ReadAt, matchId: MatchId, teamId: TeamId, selection: MatchSelection)
  extends APIMessage[Either[CareerError, MatchPlanPreview]]

final case class MatchPlanPreview(
  at: ReadAt, matchId: MatchId, teamId: TeamId, selection: MatchSelection,
  assignments: Vector[TargetAssignment])

enum TargetAssignment:
  case Executor(rule: RuleRef, candidates: Candidates)
  case Carrier(rule: RuleRef, candidates: Candidates, shortfalls: Vector[Shortfall])
  case RunGroup(limit: LimitRef, candidates: Candidates)

final case class Candidates(
  eligible: Vector[LineupAssignment], unavailable: Vector[TargetGap])

final case class Shortfall(
  player: AthleteId, attribute: Attribute, required: Rating, actual: Rating)

enum TargetGap:
  case NotRegistered(player: AthleteId)
  case Substitute(player: AthleteId)
  case Withdrawn(player: AthleteId)
  case Dismissed(player: AthleteId)
  case Vacant(position: FormationPositionId)
  case AbsentKind(kind: Position)
  case KeeperExcluded(player: AthleteId)
```

- 请求复用 [MatchSelection](../../backend/src/main/scala/services/matches/objects/matchplay/lineup/MatchSelection.scala)，传 tacticId、tacticVersion 和完整 lineup。只接受已保存的版本。用 GetTacticMessage 按 at、球队和版本精确读取。请求不接收玩家自报的体力、能力、红牌、换人次数或当前战术。
- 每个执行者选择、显式持球人选择、共享限制分别产生一行。[RuleRef 和 LimitRef](tactics-api.md) 指向具体条目和局部下标，结合球队、方案 ID 与版本解释。即便执行时合并，也保留[每条战术的来源](coach-tactics.md)。eligible 复用位置与球员的配对，按阵型顺序排列。替补选择顺序、姓名和球衣号码均不参与匹配。
- 单队预览检查本队可行性，不检查对方报名或承诺开球。无效名单沿用比赛写入错误，如重复报名、未分配应有人位置或缺少门将返回 400。未找到战术返回 404，已结束的比赛返回 409。有效名单中某条指令无人匹配仍返回 200，保留空行和具体原因。
- 纯查询，不推进比赛、不创建待执行调整、不调用 GRF。读取历史 revision 时只使用当时已知的事实。提交可能因伤停、比赛推进或执教权变化失败，写入时重新校验。

## 谁决定指令给谁

| 时点 | 依据 | 由谁处理 |
| --- | --- | --- |
| 赛前尚未报名 | 预览时的本队成员、可用名单和能力 | matches 用 GetRegisteredSquadMessage 与 GetAthletesMessage 查询，开赛时重新读取 |
| 已报名或临场 | 本场原始报名、冻结能力、当前已生效方案、红牌和实际出场历史 | matches 从 DetailedMatch 读取，提案名单替换该队整份候选分配 |
| 已有待执行调整 | 预览以已生效名单为起点，编辑器可用 pending 填充输入 | 再次提交覆盖该队待执行方案，未确认的换人不重复扣名额 |
| 球员决策时 | 当前比分、球权、阶段、持球者、距离、强弱侧与正在进行的跑动 | GRF 根据同一帧决定倾向和跑动名额，预览不给出命中结论 |

1. 预览和写入复用 matches 内部的 [LineupRules](../../backend/src/main/scala/services/matches/utils/LineupRules.scala) 及同一套分配逻辑。将现有依赖 WriteStep 的读取部分拆出，共用 ReadAt 和连接。检查人员只用公开 API，不跨服务访问表或 utils。
2. 按阵型顺序关联本次 selection 的首发分配。Everyone 先取全部在场者。执行者和跑动组仅保留外场球员，个人指定门将时用 KeeperExcluded 解释。持球人条件另行判断。Players 只匹配本人。FormationPositions 按具体 ID 取当前占位人。Positions 依据阵型内的位置类别，忽略球员个人擅长位置。红牌空位不产生执行者。具体 ID 不在阵型中属于战术引用错误。
3. 对个人目标逐个说明缺席原因。候选名单中换下者按换下处理，赛前改报替补仍是替补。具体位置空缺报告 Vacant，类别不存在报告 AbsentKind。部分匹配同时返回合格人选和缺口。球员不可用时先报告身份状态，不再检验该人的能力。
4. Carrier 只列满足全部门槛的可能持球者，门槛均针对同一个人，按属性逐项报告不足。只有 Carrier 携带 shortfalls，低于门槛者不进入它的 eligible。这不影响该球员在其他行的资格。运行时还必须确认他实际持球且与接应者不同。RunGroup 列出受同一个人数上限约束的成员，名额为 0 也列出。一个人可同时属于多个限制组。
5. 分配结果按需构造，不单独存表。引擎收到的选择须保留个人、具体位置、类别和全队的优先级。即使当前名单完全相同，也不能把位置目标永久展开为球员 ID。

## 从选择到确认

| 消息 | 必须提交的业务参数 | 成功后能断言的事实 |
| --- | --- | --- |
| StartMatchMessage | matchId、home 和 away 两份 MatchSelection | 双方报名通过，阵容与能力已记录，比赛处于 PreMatch |
| ChangeMatchPlanMessage | matchId、teamId、selection | 开球前修正开场方案。开球后形成 pending，提交与现行方案相同的选择可撤销待执行调整 |
| AdvanceMatchMessage | matchId、推进目标与可选控制参数，有暂停窗口时传 confirmWindow | GRF 成功确认后才更新本场生效方案，使用实际比赛时钟 |
| GetMatchMessage | worldId、matchId、可选 revision | 从 openingPlans、带时钟的 MatchPlan 事件及 pending 区分开场、已生效和待执行方案 |

写入另带 write 和可信 actor。保存战术本身不修改任何场次。临场选择已保存的旧版本也合法。训练继续引用排定的版本。复盘某时刻时从开场方案按 MatchClock 顺序应用截至该时刻的已确认事件，不能用战术库最新版覆盖历史。

[当前 GRF 适配](../../backend/src/main/scala/services/matches/utils/grf/GrfRequestBuilder.scala) 已支持规则和人数上限的传输、增量比较、回执校验与续跑状态。旧协议在推进时拒绝。过期窗口按现有校验返回 400，引擎确认失败返回 409，整个事务回滚。

具体字段见 [GRF 指令协议](grf-directive-protocol.md)。预览中的 eligible 只列当前可执行者，传输时还要保留可能替补上场的人。引擎的[决策记录](grf-directive-checks.md)通过实际生效的方案版本还原到教练条目。

## FindMatchPlanUsesMessage

[查询消息](../../backend/src/main/scala/services/matches/api/FindMatchPlanUsesMessage.scala)注册为认证只读 `POST /api/findmatchplanuses`。[战术历史页](../../frontend/src/pages/tactics/components/MatchPlanUses.tsx)在选定的生涯版本批量查询。以下示例中的 worldId 与 revision 需换成本次生涯的值。

```json
{
  "worldId": "example",
  "revision": 18,
  "teamId": "man-utd",
  "versions": [
    { "tacticId": "opening-man-utd", "version": 2 },
    { "tacticId": "opening-man-utd", "version": 3 }
  ],
  "from": "2026-12-04T16:00:00Z",
  "until": "2026-12-05T16:00:00Z"
}
```

`versions` 是非空集合，按战术 ID 和正整数版本号匹配。重复引用合并。可省略 revision 读取最新提交，可分别省略 from 和 until 放开开球时间下界或上界。范围起含止不含，非法范围返回 400。路由解析授权生涯的读取版本，不采信外部传入的 at。

一次读取该队在此生涯版本可见的比赛，按开球时间和比赛 ID 升序返回。每行含 `matchId`、`kickoff`、`home`、`away` 和 [usage](../../backend/src/main/scala/services/matches/objects/apiTypes/PlanUsage.scala)。未报名的赛程、详细记录中没有匹配项的比赛不返回。仅保存一版战术不产生出场证据。

| usage 分支 | 含义 |
| --- | --- |
| Registered | 开球前报名的 tactic，仍可修正，尚无生效区间 |
| Played | 当前阶段 phase、所查版本已生效的 intervals、仍待确认的 pending。若只有 pending 命中，intervals 为空 |
| NoDetail | 简赛等记录缺少详情，无法判断是否使用，对所有版本查询都保留这类场次供核对 |

[区间计算](../../backend/src/main/scala/services/matches/utils/MatchPlanHistory.scala)从开场方案开始，按比赛毫秒及事件序号依次应用本队已确认的 MatchPlan。仅换人且战术版本不变时合并连续时间，切回旧版本时另起一段。先划分区间再筛选版本，避免漏掉未选版本造成的中断。每段保留 tactic、from、until 和 active。末段只记录到当前比赛时钟，终场后所有段均已结束。pending 不切断原区间。

## 验收场景

| 输入或操作 | 应观察到的结果 |
| --- | --- |
| 5-0-5 三个中锋，仅正中位置回撤 | 该位置只选中一人，按中锋类别选人则有三人 |
| A 换成 B，同一位置另有 A 的个人指令 | 预览显示 B 继承位置指令，个人指令无人执行。确认前生效方案仍为 A |
| 边后卫被罚下，待执行方案含该球员 | 该队原待执行调整失效。重新预览时空位保留，不能用替补填回 |
| 两名中场各满足一项能力门槛 | 两人都不满足同一个持球者的全部条件。传球在途也不能推定持球人 |
| 只将两人共享的套上上限从 1 改为 0 | 同阵同人也触发协议更新。确认后重新检查已有跑动，续跑不恢复被撤销任务 |
| 保存后又改阵，客户端重发旧确认 | 相同操作原样重试返回已有回执。新操作引用过期 revision 返回 409，无重复换人 |
