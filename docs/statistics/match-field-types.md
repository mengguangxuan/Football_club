# 球场类型设计 · 第四版

**第 0–2 层已实现基础类型和现有数据接入，第 3–5 层仍含设计提案。** 本文细化[足球世界类型设计](../overview/football-world-types.md)中的详细比赛。类型名是候选名称，字段用简写表示。先验证能否描述一场比赛，暂不设计 xG、评分或战术评价模型。

> **尽量少定义基本事实，尽量多地从基本事实构造复杂关系。**
>
> **类型的名称应当揭示其表达能力的边界。**
>
> **当对象之间的关系具有明确的定义域和值域时，优先通过类型的组合表达这种关系。**
>
> **领域对象应独立于组织、查询和展示它们的方式。**

本版按[项目的领域类型原则](../../AGENTS.md#二领域类型)重审第 0–3 层。评审每个名字时，先给出一个正例和一个容易混淆的反例，再检查字段是否足以区分两者。第 4–5 层用来检验底层事实是否够用。

一个例子贯穿本稿。A 想把球传给 B，防守人 D 碰到球，最后 C 接到了球。我们希望分别回答四个问题。A 想传给谁？谁实际碰了球？谁获得控制？这次进攻是否延续？每个答案都有自己的证据，缺一项时仍能回答其余问题。

## 在代码里查找类型

文档按推导层次说明类型之间的依赖，源码按足球概念组织。各目录共享 Scala 包 `services.matches.objects`。

| 想了解什么 | 代码位置 | 代表类型 |
| --- | --- | --- |
| 整场比赛的进度与结果 | [matchplay](../../backend/src/main/scala/services/matches/objects/matchplay) | `Match`、`DetailedMatch`、`MatchResult` |
| 进球归属与直接创造机会的关系 | [scoring](../../backend/src/main/scala/services/matches/objects/matchplay/scoring) | `Goal`、`GoalCredit`、`KeyPass`、`ScoringShot`、`Assist` |
| 谁在场、使用哪套方案 | [lineup](../../backend/src/main/scala/services/matches/objects/matchplay/lineup) | `Player`、`Lineup`、`MatchPlan`、`Substitution` |
| 某一刻球和球员的状态 | [field](../../backend/src/main/scala/services/matches/objects/matchplay/field) | `MatchFrame`、`PitchPoint`、`BallControl`、`PlayerMotion` |
| 球队连续控球与运动战易主 | [possession](https://github.com/mengguangxuan/Football_club/tree/167f04302a6ffab48049ca3b87ce784d34f3c82e/backend/src/main/scala/services/matches/objects/matchplay/possession) | `TeamPossession`、`Turnover` |
| 谁触球、怎样出球、谁夺回球权 | [ballplay](https://github.com/mengguangxuan/Football_club/tree/8c66b23e2b2f80b1df7cb4b2691ab5542004313f/backend/src/main/scala/services/matches/objects/matchplay/ballplay) | `Touch`、`Pass`、`Shot`、`Recovery` |
| 裁判判罚与恢复比赛 | [officiating](../../backend/src/main/scala/services/matches/objects/matchplay/officiating) | `Foul`、`CardShown`、`RestartTaken` |
| 时间、记录顺序与回放读写 | [timeline](../../backend/src/main/scala/services/matches/objects/matchplay/timeline) | `MatchClock`、`Timed`、`TimelineFact`、`TimelineFactCodec` |
| 旧存档专用记录 | [legacy](https://github.com/mengguangxuan/Football_club/tree/8c66b23e2b2f80b1df7cb4b2691ab5542004313f/backend/src/main/scala/services/matches/objects/matchplay/legacy) | `Pressure`、`Progression`、`Stop`、`Carry`、`Kickoff` |

例如，查某一帧谁控球，去 `field` 找 `BallControl`。查谁夺回球权，去 `ballplay` 找 `Recovery`。传球可以用于判断助攻、关键传球或失权，这些统计共用 `ballplay/Pass.scala` 中的定义。

## 一览

| 层次 | 核心问题 | 复用现有类型 | 拟新增或细化 | 数据来源 |
| --- | --- | --- | --- | --- |
| 0　身份与参照系 | 谁代表哪队，在何时何地？ | `Athlete`、`Player`、`LineupStatus`、`MatchPlan`、`MatchClock`、`PitchPoint` | `Timed[A]` | 报名、方案和时间顺序 |
| 1　瞬时状态 | 此刻场上怎样？ | `MatchFrame`、`PlayerPosition` | `BallMotion`、`BallControl`、`PlayPhase` | 沿时间采样 |
| 2　动作与判罚 | 谁实际做了什么？ | 现有传球、射门、进球、换人等记录 | `Touch`、`Pass`、`Shot`、`Foul` 等独立类型 | 发生时记录 |
| 3　关系与结果 | 谁能到球？传球到哪儿结束？ | 具体事实、身份、向量 | `KeyPass`、`ScoringShot`、`Assist` 等 | 按问题推导 |
| 4　连续过程 | 哪段时间由谁控制，怎样易主？ | 方案、帧、事件 | `TeamPossession`、`Turnover` | 按时间组织证据 |
| 5　统计视图 | 怎样从一次统计回到原始动作？ | `GetPlayerMatchStatsMessage`、`MatchPlayerAnalysis` | 按实际查询扩展 | 查询时汇总 |

**另有一条决策路径**，从观察到认知、意图、执行，最终产生新状态。当前由 GRF 负责。分析可以读取其中有证据的部分，无需先在 Scala 重写球员 AI。

## 0　同一个人，三个时间尺度

GRF 的 `Player` 随一场比赛运行。我们的游戏跨赛季，必须先回答球员离开这场比赛后，哪些信息应继续存在。

| 类型 | 唯一范围 | 表达什么 | 怎样取得 |
| --- | --- | --- | --- |
| [Athlete](../../backend/src/main/scala/services/athlete/objects/athlete/Athlete.scala) | 生涯中的 `AthleteId` | 个人资料、能力、位置适应性、长期体能和伤停 | 取相应生涯版本。某日效力的俱乐部由 `SquadMembership` 查询 |
| **`Player`** | `(MatchId, AthleteId)` | 本场代表队、报名身份、截至当前记录时刻的参赛状态和上场秒数 | 由报名名单、方案和比赛时钟计算 |
| [PlayerPosition](../../backend/src/main/scala/services/matches/objects/matchplay/field/PlayerPosition.scala) | 一帧中的 `AthleteId` | 实际平面位置。运动与身体观测待扩展 | 每帧只保存一次观测，帧提供时间和比赛上下文 |

### Player 已实现的边界

[Player](https://github.com/mengguangxuan/Football_club/blob/8c66b23e2b2f80b1df7cb4b2691ab5542004313f/backend/src/main/scala/services/matches/objects/matchplay/lineup/Player.scala) 是查询视图。[GetMatchPlayersMessage](../../backend/src/main/scala/services/matches/api/GetMatchPlayersMessage.scala) 供后端服务读取指定版本的比赛详情。由 [MatchParticipation](https://github.com/mengguangxuan/Football_club/blob/f2729ac851de00e6709667ce2f74efec82b1fba0/backend/src/main/scala/services/matches/utils/MatchParticipation.scala) 按队计算，无需额外存表或复制整份 `Athlete`。

| 字段 | 含义 |
| --- | --- |
| `matchId`、`athleteId`、`teamId` | 本场、个人身份与本场代表队 |
| `status` | 最新方案中的 `OnField(slotId)`、`Substitute`、`Withdrawn` 三选一。指最后生效的名单状态，不代表赛后仍在踢球 |
| `started` | 从零秒起第一个正时长区间的在场成员。尚未推进时所有人均未实际首发 |
| `playedSeconds` | 同队相邻方案之间的有效秒数之和，末段截至比赛时钟。同一时刻连续调整仅最后的阵容累积时间 |

新比赛首次推进前可修正首发，原首发回替补席，不写换人事件。中场换人立即消耗名额，新上场者在下半场推进前仍是零秒。出场统计、体能和更衣室只认可正时长。旧记录保留原始方案和换人事件，重算参赛视图时不依赖旧 `appearances` 标记。纪律记录和红牌离场仍属后续设计。

- **现在已有的依据**　[DetailedMatch](../../backend/src/main/scala/services/matches/objects/matchplay/DetailedMatch.scala) 的 `participants` 保存开球时双方入选名单的球员资料，首份双方 `MatchPlan` 区分代表队及首发、替补。新存档的 `appearances` 记录已有正出场时长的人，不能直接回答某一刻谁仍在场。
- **同一人换位**　变的是 `LineupAssignment` 和职责。实际跑到哪里由帧回答，跑出阵型不等于教练换了他的职责。
- **中场换人**　A 和 B 先后占据同一个 GRF 槽位，属于两个不同的 `Player`。按换人前后的有效方案映射槽位，保留同一比赛时间内的事件顺序。旧事件仍指向原球员。
- **红牌和未知**　确认罚下后，即使原方案还列有该球员，也要结束其出场区间。单帧缺人、引擎标为不活跃或未采集判罚，都不足以推断红牌。旧比赛可报告按阵容推算的出场时间及证据限制。
- **终场与转会**　赛后结算可以更新生涯体能，历史资料保持开球版本。GRF 槽位的疲劳观测不能直接覆盖 `AthleteCondition.fitness`。当前换人只更换槽位映射，尚不能保证槽位体能随人重置。

### 时间、空间和顺序

| 参照 | 约定 |
| --- | --- |
| 生涯时间、比赛时间、引擎时间 | 生涯按日期和版本组织，场内沿用 `MatchClock`。新增采集尽量保留原始步号及步内顺序。五秒回放时间仅标识采样点，不能倒推出精确触球时刻 |
| 事实的先后 | 在单场完整时间线中保留原始顺序，同一时钟可有多条记录。先在完整序列里构造关系，再筛选和分页。列表位置只在该版本的查询中有效 |
| 位置与向量 | `PitchPoint(x, y)` 表示位置，`PitchDirection(dx, dy)` 表示平面向量。当前两轴各按 0–100 表示，计算距离需分别按场长、场宽换算。运动分量须注明每引擎步或每秒 |
| 进攻方向 | 保留统一球场坐标。按球队、半场和引擎坐标约定转换到进攻视角，确认是否已经镜像，避免换边后重复翻转 |

## 1　球场状态与球员看到的世界

[MatchFrame](../../backend/src/main/scala/services/matches/objects/matchplay/field/MatchFrame.scala) 当前保存时刻、双方方案索引、球的平面位置和球员位置。第四版保留这一采样入口。新帧还记录引擎步号、球高、运动分量、控制观测和比赛模式。旧帧读回缺失字段时保留未知。

| 类型 | 表达什么 | 边界反例 |
| --- | --- | --- |
| `MatchFrame` | 在同一采样点取得的局面，可供二维回放 | 可恢复整个模拟的引擎快照、两帧之间的所有动作 |
| `PlayerPosition` | 球员 ID 和实际位置 | 方案要求的站位、跑动速度、疲劳值 |
| `PlayerMotion` | 球员在采样时刻的运动向量，可沿用 `PitchDirection` 表达平面分量 | 身体朝向、下一步想去的方向 |
| `BallMotion` | 同一时刻的三维位置与运动分量，可选旋转。平面位置复用 `PitchPoint` | 预测落点、预期射门目标 |
| `BallControl` | 引擎报告某人直接控制，或明确未指定控制人。整项观测缺失时标为未知 | 上一次触球、下一次争抢的优势、整段进攻归属 |
| `PlayPhase` | 运动战、准备恢复比赛、已确认的停赛。准备阶段可带 `RestartKind` | 上下半场、已经执行的开球、回放暂停 |

`PlayerPosition` 与 `PlayerMotion` 按同一帧和球员 ID 关联。疲劳与活动标志属独立观测，等有明确用途再扩展。若采用 `BallMotion`，帧中只保留一份球坐标，旧二维点的高度、运动和旋转均为未知。某一帧没有指定控制人，仍可能是队友之间的传球途中。

### 认知与决策是可选分支

GRF 的 `MentalImage` 可取历史观测并包含球路预测。`PlayerImage` 区分位置、朝向和运动。由此可以提出三种不同的问题。

```text
场上观测 MatchFrame ──→ 空间关系 ──→ 赛后分析
      │
      └─→ 球员可用的信息 ──→ 动作意图 ──→ 执行与碰撞 ──→ 新的帧和事件
```

将来做球员 AI 时，可用 `PlayerView` 表达观察者、观察时刻、可见信息和预测，用 `PlayerCommand` 表达期望移动、传球对象或射门目标。当前只在引擎确实提供时读取目标等信息。即使事后知道 B 处于空位，也不能据此断言 A 当时看见了 B。

## 2　触球、判罚与人员变动

### 先定义足球事实，再组织时间线

[TimelineFact](../../backend/src/main/scala/services/matches/objects/matchplay/timeline/TimelineFact.scala) 是回放使用的 Scala 3 联合类型。每种事实都独立定义。`BallContact` 组合普通触球、传球、射门和解围，`RefereeDecision` 组合犯规、进攻有利和出牌。回放再组合这两个集合与其他记录。[TimelineFactCodec](https://github.com/mengguangxuan/Football_club/blob/8c66b23e2b2f80b1df7cb4b2691ab5542004313f/backend/src/main/scala/services/matches/objects/matchplay/timeline/TimelineFactCodec.scala) 负责回放的 JSON 标签和旧格式转换。[Timed](../../backend/src/main/scala/services/matches/objects/matchplay/timeline/Timed.scala) 组合比赛时刻、事实和可选的观测步号。[BallContacts](https://github.com/mengguangxuan/Football_club/blob/52a0ffee9f5c668e1b2716b5d84b88eeba7193a1/backend/src/main/scala/services/matches/utils/BallContacts.scala) 可分别提取射门及已核实的触球，保持顺序并保留同刻的不同记录。

以下为 Scala 类型草图。沿用现有的身份、时钟、坐标和射门目标类型。代码仅示意结构，省略编解码和校验。

```scala
final case class Timed[+A](clock: MatchClock, fact: A, engineStep: Option[Int] = None)

enum TouchKind:
  case IntentionalKick, IntentionalNonKick, Accidental, Unknown, Unverified

final case class Touch(by: AthleteId, at: Option[PitchPoint], kind: TouchKind)
final case class Pass(touch: Touch, intendedReceiver: Option[AthleteId], target: Option[PitchPoint])
final case class Shot(touch: Touch, target: Option[ShotTarget])
final case class Clearance(touch: Touch)
```

`Timed[A]` 将事实与比赛时刻组合。比赛由外层上下文确定，内部 `Touch` 共用出球时间。允许相同的值在时间线中出现两次。时间相同或字段相等都不能证明两条记录对应同一次动作。原始步号及步内顺序若能取得，应随采集来源保留。

| 名称 | 应当包括 | 应当排除 |
| --- | --- | --- |
| `Touch` | 人与球发生的接触，包括意外折射 | 挥脚落空、仅靠近球、球碰门柱 |
| `TouchKind` | GRF 能确认的接触性质，如有意非脚部触球 | 单凭非脚部触球判为头球，或推测出球目的 |
| `Pass` | 有传球证据且已触球的出球，即使最终被截 | 仅发出传球指令、队友碰巧接到一次解围 |
| `Shot` | 有射门证据且实际触球的攻门，包括被封堵的射门 | 复用射门动画的解围、尚未执行的射门指令 |
| `Clearance` | 能确认目的是解除险情的出球 | 仅凭飞行距离识别的大脚球 |

`Unknown` 表示已经确认接触但具体方式未知，`Unverified` 保留旧动作中缺少独立触球证据的情况。

**一次触球只写一条记录。** 有明确目的时写入 `Timed[Pass]`、`Timed[Shot]` 或 `Timed[Clearance]`，只能确认接触时写入 `Timed[Touch]`。查询所有触球时，取出各条记录中唯一的触球事实，维持原有顺序。预期接球人、实际接球人、传球是否成功分别由指令、后续控制证据和统计规则回答。

若一脚球兼具多种可能目的，只采纳引擎明确给出的主动作，证据冲突时保留普通触球。已有射门记录缺触点时允许位置未知，不能用五秒区间末尾的球坐标代替出脚位置。

### 犯规、判罚与重新开球

GRF 已接入进球者、乌龙、确认犯规、出牌和进攻有利。实际重新开球仍待采集。准备定位球的观测不能证明已经执行。

GRF 的 `Foul` 带有处理状态，`RefereeBuffer` 可以包含尚未执行的安排。同一推进片段内，裁判确认后才将候选犯规按原顺序写入。缺少候选时使用确认步。进攻有利持续到引擎撤销候选时只记录有利。出牌取裁判给牌的步号，罚下的生效时间可能更晚。每个事实使用自己的 `Timed` 时刻，有直接证据时再把具体事实组合成关系。

| 名称 | 最小信息与正例 | 边界反例 |
| --- | --- | --- |
| `Foul` | 已确认的犯规。记录犯规方、被侵犯方和地点，个人归属允许未知，时间取犯规发生时刻 | 仅检测到碰撞、裁判尚在评估的候选记录 |
| `AdvantagePlayed` | 裁判确认有利并让比赛继续，关联原犯规 | 仅因比赛未停便认定裁判给了有利 |
| `CardShown` | 出牌对象、牌色和出牌时刻，可关联此前犯规 | 裁判拟出牌、上一帧已有的黄牌标志 |
| `RestartKind` | 开球、球门球、任意球、角球、界外球、点球六种方式 | 恢复原因、主罚人、执行时刻 |
| `RestartTaken` | 已实际恢复比赛，带方式、执行队、已知的主罚人和地点 | 准备罚任意球、每一帧都重复出现的定位球状态 |
| `Goal` | 正式确认的得分球队，已知时区分本方进球者和对手乌龙，可关联触球 | 射正、被判无效的入网、根据最后触球人猜测进球者 |

例如第 62 分钟发生犯规，裁判示意有利，第 64 分钟才出黄牌。这里有一次犯规、一次有利决定和一次出牌。出牌和原犯规可以组合为一次追罚，不能把犯规时间改成 64 分钟，也不能额外生成一次任意球。

### 阵容与赛程

| 名称 | 应当包括 | 应当排除 |
| --- | --- | --- |
| `Substitution` | 正式发生的人员替换，保留球队和换出、换入名单 | 零分钟修正首发、同一批人换位 |
| `PlanApplied` | 某队一份方案正式生效，引用本场方案索引 | 保存供下一场使用的战术版本 |
| `HalfTime`、`FullTime` | 上半场结束、全场结束的比赛节点 | 暂停回放、进程退出、采样区间结束 |

中场换人时，`Substitution` 与 `PlanApplied` 可以共用一个时钟，在完整时间线上各占一个位置。新上场球员进入有效阵容后，仍须等比赛时间实际推进才累计出场秒数。

### 旧记录怎样接入

1. **只在读写边界处理旧标签。** 现有 JSON 和回放顺序保持可读。旧 `Shoot` 读作射门，`TeamGoal` 读作个人未知的进球。缺少触球证据的历史动作保留原含义，不加入已核实的触球次数。
2. **按证据解释旧分类。** `Recovery` 保留 GRF 逐步观测到的控制方变化，五秒采样可能漏掉短暂易手，不能直接计抢断。`Progression`、`Pressure` 只用于旧记录。后续可从传球、站位、运动和控制证据推导推进与压迫。`Carry` 描述一段带球过程，`Stop` 需要停球证据，二者都不能自动折算为一次新触球。旧 `Kickoff` 仅在确认实际开球后映射为 `RestartTaken`。
3. **展示时合并。** 回放可以把上述具体记录合并为封闭的时间线联合类型，按时间与原顺序展示。它只负责遍历和显示。统计函数仍分别消费传球、射门、判罚等窄类型。回放列表经过筛选后可能丢失中间触球，不用于判定助攻。

## 3　人与人、人与球、人与空间

从同一帧构造不同关系。先采用函数，需要表达互斥结果或携带证据时才引入类型。瞬时空间查询限定在同场、同一时刻有效的球员集合内。

| 关系 | 输入 | 可以回答 | 仍需其他证据 |
| --- | --- | --- | --- |
| 人与人 | 两人位置及运动向量 | 距离、接近或远离 | 主动盯防、压迫意图 |
| 人与球 | 人球位置、运动、可达范围 | 可能接触球的人和预计到球顺序 | 实际触球、最终控制者 |
| 人与空间 | 点或线段、各人位置和运动 | 谁离传球线路最近、谁更早到达某点 | 球员实际选择哪条路 |
| 球队与空间 | 本场归属、有效阵容、进攻方向、各人位置 | 阵型宽度、纵深、平均站位 | 是否按教练意图执行 |

**最后触球、直接控制、争球优势和球队回合可以有四个不同的答案。** GRF 的 `HasPossession`、`HasBestPossession`、`HasUniquePossession` 分别考虑控球条件、相对到球时间、对手是否也具备控制条件。它们可以同时成立。建议把优势和排他性保留为独立判断，允许多名球员同时有争球机会。公开的 `ball_owned_player` 无法还原全部内部判断。

### 用组合构造助攻

把一次传球和一个进球放在一起，只得到一个候选对。助攻关系是这些候选对中符合判定规则的子集。第一版已在 [DirectScoring](https://github.com/mengguangxuan/Football_club/blob/84a100d66940ec9a578dae738b5b2391f4ae0c2b/backend/src/main/scala/services/matches/utils/DirectScoring.scala) 实现“队友最后一传直接形成射门并得分”的口径。查询时从同场时间线和完整回放构造三组关系，结果不写回比赛。

按记录顺序处理触球。五秒采样帧反映区间末尾的状态，在同一时刻的所有事实之后读取。接球队友可以直接射门，也可以连续触球后再射门。意向接球人只表示出球意图。实际接球由有意触球、直接射门或控球观测支持。出现其他人触球、意外折射、控制方改变、停赛或重新开球等证据时，结束当前关联。后一传取代前一传，补射单独判断。仅在得分队和进球人均与射门相符时建立直接得分关系。

这个口径只统计有直接证据的关系。新版完整回放在五秒采样之间补存每个 GRF 观测步的控球和阶段。发生折射后即使原射门者获记进球，也保留进球并排除直接助攻。旧存档缺少完整回放或阶段、控制信息时，相关统计显示未知。

```scala
final case class KeyPass(pass: Timed[Pass], shot: Timed[Shot])
final case class ScoringShot(shot: Timed[Shot], goal: Timed[Goal])
final case class Assist(pass: Timed[Pass], goal: Timed[Goal])
```

| 关系 | 成立的证据 | 排除的组合 |
| --- | --- | --- |
| `KeyPass` | 队友接到最后一传，保持控制后射门。本例也计入得分的射门 | 接球人又把球传给第三人后，第三人才射门 |
| `ScoringShot` | 能确认这一脚射门直接产生该进球 | 同一秒内先被扑出的第一脚射门，随后补射得分 |
| `Assist` | 两个关系共享同一次射门，且传球与进球符合选定的助攻规则 | 仅在时间上相邻的传球与进球 |

数学上，记上述前两种关系为 K 和 S。这里的 p、s、g 都指一次具体发生的传球、射门和进球。

```text
候选(p, g) ⇔ 存在 s，使 K(p, s) 且 S(s, g)
助攻(p, g) ⇔ 候选(p, g) 且本次进球满足助攻规则
```

**怎样确定是同一次射门？** 按场次读取完整时间线，逐次处理射门。在当前这一脚之前查找直接形成机会的传球，在它之后查找由它产生的进球。两侧证据都必须来自本次遍历，不能跨过下一次射门去匹配进球。下面的函数从同一个 `shot` 构造两种关系，避免事后再用时钟或字段相等来配对。

```scala
def directAssist(
  shot: Timed[Shot],
  creatingPass: Option[Timed[Pass]],
  resultingGoal: Option[Timed[Goal]],
  eligible: (KeyPass, ScoringShot) => Boolean
): Option[Assist] =
  for
    pass <- creatingPass
    goal <- resultingGoal
    if eligible(KeyPass(pass, shot), ScoringShot(shot, goal))
  yield Assist(pass, goal)
```

这个函数只枚举已证实的助攻。统计时还要检查采集范围，缺失证据不能计为零。类型保证传入的对象类别正确。同队、先后顺序、射门归属和折射规则由查询验证。若要解释某次助攻，可以同时返回构造它的 `KeyPass` 和 `ScoringShot`。这些关系在查询时构造，原始传球、射门和进球各保存一次。

**反例测试**　A 传给 B，B 在同一秒连续射门两次，第一脚被扑出，第二脚补射得分。即使两条射门的球员、目标和时钟字段完全相同，第一脚产生的 `KeyPass` 与第二脚产生的 `ScoringShot` 也不能拼接。本例中 A 没有直接助攻。若旧记录连进球来自哪一脚都无法确认，则结果未知。

**保留独立的进球事实。** 乌龙、传中直接入网、只有球队比分变化的记录都可以有 `Goal`。无需为它们补造 `Shot`。若日后采用允许无射门助攻的规则，可从其他已证实的因果过程构造同一个 `Assist`。

**不可推导的关系单独保留。** 例如裁判明确说明第 64 分钟的黄牌追罚第 62 分钟的犯规，可用 `CautionForFoul(foul: Timed[Foul], card: Timed[CardShown])` 表达。若原始判罚数据有明确关联，应在采集时保留该组合，时间线可以从中投影两个时刻。若只有两条孤立记录，即使当事人相同也不猜测因果。独立出牌仍可单独存在。

### 从传球构造接球关系

[PassOutcome](https://github.com/mengguangxuan/Football_club/blob/e2efee752b17b4739fa19cbb6c6d9087630997fe/backend/src/main/scala/services/matches/objects/matchplay/ballplay/PassOutcome.scala) 组合一次 `Timed[Pass]` 和可选的 `Timed[PassEnd]`。传球按发生次数区分，结束时间取判定依据出现的时刻。缺少证据时结束项为空。查询结果不写入时间线。

[Passing](https://github.com/mengguangxuan/Football_club/blob/e2efee752b17b4739fa19cbb6c6d9087630997fe/backend/src/main/scala/services/matches/utils/Passing.scala) 按原始顺序读取比赛事实和区间末尾的回放帧。出脚时的意向接球人保留在原传球中。队友或对手的控球可以由控球观测、夺回球权或下一次有意传球、射门确认。一脚传球可以同时结束上一脚传球，并开启下一次判断。单次普通触球不足以确定接球人。有意触球人与后续控球人冲突时保留未知。单纯的意外折射允许球继续飞行。

| 结束方式 | 统计口径 |
| --- | --- |
| `ReceivedBy` | 另一名队友接到，算成功。按实际接球人汇总传球去向 |
| `OpponentControl` | 对手控制，算未成功。仅凭这一项无法判定具体拦截动作 |
| `ReturnedToPasser` | 本人重新控球，算未成功。忽略出脚同一步仍显示本人控球的观测 |
| `OutOfPlay` | 观察到角球、球门球或界外球准备或执行，算未成功 |
| `Interrupted` 或缺少结束项 | 犯规、进球、半场边界、中断或证据不足，仅计尝试次数 |

旧回放五秒一次的采样可能遗漏短暂的控球和死球变化。此处统计已判定传球的成功率。新回放还可将传球结果与逐步控球记录组合，判断有明确证据的传球失权与拦截。

### 其他跨时刻关系

- **`ShotOutcome`**　关联射门与最终结果。门将碰球、门柱反弹、随后入网可以依次发生。中间接触单独保留，碰球不能直接计成功扑救。
- **证据完整性**　比赛进行中允许结果待定。终场后缺证据标为未知。现有 `Recovery` 依赖控球队变化，无法独立证明抢断和具体失球者。旧 `Progression` 和 `Pressure` 事件继续可读。

## 4　从直接控制到连续回合

[MatchSequence](https://github.com/mengguangxuan/Football_club/blob/e2efee752b17b4739fa19cbb6c6d9087630997fe/backend/src/main/scala/services/matches/utils/MatchSequence.scala) 按引擎步号合并时间线与控球观测。同一步先处理触球等记录，再读取步末观测。完整回放的 `MatchFrame.intermediate` 只保存前一帧之后、当前帧之前的 `ControlReading`，每项组合 `BallControl` 和 `PlayPhase`。连续数组的步号由当前帧步号倒推。空数组表示中间没有步，字段缺失表示未采集。关键帧不重复保存这些观测。

[Possessions](https://github.com/mengguangxuan/Football_club/blob/167f04302a6ffab48049ca3b87ce784d34f3c82e/backend/src/main/scala/services/matches/utils/Possessions.scala) 从完整回放构造 `TeamPossession`。每段保留球队、起止步号、首位和最后一位确认控球的球员。区间左闭右开。同队传递、无人控制的飞行阶段或单纯折射延续原回合，直到确认对手控制、比赛中断或半场结束。开球前和恢复比赛后尚未确认控球方的时间留空。控球率为该队回合总步数占两队回合总步数之比。

`Turnover` 组合首尾相接且属于不同球队的两个回合。死球和中场边界会留下间隔。仅当上一回合最后控球人传出球，且传球结果指向下一回合起始步和首位控球人时，才归属传球失权。再找到该对手在传出之后、确认控制之前或同一步的有意触球，才记一次拦截。带球被断、停球失误和反击仍待另行判定。引擎观测步内发生又消失的控制无法由步末观测还原。

## 5　用一次折射检验整个设计

A、B、C 是队友，D 是对手。下表是评审用例。假设这段时间的控制变化有完整证据，当前接入还无法完整采集这些信息。

| 顺序 | 直接事实 | 可以得到的结论 |
| --- | --- | --- |
| ① | `Pass`，A 出脚传球，指令明确指向 B | 一次传球、一次触球，目标是 B |
| ② | 球在空中，观测没有指定控制人 | 结果待定 |
| ③ | `Touch`，D 意外碰球，随后球偏转 | D 一次触球，尚无证据表明 D 控制了球 |
| ④ | `BallControl`，C 首次建立控制，未提供具体触点 | 实际控制人为 C。按队友控制口径传球成功，按是否送达预期对象口径未送达 |
| ⑤ | `Shot`，C 射门 | 射门一次，结果待定 |
| ⑥ | `Touch`，门将碰到球 | 计一次接触，尚不能确认扑救成功 |
| ⑦ | `Goal`，裁判确认进球有效 | 球队进球一次。助攻能否成立需明确折射规则和进球归属 |

在这段记录里，①和⑤各自已经包含一次触球。③和⑥各提供一次独立接触。④只有控制证据时不能再补记接触，⑦也不增加触球数。因此能直接核实四次接触。若另有 C 接球时的触点，则再计一次。

按本例的直接助攻口径，若③的折射不打断传球，且证实⑤直接产生⑦，就能由 `KeyPass(①, ⑤)` 和 `ScoringShot(⑤, ⑦)` 构造 `Assist(①, ⑦)`。预期目标 B 和实际接球人 C 可以不同。

若③改为 D 控制球再被 C 抢回，两次控制转换会把原进攻切成多个回合。若只有①和④附近的五秒采样，两种过程都可能发生。此时应标示证据缺口，不能补造中间过程。

赛后统计通过 [GetMatchReportMessage](../../backend/src/main/scala/services/matches/api/GetMatchReportMessage.scala) 返回一份 [MatchReport](../../backend/src/main/scala/services/matches/objects/apiTypes/MatchReport.scala)。GRF 负责事实判定和统计校验，Scala 保存报名对照和统计正文。查询时按 [报告协议](../backend/scala-backend.md) 区分已确认的零次、部分覆盖和未采集。

## GRF 对照与实施边界

当前 [Scala 适配器](https://github.com/mengguangxuan/Football_club/blob/2477f443b85b1d2eff64a4b41f0ffe026960f7cf/backend/src/main/scala/services/matches/utils/GrfMatchEngine.scala) 推进到中场或终场，[Python 程序](../../backend/tools/grf_match.py) 每五个比赛秒保存一次位置。采集事件可以使用更细的时间顺序。GRF 续跑快照只用于恢复模拟，不作为领域查询接口。

下表对应项目当前使用的 GRF 源码版本 `3d9e754`，路径相对 `third_party/gfootball_engine/src/`。C++ 内部存在的字段未必已通过 Python 公开。

| 源码入口 | 可借鉴的区别 | 项目现状或取舍 |
| --- | --- | --- |
| `defines.hpp`、`onthepitch/match.cpp` | `SharedInfo`、`PlayerInfo` 与引擎内部对象 | 已采集球与球员位置、球高、运动分量、控球人和比赛模式。旋转、疲劳和活动标志可后续补采 |
| `gamedefines.hpp` | 指令、目标和触球类别 | 原生补丁按发生顺序采集触球类别、位置、出脚时的意向接球人和射门人。持续抱球期间的归属更新不计新触球 |
| `onthepitch/referee.hpp`、`onthepitch/referee.cpp` | 候选犯规、裁判决定和恢复比赛 | 直接读取裁判确认犯规和给牌的分支。黄牌状态和比赛模式不足以复原判罚经过 |
| `onthepitch/player/player.cpp`、`onthepitch/team.hpp` | 到球时间、个人与球队控球优势 | 借鉴各个问题的区分。模拟器内部估计值不作为官方比赛事实 |
| `onthepitch/AIsupport/mentalimage.hpp`、`onthepitch/ball.hpp` | 历史观测、球路预测和实际轨迹 | 留给未来决策研究，现阶段不保存每名球员每步的认知副本 |

### 评审重点

1. 只拿到 `Timed[Pass]` 时，能否明确知道谁传了球，同时允许目标人和最终结果未知？
2. 在一次折射、一脚射门、一次门将接触和一次进球之间，能否逐条回查证据，且每次触球只计一次？
3. 同刻换人和方案生效、犯规和延迟出牌，能否保留各自的发生顺序和有证据的联系？旧记录证据不足时能否显示未知？
