# 课程版战术方案与验收

2026-12-23 · 第一版设计草案。目标是让教练用自然语言调整阵型和球员行为，能从 Scala 类型读懂指令的含义，并能在比赛中验证它何时生效。

## 从哪里开始

| 环节 | 已有能力 | 第一版计划 |
| --- | --- | --- |
| 阵型 | [阵型校验](../../backend/src/main/scala/services/matches/utils/TacticRules.scala)检查 11 个有序位置、唯一 ID、一名门将、0–100 坐标及跨版本 ID 顺序 | 允许按基准点自由布置，验证 5-0-5 和不对称阵型在 GRF 中的实际站位 |
| 球队参数 | [比赛服务](../backend/scala-backend.md#战术数据)已支持 16 项 GRF 参数，前端可编辑两项 | 保留现有参数作为基线，叠加条件指令和球队约束 |
| 指令输入 | 已有版本化战术和临场调整入口 | Codex 将自然语言转换为修改提案，Scala 校验并保存 |
| 执行与复盘 | GRF 有动态站位，回放有球和球员坐标 | 引擎解释指令，演示时展示命中条件、候选动作及被约束挡下的原因 |

先实现有限的足球行为、可组合的条件和少量球队约束。完整战术语言、任意公式、多人流程编排和通用状态机留待后续研究。长期方向见[系统概述](tactics-system.md)。

## 阵型位置与执行者

文档统一使用“阵型位置”，对应现有 [FormationSlot](../../backend/src/main/scala/services/matches/objects/tactics/FormationSlot.scala)。位置类别沿用 [Position](../../backend/src/main/scala/services/athlete/objects/athlete/Position.scala)。阵型由位置组合而成，无需枚举每种阵型名称。

例如 5-0-5 可以配置一名门将、两名边后卫、三名中后卫、两名边锋和三名中锋。三名中锋各有独立 ID 和基准点。给正中那个阵型位置下达回撤指令，换人后由接替者继承。给某名球员的指令只跟随本人。跑动改变实时坐标，阵型位置分配仍由本场阵容决定。

## Scala 领域模型草图

以下展示类型关系，省略导入、构造器和编解码。沿用项目的球员身份与能力类型。为阵型位置 ID、距离、人数和能力阈值分别定义不透明类型，用智能构造器校验范围。每个独立领域类型单独成文件。

```scala
enum Target:
  case Player(id: AthleteId)
  case At(id: FormationPositionId)
  case ByPosition(position: Position)
  case AnyOf(targets: NonEmptyList[Target])

enum Condition:
  case TeamInPossession, TeamDefending, Trailing, SelfOnWeakSide
  case CarrierMatches(target: Target)
  case CarrierAbilityAtLeast(attribute: Attribute, minimum: Rating)
  case DistanceToBallBelow(limit: Metres)
  case AllOf(items: NonEmptyList[Condition])
  case AnyOf(items: NonEmptyList[Condition])
  case Not(item: Condition)

enum OnBall:
  case Cross, SwitchPlay, Dribble
enum OffBall:
  case Overlap, DropDeep, StayWide, Press
enum Tendency:
  case Rarely, Balanced, Often

enum Instruction:
  case WithBall(target: Target, when: Condition, action: OnBall, tendency: Tendency)
  case WithoutBall(target: Target, when: Condition, action: OffBall, tendency: Tendency)

enum TeamConstraint:
  case MaxConcurrent(target: Target, action: OffBall, limit: PlayerCount)
```

`Target` 按当前出场分配选人，多个分支命中同一人只执行一次。`WithBall` 要求本人控球，`WithoutBall` 要求本人无球，因此后者也适用于本队进攻时的接应。距离条件以执行者为起点。持球者不明时依赖其属性的条件为未知，取反仍为未知，仅明确成立时触发。

## 一条教练指令怎样落地

> 擅长盘带的中场拿球时，让弱侧边后卫套上接应。接球后多尝试传中。两名边后卫不能同时套上。

下例用教练指定的盘带门槛 `minimum` 表达“擅长”。中场集合由防守中场、中前卫和进攻中场三个位置类别组合。弱侧取球所在边路的对侧，球在中路时不选弱侧。执行者所属边路看阵型基准点。

```scala
val backs = ByPosition(FullBack)
val midfield = Target.AnyOf(NonEmptyList.of(
  ByPosition(DefensiveMidfield), ByPosition(CentralMidfield), ByPosition(AttackingMidfield)))
val trigger = AllOf(NonEmptyList.of(TeamInPossession, SelfOnWeakSide,
  CarrierMatches(midfield), CarrierAbilityAtLeast(Dribbling, minimum)))

val run = WithoutBall(backs, trigger, Overlap, Often)
val cross = WithBall(backs, TeamInPossession, Cross, Often)
val cover = MaxConcurrent(backs, Overlap, onePlayer)
```

这里有一处近似。传中偏好适用于边后卫每次持球，无法限定为刚才套上后的第一次接球。Codex 应在提案中说明扩大了适用范围，供教练确认。若教练要求严格限定，返回暂不支持。持球人仍会比较传球机会，套上不保证收到分球。

## 从输入到执行

1. Codex 读取当前版本和可用的阵型位置、球员及指令，返回结构化修改提案。名字有歧义时请求澄清。比赛逐帧决策不调用 Codex。
2. Scala 的 `matches` 服务把外部消息解码为领域对象。拒绝未知行为、越界值、失效引用、过期版本和同一目标同一条件下互相矛盾的倾向。未修改的字段沿用原值，保存新版本并记录实际生效时刻。
3. 引擎协议独立编码规则。旧战术缺省使用空指令和空约束。临场只改一条指令也要触发增量下发，旧协议无法执行时明确报错。
4. GRF 以同一帧局面求值。倾向调整已有候选动作的评分。多条规则命中同一动作时，球员优先于阵型位置，阵型位置优先于位置类别，同级取较保守的倾向。无命中沿用基线。
5. 球队统一检查正在执行和拟开始的任务。套上名额已满时保留现有合法跑动，空位按候选评分分配，同分按阵型位置顺序决定。已获准的球员保持任务至接球、结束跑动或丢失球权，避免球转移时换人。丢球后恢复防守站位。

## 实施与 Demo 验收

依次完成 Scala 类型与单元测试、比赛服务保存和查询、GRF 协议与决策、Codex 提案、前端回放。先用固定局面检验规则，再用相同阵容和种子对照默认战术。赛果只作背景。

| 场景 | 观察与反例 |
| --- | --- |
| 类型与校验 | 无球传中无法通过 Scala 类型检查。非法 JSON、重复阵型位置 ID 和过期版本在写入前被拒绝 |
| 弱侧套上 | 左右镜像局面互换执行者。能力低于门槛时不加分。两边同时申请时最多批准一人 |
| 中锋回撤 | 只调整指定阵型位置的接应目标，换人后再查继承关系 |
| 两翼拉宽 | 对照相同球区内两翼目标点的横向间距，检查回放实际移动 |
| 落后时压迫 | 在相同防守局面切换比分，检查上抢候选评分，追平后撤销加成 |
| 5-0-5 | 检查保存、下发和稳定控球时的站位，区分阵型基准点与引擎调整后的目标点 |

验收时保留提案、实际生效版本和对应比赛时刻。回放只证明球员去了哪里，解释原因还需要引擎的决策记录。更多边界用例见[类型设计审查](tactics-type-design.md)。
