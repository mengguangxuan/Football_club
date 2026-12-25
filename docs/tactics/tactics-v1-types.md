# 课程版战术类型与组合规则

[返回第一版方案与验收](tactics-v1.md) · [Scala 3 源码](../../backend/src/main/scala/services/tactics/objects) · [类型测试](../../backend/src/test/scala/services/tactics)。已接入[版本存储、比赛与 GRF](grf-directives.md)。以下按阅读顺序展示签名。

## 先分清四个问题

| 问题 | 谁提供事实 | 教练能限制什么 |
| --- | --- | --- |
| 比赛局面如何 | 本队与对手的比分 | 领先、持平或落后 |
| 球队在做什么 | 控球队、最近一次确认易主和攻防阶段 | 进攻或防守中，仅转换期、仅稳定期或两者都适用 |
| 谁来执行 | 当前阵容和阵型位置分配 | 球员、具体阵型位置、位置类别或全队，再按本人相对侧和距离筛选 |
| 谁持球 | 同一决策时刻确认的持球者 | 接应时对本方持球人的身份和能力提出要求 |

球权、持球人和阶段分别判断。传球在途可以保持球队控球，现场却没有持球人。刚丢球和落位防守都可能由对方控球。上下半场由现有 [ManagerPhase](../../backend/src/main/scala/services/matches/objects/matchplay/ManagerPhase.scala) 表达，不能用来判断攻防转换。

## 选择范围与条件

```scala
enum Target:
  case Everyone
  case Players(ids: NonEmptySet[AthleteId])
  case FormationPositions(ids: NonEmptySet[FormationPositionId])
  case Positions(kinds: NonEmptySet[Position])

enum ScoreState:
  case Leading, Level, Trailing
enum AttackPhase:
  case Transition, Settled
enum DefencePhase:
  case Transition, Settled
enum RelativeSide:
  case Strong, Weak

final case class OffBallFilter(
  side: Option[RelativeSide] = None, within: Option[Metres] = None)

final case class CarrierFilter(
  who: Target, minimums: Map[Attribute, Rating] = Map.empty)

final case class SupportWhen(
  phase: Option[AttackPhase] = None, self: OffBallFilter = OffBallFilter(),
  carrier: Option[CarrierFilter] = None)

final case class DefenceWhen(
  phase: Option[DefencePhase] = None, self: OffBallFilter = OffBallFilter())
```

- 同一集合内任选其一，集合去重且非空。不同字段同时满足，能力表中的每项下限都要由**同一名持球人**满足。[能力下限](../../backend/src/main/scala/services/tactics/objects/conditions/CarrierFilter.scala) 编码为属性与门槛的二元组数组，解码先检查重复再构造映射。不同条件间的“或”用多条完整规则表达，无递归逻辑节点。
- `None` 只表示教练未限制该项。过滤器本身始终有值，`OffBallFilter()` 表示无附加筛选。`carrier = None` 允许本队传球在途时接应，`Some(CarrierFilter(Everyone))` 要求确认一名本队持球人。事实未知时，有关要求不通过。
- `FormationPositionId` 在当前战术内解析，跨方案须带球队、战术 ID 和版本。阵型位置、比赛报名、在场状态、战术训练和条件指令共用这一类型。JSON 仍传非空白字符串。类型区分引用的对象，位置是否属于指定版本仍须查该版本的阵型。`Positions` 读取当前分配的阵型位置类别。球员个人擅长的位置只影响能力评估。
- `Attribute` 按 [AthleteAttributes](../../backend/src/main/scala/services/athlete/objects/athlete/AthleteAttributes.scala) 的 22 项能力封闭定义。门槛 `Rating` 使用同一量纲 0.01–1，比较本场冻结值。`within` 为本人到球的地面距离上限，用非负有限米数，包含端点。

## 按决策场景限定行为

```scala
enum BallAction:
  case Cross, SwitchPlay, Dribble, ThroughBall
enum RunKind:
  case Overlap, DropDeep, RunInBehind
enum SupportAction:
  case Run(kind: RunKind)
  case StayWide
enum DefenceAction:
  case Press
enum Tendency:
  case Rarely, Balanced, Often

enum Instruction:
  case WithBall(action: BallAction, phase: Option[AttackPhase] = None)
  case Support(action: SupportAction, when: SupportWhen = SupportWhen())
  case Defend(action: DefenceAction, when: DefenceWhen = DefenceWhen())

final case class Rule(
  target: Target, instruction: Instruction, tendency: Tendency,
  score: Option[ScoreState] = None)

final case class RunLimit(group: Target, kind: RunKind, maximum: PlayerCount)
```

| 指令 | 启动前提 | 类型应当排除的组合 |
| --- | --- | --- |
| `WithBall` | 本队控球，执行者本人持球 | 持球传中却另指定一名队友为持球人 |
| `Support` | 本队控球，执行者本人无球 | 接应时传入防守转换阶段或传中动作 |
| `Defend` | 对方控球，执行者参与防守 | 防守时检查本方持球人的盘带能力 |

分支已限定控球方，教练无需再填一次。争抢中无法确认控球方时不启动这三类指令。只在明确要求阶段时检查具体阶段。防守转换与进攻转换各有自己的类型。

`RunLimit` 只约束有开始和结束的进攻跑动，人数取 0–11 的整数。0 表示禁止该类跑动。`Rarely` 仍允许执行，`StayWide` 调整持续站位，二者都不能代替人数上限。边后卫接球后已结束套上，却可能仍在前场。因此“至多一人套上”无法保证“至少一名边后卫留守”。

## 校验和执行的边界

| 时机 | 检查 |
| --- | --- |
| 构造与解码（已实现） | [TacticalDirectives.from](../../backend/src/main/scala/services/tactics/objects/directives/TacticalDirectives.scala) 接受规则和跑动上限。相同规则去重，同目标、指令、比分的倾向冲突时拒绝，同组同类上限取最小值。解码拒绝未知字段、空选人集合和越界值 |
| 确认阵容（已接入） | 按本场报名解析身份，空位没有执行者。换人后重新匹配位置指令，单独指定原球员的指令不转移 |
| 同帧决策（已接入） | 同一球员同一动作只调整一次。按个人、阵型位置、位置类别、全队依次优先。同级先用有附加条件且命中的规则，再用无条件规则。仍有冲突时取较低倾向。不同动作由引擎比较可行性与得分 |
| 联合分配（已接入） | 每人同时最多一项进攻跑动。每个上限都要满足，交叠组各自按不同球员计数。同组同类多条上限取最小值。人数约束始终优先于倾向 |

跨维度的“或”只能拆分不依赖历史的偏好。例如“落后或离球很近时加强压迫”可拆成两条。若把“两个位置合计最多一人套上”拆成两个各限一人的约束，就会允许两人同时出发。应在同一个 `RunLimit` 中传入这两个阵型位置的集合。第一版不支持混合个人和位置的联合限额，遇到这种要求需说明限制。
