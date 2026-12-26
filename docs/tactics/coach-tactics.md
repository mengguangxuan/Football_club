# 从「新建战术」到赛后归档

[总体设计](tactics-api-design.md) · [消息目录](tactics-api-catalog.md) · [战术方案 API](tactics-api.md) · [比赛预览与应用](match-plan-api.md) · [规则类型](tactics-v1-types.md)

**[条目存储和比赛执行](grf-directives.md)已接入，可通过自然语言布置直塞打身后组合。战术助教已支持翻译、采纳和预览。下文的通用编辑、收藏和赛后归档仍为设计。** 教练可以在同一场比赛里布置多条战术，赛后逐条评价，挑选值得留用的条目。只给一名球员的一句指令也可以独立命名和归档。

## 完整工作流的设计目标

1. 在本场战术板点「新建战术」，可先选球员或阵型位置，也可直接输入自然语言。例如「让达洛特拿球后多传中」。给它起名「达洛特传中」。
2. Codex 返回可读的解释和结构化候选。预览显示「仅达洛特本人 · 本人持球 · 更倾向传中 · 换人后不继承」。教练可改成「右后卫位置上的人」，预览改为该位置的接替者继续执行。
3. 确认后加入本场方案草稿。再建一条「落后时，中场球员离球五米内加强逼抢」。两条可以同时使用，也可单独修改、移除或撤销。移除一条后重新检查剩余条目。
4. 点「应用到本场」时，预览完整方案的冲突与合并，确认后保存方案，再以保存的版本预览本场人员分配，确认后应用。比赛中操作要区分待执行和已生效。
5. 终场后按条目展示用过的版本与时段。教练可以只收藏第一条，给第二条写「部分成功，前场断球多了，但后腰离开了防区」。下次从战术库选取时可以看到这场记录。

## 一条战术和一套方案

| 粒度 | 建议的 Scala 类型 | 身份与用途 |
| --- | --- | --- |
| 一条战术 | CoachTactic | 教练能单独新建、解释、评价和复用的意图 |
| 一套方案 | Tactic | 同一版本内的阵型、16 项球队参数和有序的多条战术 |
| 本场安排 | MatchPlan | 本队在该场某时刻采用的方案版本与名单 |
| 底层规则 | Rule、RunLimit | 一条战术可以同时产生多条行为偏好和共享限制 |

```scala
final case class CoachTactic(
  id: CoachTacticId, name: String, instruction: String,
  rules: Vector[Rule], runLimits: Vector[RunLimit])

final case class TacticEntryRef(
  tacticId: TacticId, version: Int, entryId: CoachTacticId)
```

- CoachTacticId 使用独立的非空 ID 类型，在同一方案内唯一。修改保留 ID，复制产生新 ID。定位历史内容需要球队、方案、版本和条目 ID。名称与原话均可修改，历史版本不变。
- 每条至少有一条规则或一项限制，允许单独布置「两名边后卫同时套上至多一人」。方案允许没有条目，仍可用阵型和球队参数开赛。
- 保留每条的原话与规则归属。按方案顺序展开，调用 TacticalDirectives.from 生成执行内容。重复偏好只执行一次，同组同类上限取最严值。预览列出所有来源条目和局部下标。冲突要明确指出涉及哪几条，由教练修改。禁止把合并后的规则反写覆盖各条原稿。
- 两条分别限制上限为 1 和 0 时，执行上限为 0。移除第二条后恢复为 1。教练仍能独立评价两条，无法由同一次跑动推断各条的独立贡献。

## Codex 的职责

```scala
final case class TranslateCoachTacticMessage(
  at: ReadAt, teamId: TeamId, matchId: Option[MatchId], formation: Formation,
  lineup: Option[Lineup], selected: Option[Target], instruction: String)

enum Translation:
  case Proposed(name: String, explanation: String,
    rules: Vector[Rule], runLimits: Vector[RunLimit])
  case NeedsClarification(question: String)
  case Unsupported(requirements: NonEmptyVector[String])
  case Unverified

final case class TranslationItem(source: String, translation: Translation)
final case class TranslationResult(at: ReadAt, items: NonEmptyVector[TranslationItem])
```

