# 课程版战术方案与验收

2026-12-23 · 设计草案。玩家在战术板上拖动摆阵，用自然语言布置行为。课程展示重点是 Scala 类型如何表达教练意图，以及如何从一段比赛核对指令的生效条件。

[Scala 类型与组合规则](tactics-v1-types.md) · [战术 API 草案](tactics-api.md) · [长期设计](tactics-system.md) · [开源实现与类型审查](tactics-type-design.md)

## 当前支持与第一版范围

| 环节 | 已有能力 | 第一版计划 |
| --- | --- | --- |
| 阵型 | [站位编辑器](../../frontend/src/pages/tactics/components/SlotEditor.tsx)选择阵型位置，支持拖动摆阵、坐标微调、切换预设与位置职责 | 继续核对换位后的指令与人员分配 |
| 球队参数 | [战术服务](../backend/scala-backend.md#战术数据)已支持 16 项 GRF 参数，前端可编辑两项 | 保留现有参数作为基线，叠加条件指令和跑动人数上限 |
| 指令类型 | [Scala 领域类型](tactics-v1-types.md)已接入战术版本与 GRF | 补齐预览和输入提示 |
| 指令输入 | Codex 把自然语言转换为结构化提案，玩家预览，Scala 校验并保存 | 验证多要求指令和歧义处理 |
| 执行与复盘 | [GRF 执行九种动作，提供内部诊断](grf-directives.md) | 展示命中条件、候选动作和未获批准的原因 |

第一版采用有限的行为和分层条件。完整战术语言、任意公式、跨事件记忆和多人流程编排留待后续研究。

## 在战术板上摆阵

1. 玩家直接拖动标记。按[球场白线以内的绘制区域](../../frontend/src/ui/pitch/Pitch.tsx)换算坐标，纵向 X 和横向 Y 均为 0–100。拖动预览与数值输入共用同一份草稿，松手后仍可调整，保存时才提交新版本。摆阵无需调用 Codex。
2. 每个标记都要能找到对应的[阵型位置](../../backend/src/main/scala/services/tactics/objects/FormationSlot.scala)。[现有带名单的标记](../../frontend/src/ui/pitch/formationMarkers.ts)使用球员 ID，编辑时需另带阵型位置 ID。拖动只改该位置的基准点，保留 ID、顺序、球员分配、位置类别和绑定指令。将球员拖过另一个标记不会换人。
3. 玩家可以另选[位置类别](../../backend/src/main/scala/services/athlete/objects/athlete/Position.scala)。将中前卫推到锋线后，若仍标为中前卫，就继续匹配中前卫指令。改为中锋才改变按类别选择的范围。改动前后都要展示受影响的指令。
4. [保存校验](../../backend/src/main/scala/services/tactics/utils/TacticRules.scala)要求 11 个有序阵型位置、唯一 ID、一名门将和合法坐标。同一战术跨版本保持 ID 与顺序。[比赛阵容](../../backend/src/main/scala/services/matches/utils/LineupRules.scala)另行检查实际出场者。罚下一人时允许对应位置空缺。

例如玩家摆 5-0-5，可以放一名门将、两名边后卫、三名中后卫、两名边锋和三名中锋。三个中锋各有独立的阵型位置 ID。若只给正中那个位置下达回撤指令，接替他的人继续执行，两侧中锋不受影响。阵型名称、每条线人数和左右对称性不参与合法性判断。

**拖动也可能改变引擎行为。** [当前 GRF 适配器](../../backend/src/main/scala/services/matches/utils/grf/GrfRequestBuilder.scala#L44)按基准点 Y 区分边后卫和边锋的左右角色，Y 小于 50 取左，否则取右。外场球员的参考纵深还取决于全队外场基准点的 X 范围。预览需提示派生角色变化，验收时分别看基准点、目标点和实际坐标。

## 从教练意图到类型

同一条规则里，比分看本队，阶段看球队，距离和相对侧看执行者，盘带门槛看持球人。先选候选人，再对每人判断条件。具体字段见[类型草图](tactics-v1-types.md)。

> 擅长盘带的中场拿球时，让弱侧边后卫套上接应。接球后多尝试传中。两名边后卫不能同时套上。

第一版按球的位置近似判断弱侧。将球和阵型基准点统一到本队进攻方向，横向三等分，分界线归中路。球在左路时，基准点在右路的执行者处于弱侧，反之亦然。球或执行者基准点在中路时不匹配强弱侧。即使 GRF 把 Y 为 50 的边后卫编码为右后卫，这一规则也不会将他选作弱侧球员。

以下 `minimum` 是教练确认的盘带门槛，`onePlayer` 是通过校验的人数 1。中场三个类别任选其一，同时要求该持球人的盘带能力达到门槛。

```scala
val backs = Target.Positions(NonEmptySet.of(FullBack))
val midfield = Target.Positions(NonEmptySet.of(
  DefensiveMidfield, CentralMidfield, AttackingMidfield))
val whenToRun = SupportWhen(
  self = OffBallFilter(side = Some(RelativeSide.Weak)),
  carrier = Some(CarrierFilter(midfield, Map(Attribute.Dribbling -> minimum))))

val run = Rule(backs, Instruction.Support(
  SupportAction.Run(RunKind.Overlap), whenToRun), Tendency.Often)
val limit = RunLimit(backs, RunKind.Overlap, onePlayer)
val cross = Rule(backs, Instruction.WithBall(BallAction.Cross), Tendency.Often)
```

`run` 提高启动套上的倾向，`limit` 让所有边后卫共享一个名额。持球人仍可选择其他接球队友。**传中规则有一处近似**，`cross` 会影响边后卫每次持球。若教练只接受“这次套上后第一次接球”，第一版应提示暂不支持。扩大范围前须由教练确认。

再看一条独立指令。“落后或距球不超过五米时，中锋加强压迫”可以拆成两条规则。下例中 `fiveMetres` 为距离上限 5 米，两项都成立时只调整一次评分。

```scala
val strikers = Target.Positions(NonEmptySet.of(Striker))
val press = Instruction.Defend(DefenceAction.Press)
val behind = Rule(strikers, press, Tendency.Often, score = Some(ScoreState.Trailing))
val near = Rule(strikers, Instruction.Defend(DefenceAction.Press,
  DefenceWhen(self = OffBallFilter(within = Some(fiveMetres)))), Tendency.Often)
```

两条规则都要求对方控球。追平后只剩距离条件可能生效。若原话是“落后且距球不超过五米”，应给 `near` 同时加上比分条件，保留一条规则。

## 从保存到比赛

详细设计分为 [Scala 到 GRF 的协议](grf-directive-protocol.md)、[C++ 决策与执行](grf-directive-execution.md)和[如何验证战术生效](grf-directive-checks.md)。以下是拟实施流程。

1. 战术板和 Codex 共用当前战术草稿。教练可以[逐条新建、翻译并在赛后归档战术](coach-tactics.md)。Codex 只提议当前一条，保留其他条目。球员重名、要求超出表达范围时提示教练。比赛逐帧决策不调用 Codex。
2. Scala 的 `tactics` 服务区分外部提案和领域对象，校验范围、引用、冲突和版本，保存新版本。`matches` 服务读取所选版本，转换为引擎协议并记录实际生效时刻。现有战术的指令与约束集合初始为空。
3. 开场与临场都传递规则。[增量判断](../../backend/src/main/scala/services/matches/utils/grf/GrfRequestBuilder.scala#L69)要覆盖仅改偏好或人数上限的情形。旧协议无法执行时明确报错。
4. GRF 从同一帧生成候选动作，合并同人同动作的偏好，再统一检查在执行和新申请的跑动。先保留仍合法的任务，再按候选评分分配余量，同分按阵型位置顺序。新上限收紧时也要重新检查已有任务，超额者退出。
5. 套上获准后记住执行者与启动侧。转移球不会把任务转交另一名边后卫。接球、跑动结束、丢球、离场或任务被撤销时释放名额。换人继承位置指令，接替者需重新申请跑动。续跑快照须保留未结束的任务，避免重复启动。

## 实施与 Demo 验收

依次验证类型与编解码、保存查询、战术板、GRF 协议和决策、Codex 提案与回放。先固定局面测试单条规则，再用同阵容同种子对照默认战术。

| 场景 | 观察与反例 |
| --- | --- |
| 拖动摆阵 | 有名单和无名单时各摆一次 5-0-5。保存重开后坐标一致、分配不变。跨过 Y 为 50 的线时检查角色提示 |
| 类型与校验 | 无球传中、把防守转换用于接应应无法通过类型检查。空选择集合、过期版本和失效位置引用应在写入前被拒绝 |
| 弱侧套上 | 左右镜像互换执行者。中路、传球在途无持球人、能力低于门槛时均不给该规则加分。球转侧后已有任务保留原执行者 |
| 共享名额 | 另设两侧都符合条件的套上偏好。左右同时申请最多批准一人。限制改为 0 后检查退出与续跑 |
| 中锋回撤与两翼拉宽 | 只让中间的中锋回撤并换人验证继承。另测两翼拉宽时相同球区的横向目标间距 |
| 近球压迫 | 比较落后且近球、持平且近球、持平且远球三种局面，预期加分次数分别为 1、1、0 |

保留提案、实际生效版本和对应比赛时刻。回放能证明球员去了哪里，解释原因还需要决策记录。