战术服务通过[共享 AI 服务](../../backend/src/main/scala/services/tactics/api/TranslateCoachTacticMessage.scala)生成候选。只读接口 `POST /api/translatecoachtactic` 返回 `{at, items}`。每次输入 1 至 2000 字符的教练原话和阵型，可选比赛、名单与选中目标。服务核对球队和球员引用，发给模型的上下文包括本队球员 ID、姓名、位置、候选布置与可用动作。球员实际能力留给后续预览检查。模型调用前释放数据库连接，返回后重新核对身份与生涯版本，前端只展示与当前草稿对应的结果。

每项包含一段连续原话 `source` 和一个 `translation`。教练以整项为单位勾选。比如「B 费多直塞，他持球时库尼亚打身后」的两条规则共用持球人，采纳时成为一个条目。追加的「阵地战边锋多传中」可单独采纳。共享人数限制和它约束的配合也应放在同一项内。

| 分项结果 | 教练能做什么 |
| --- | --- |
| Proposed | 核对原话、动作、条件和限额，勾选后加入本地草稿 |
| NeedsClarification | 补充具体人选或消除歧义，再生成提案 |
| Unsupported | 查看缺少的能力，保留或改写这段原话 |
| Unverified | 该项未通过校验且复核未修复。可重新生成，不会加入草稿 |

### 助教怎样判断一项要求能否表达

[Scala 能力目录](../../backend/src/main/scala/services/tactics/utils/TacticCatalog.scala)为 T30、T51 的输出格式和规则解码提供同一组动作。T51 将动作按球权和职责分组，向模型提供每组的适用阶段、可选条件，以及每个动作的足球含义、正例和反例。新增动作时，需在枚举对应的分支补上说明并更新[覆盖测试](../../backend/src/test/scala/services/tactics/TranslationTest.scala)。

| 决策场景 | 动作 | 可附加条件 |
| --- | --- | --- |
| 本人持球进攻 | 传中、转移、盘带、直塞 | 比分、进攻阶段 |
| 本队控球且执行人无球 | 套上、回撤接应、打身后、拉开宽度 | 比分、进攻阶段、强弱侧、离球距离、持球队友及其能力下限 |
| 对方控球 | 逼抢 | 比分、防守阶段、强弱侧、离球距离 |

「中锋回撤接应」对应中锋位置类别、`Support → Run → DropDeep` 和增加倾向。原话未限定持球队友或阶段时，两项都留空。改为「阵地进攻时，B 费持球时中锋多回撤接应」，就要同时限定 `Settled` 和 B 费本人持球。「防守时回撤保护中卫」要求另一种防守跑位，目前无法表达。

### 一次请求内的复核

1. 共享 AI 服务先检查输出格式。[战术校验器](../../backend/src/main/scala/services/tactics/utils/TranslationWire.scala)核对原话顺序和覆盖范围，允许分项之间省去空白或分隔标点。每组独立转换成规则和限额，检查球员、槽位、字段组合与组内冲突。
2. 格式错误或原话有遗漏时，带原因重试整段。能划分原话时，只复核出错和被判为不支持的部分。校验错误带上 Scala 的诊断。疑似误拒只标记原话和 `recheck`，避免将前一轮的拒绝理由当成事实。若模型误把几项独立安排合在一起拒绝，允许在该组内细分。所有子项必须通过校验且完整覆盖该组原话。复核仍使用相同的阵型、名单、能力目录和原话，不能改动已通过的候选。
3. 每次翻译最多调用两次模型。已通过的分组在局部复核失败时仍可采纳。整段始终无法解析时，页面保留输入供重试。球员身份是否与昵称一致、语义上哪些动作相互依赖，仍需教练对照明细确认。

- 「他」指代不清、选择了球员却要求接替者继承时，先澄清。回答后把澄清结果并入教练确认的原话重新翻译。「接到这次套上的分球才传中」需要跨事件记忆，当前返回 Unsupported，不能擅自改成每次拿球都多传中。
- 每个采纳项由前端分配独立 ID，条目只记录对应原话。其他原话留在输入框。整套方案中的跨条目冲突由「检查草稿」和保存前的预览核对。原有条目、基版和比赛状态均不交给模型改写。
- Codex 无权保存、下达换人、逐帧指挥或替教练给出成败结论。手动创建与翻译结果共用后续校验和提交。

## 提交顺序

先 PreviewTactic，再由教练确认 SaveTactic。使用回执中的确切版本调用 PreviewMatchPlan，确认名单后走 StartMatch 或 ChangeMatchPlan，临场等待 AdvanceMatch 确认。每次写入用独立操作 ID 和最新 revision。若比赛写入失败，保留已保存方案，明确显示「尚未应用」，重读比赛状态后再提交。编辑过程中无需每条都保存一次。

## 赛后归档与评价

```scala
final case class MatchTacticUse(matchId: MatchId, teamId: TeamId, entry: TacticEntryRef)
final case class ActiveInterval(start: MatchClock, end: MatchClock)
final case class UsedTactic(use: MatchTacticUse, intervals: NonEmptyVector[ActiveInterval])
enum MatchTacticUses:
  case Recorded(uses: Vector[UsedTactic])
  case NoDetailedRecord
final case class ArchivedTactic(use: MatchTacticUse, entry: CoachTactic, review: Option[CoachReview])
final case class ArchivePage(
  items: Vector[ArchivedTactic], next: Option[String], at: ReadAt)
final case class ReviewedTactic(use: MatchTacticUse, review: CoachReview)
enum Verdict:
  case Successful, PartlySuccessful, Unsuccessful, Inconclusive
final case class CoachReview(
  verdict: Verdict, strengths: String, weaknesses: String, notes: String)
```

| 建议的消息 | 归属与返回 | 责任 |
| --- | --- | --- |
| GetMatchTacticUsesMessage(at, matchId, teamId) | matches，MatchTacticUses | 每项含 MatchTacticUse 与非空的生效时段，起止用 MatchClock |
| ArchiveCoachTacticMessage(write, actor, use) | tactics，WorldUpdate | 将指定版本的单条战术加入该教练的战术库 |
| UnarchiveCoachTacticMessage(write, actor, use) | tactics，WorldUpdate | 撤销该来源的收藏，保留原评价和历史 |
| ReviewCoachTacticMessage(write, actor, use, review) | tactics，WorldUpdate | 给本场这条战术追加评价版本，允许修订，保留旧记录 |
| GetCoachTacticsMessage(at, teamId, coachId, page) | tactics，ArchivePage | 返回归档来源、原条目及该次使用的可选评价，供下次复制 |
| GetMatchTacticReviewsMessage(at, matchId, teamId) | tactics，Vector[ReviewedTactic] | 按使用引用返回截至 at 的最新评价，含未收藏条目 |

- 比赛自动保存实际采用过的方案。归档是教练赛后主动收藏，评价可以独立提交。未评价与教练判断「无法判断」分开。收藏和评价均校验本场已结束及执教身份，通过 GetMatchTacticUsesMessage 核对来源，在同一时间轴事务记录事实和回执。重复收藏同一来源不产生副本。教练身份从本场执教记录核对，查询按生涯权限限制。
- matches 按开场方案及确认事件构造左闭右开的时段，最后一段截止终场。相同引用再次启用时合并到同一行，保留分段。仅在 pending 出现的版本不列入。只改了其他条目时，界面可按方案 ID 和条目 ID 折叠展示，展开后按实际版本评价。只有汇总比分时标明缺少详赛记录。方案生效不代表触发过条件，更不能从比分推断成败。
- 复用时复制到当前草稿，重新核对球员和阵型位置。跨方案的同名位置必须重新绑定，转会离队的球员不得自动换成同号码新人。旧评价只留在来源记录，新比赛独立评价。
