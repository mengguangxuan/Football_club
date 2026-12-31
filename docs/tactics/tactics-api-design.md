# 战术 API 设计｜从教练的一句话到本场安排

2026-12-25 首期已实现　·　[逐项消息目录](tactics-api-catalog.md)　·　[已实现的战术和 GRF 能力](grf-directives.md)　·　[课程演示分镜](../overview/demo-3min.md)

**首期要让教练在开赛前看懂一个选择的后果。** 选中 B 费和库尼亚，说「B 费多尝试直塞，他拿球时让库尼亚打身后」。教练能检查两条指令，把假设持球人换成另一人，看哪条还成立。再把库尼亚换下，确认指令是否有人继承。整个演示不必等待比赛恰好出现反击。

[直塞打身后](grf-directives.md)可通过自然语言布置、保存和应用。[战术助教](../../frontend/src/pages/tactics/components/CoachingDesk.tsx)已接入下文五个首期接口。已保存的双人配合按普通条目显示，通用编辑与赛后证据查询留待后续。报告可直接参考[数据通路与对照演示](natural-language-to-match.md)。

## 接口规模怎么算

以本地提交 `c53d3c3` 为基线。[领域目录](../../backend/src/main/scala/services/tactics/objects)有 16 个 case class、11 个 enum、4 个 opaque type，共 31 个顶层领域类型。`TacticDecoding` 是解码辅助对象。9 个行为是枚举取值，单个目标能选择多人，不能把行为个数、组合数、文件数直接算作接口数。

| 统计范围 | 原有 | 已增加 | 后续扩展 | 研究候选 | 全部保留时 |
| --- | ---: | ---: | ---: | ---: | ---: |
| tactics 前端操作 T01–T71 | 3 | 6 | 37 | 25 | 71 |
| tactics 内部初始化与开局 | 2 | 0 | 0 | 0 | 2 |
| matches 新增部分 M01–M07 | 0 | 1 | 3 | 3 | 7 |
| training 新增部分 L01–L03 | 0 | 0 | 1 | 2 | 3 |

课堂上提出的 2–3 倍先按**同一服务的独立对外业务消息数 ÷ 领域类型数**做规划。课堂要求的统计范围尚未在本地课程规范中找到明文。按当前 31 个类型，参考区间为 62–93。上表为首期规划。2026-12-31 接入 T05 后，tactics 有 10 条对外消息、2 条内部消息。T06 复用两份战术在[页面比较](../frontend/frontend.md#战术版本历史)，不计入 API 数。

- 首期目录列出 71 个面向用户的操作，当时已实现 9 个。按现有 31 个类型约 2.29 倍。若再引入版本引用、条目引用、教练评价和评价结论四个领域类型，则 71 ÷ 35 ≈ 2.03。实际应按实现后重新统计，跨服务的 10 项、路由、DTO、客户端封装和私有函数都不补进此分子。
- 若课程统计所有传输类型或整个项目，应另列分母和范围。后续新增事实也可能要求新类型。不能把规划数量当作验收结果。
- 每个独立消息都要能说明调用方、单独问它的理由、数据权限和可观察结果。研究项可合并或撤销。合并前端一次请求里同时需要的结果，例如 T13 一次返回阵型宽度、纵深、线距和重心。

### 上次列的 76 项怎样处理

上次的清单混合了教练操作、服务接口和本地计算。下面按八类重新审查，保留可以独立调用的关系，合并共用相同事实的查询。新增的候选来自换人、冬窗、局面对照、版本冲突和赛后复用。

| 原分类 | 新的落点 | 例子 |
| --- | --- | --- |
| 阵型 10 项 | T11–T18、M07 | 打开方案已有完整槽位，点选和读坐标留在前端。阵型改变后哪些规则换人由 T12 分析 |
| 目标 8 项 | T19–T29、M01 | 战术板可以试排，正式报名要另查本场资格 |
| 行为与条件 10 项 | T30–T31、T42–T50 | 用同一份能力表生成编辑选项，局面判定覆盖三个分支，避免按每种动作新建端点 |
| 规则与限制 10 项 | T04、T32–T41 | 重复、冲突、限额一起预览。单独解释某对规则或撤下条目的后果可独立查询 |
| 条目管理 11 项 | T51–T54、T58–T70 | 增删、改名、撤销保留在本地草稿。收藏和评价跨场次保留，分别写入 |
| 方案管理 11 项 | T01–T10 | 新建、修改、复制和恢复同走一次保存。旧比赛始终保留原引用 |
| Codex 7 项 | T51–T57、T37 | 不确定语言交给模型。冲突解释、身份解析和规则读回优先用可核对的结构化结果 |
| 执行与复盘 9 项 | M01–M06、已有比赛接口、T65–T70 | 区分已采用、已有触发证据、教练主观评价。训练另见 L01–L03 |

## 31 个类型如何参与组合

下表按首次出现分组，每个现有领域类型列一次。相同对象可以参与多种查询，关系随读入的阵型、名单或场景推导。

| 原始类型 | 数量 | 组合后能回答什么 | 相关操作 |
| --- | ---: | --- | --- |
| TacticId、Tactic、TeamInstructions | 3 | 同一方案两版是否只改了球队参数，旧比赛引用哪一版 | T01–T10、M03 |
| Formation、FormationSlot、FormationPoint、FormationPositionId | 4 | 移动位置和更换位置类别分别影响哪些任务 | T11–T18、M07 |
| Target、CarrierFilter | 2 | 谁跑、谁持球、两者能否是不同的人 | T19–T29、M01 |
| Instruction、BallAction、SupportAction、RunKind、DefenceAction | 5 | 有球、接应、防守各允许什么动作，哪些动作可限人数 | T30、T31、T38 |
| AttackPhase、DefencePhase、ScoreState | 3 | 同一比分下攻守易主，哪条指令仍适用 | T42–T50 |
| SupportWhen、DefenceWhen、OffBallFilter、RelativeSide、Metres | 5 | 谁看距离、何时看强弱侧、何时允许检查队友 | T23、T35、T42、T45、T49 |
| Rule、Tendency、RuleRef | 3 | 同一动作收到多条要求时，哪条生效、由谁提出 | T04、T34–T37、T42 |
| RunLimit、PlayerCount、LimitRef | 3 | 两组人有交集时还能派谁前插 | T33、T38–T40 |
| CoachTactic、CoachTacticId、TacticalDirectives | 3 | 一条原话如何产生多条规则，两条原话如何共用一项偏好 | T04、T32–T34、T51–T70 |

**引用如何定位**

1. 球员 ID 跟本人，具体位置 ID 跟占位者，位置类别跟阵型对位置的定义。不能按球员擅长位置或名字自动继承。
2. `CoachTacticId` 在同一方案内标识一条教练意图。修改保留 ID，复制生成新 ID，删除后不得把旧 ID 分配给另一条无关意图。跨方案复用需重新核对槽位。
3. `RuleRef(entryId, index)` 和 `LimitRef(entryId, index)` 的下标都从零开始。引用要带所在草稿或确切版本。不能将 GRF 合并后的编号当作原始下标。
4. `ReadAt.revision` 选择生涯快照，`Tactic.version` 固定方案内容，`MatchClock(matchTimeMs, sequence)` 决定场内先后。三者独立。AI 结果另与发起时的本地草稿绑定。

## 首期的五个新增接口

[原有三条路由](../../backend/src/main/scala/services/tactics/routes/TacticRoutes.scala)继续负责读写。首期增加四条战术查询和一条比赛查询。下图中的预览都允许返回编辑，只有教练确认的写入会改变存档。

```mermaid
flowchart TD
  A["T01 / T02 读取方案"] --> B["T30 可用动作与条件"]
  B --> C["手动选人、调整条目"]
  B --> D["T51 自然语言提案"]
  D -->|澄清或不支持| C
  D -->|教练采纳| E["T04 检查整套草稿"]
  C --> E
  E -->|冲突或缺少引用| C
  E -->|可保存| F["T42 对照假设局面"]
  F -->|修改| C
  F -->|确认保存| G["T03 取得固定版本"]
  G --> H["M01 本场人员预览"]
  H -->|更换人选| H
  H -->|确定安排| I["开场报名或临场提交"]
  I --> J["实际确认事件与回放"]
```

| 接口 | 请求中的关键字段 | 页面拿到什么 | 不能越过的边界 |
| --- | --- | --- | --- |
| T30 `/api/gettacticcapabilities` | worldId、revision?、teamId | 三个分支、动作、可选条件、参数范围、可限额跑动、能力版本 | 描述编辑器可表达的动作。engineVerified 为 false 时未核验安装的 GRF |
| T51 `/api/translatecoachtactic` | 同上，加 formation、lineup?、matchId?、selected?、instruction | 返回 at 和有序 items，每项包含 source 和 translation，见[翻译契约](coach-tactics.md#codex-的职责) | 教练按组采纳。不能改 ID、基版、其他条目、名单或比赛 |
| T04 `/api/previewtactic` | 同上基础读字段，加 proposal | Rejected 返回全部可定位问题，Ready 返回候选、提醒、归一化结果和来源 | 不预占版本，不授予写权限，不要求已经有首发 |
| T42 `/api/previewboardsituation` | 基础读字段，加 board、scene | 逐人逐动作的判定、理由、有效倾向、相关限额、来源 | 假设局面，不推进比赛，不模拟传球成败，不改训练数据 |
| M01 `/api/previewmatchplan` | 基础读字段，加 matchId、selection | 每条执行者、持球人和限额组的合格人选、缺口及能力差距 | 只读已保存版本。可用不等于此刻满足球权或一定执行 |

### 首期请求怎样组合

以下 TypeScript 片段示意首期契约。假设已有 worldId、revision、teamId、matchId、当前方案 current、教练确认的新条目 entry，以及已排好的 lineup。post 在公共调用层添加认证。真实实现沿用每个消息一个调用器。

```ts
const read = { worldId, revision, teamId }
const draft = {
  formation: current.formation,
  instructions: current.instructions,
  entries: [...current.entries, entry],
}
const proposal = {
  Revise: { id: current.id, baseVersion: current.version, draft },
}
const preview = await post('/api/previewtactic', { ...read, proposal })
if ('Rejected' in preview.review) return showProblems(preview.review.Rejected.problems)

// 此处是试排，球员必须确实出现在 assignments 中。
const situation = await post('/api/previewboardsituation', {
  ...read,
  board: { draft, assignments: lineup.starters },
  scene: {
    score: 'Level',
    possession: { Ours: { phase: 'Transition', holder: { Player: { id: 'api-football-1485' } } } },
    ballLane: 'Centre',
    distances: [],
  },
})
if (!(await confirmPlan(preview, situation))) return

const write = { worldId, expectedRevision: preview.at.revision, operationId }
const saved = await post('/api/savetactic', { write, teamId, proposal })
const { tacticId, version } = readTacticSaved(saved.events)
const selection = { tacticId, tacticVersion: version, lineup }
return post('/api/previewmatchplan', {
  ...read, revision: saved.revision, matchId, selection,
})
```

以上读取共用已解析的 revision，不能在多次读取之间悄悄切换到最新生涯。示例新增一条独立 ID 的条目。若在修改已有条目，按 ID 原位替换。保存接口已改用 proposal。

### 规则编辑与判定

T30 以 [Scala 指令定义](../../backend/src/main/scala/services/tactics/objects/directives/Instruction.scala)、[动作枚举](../../backend/src/main/scala/services/tactics/objects/actions)和[引擎可读动作](../../backend/football/third_party/gfootball_engine/src/coach/read.hpp)为核对依据。类型决定允许的组合，界面禁用不适用字段，后端仍须独立解码校验。

| 分支 | 动作 | 支持的附加条件 |
| --- | --- | --- |
| 本人持球 WithBall | Cross、SwitchPlay、Dribble、ThroughBall | AttackPhase |
| 本方接应 Support | Run(Overlap)、Run(DropDeep)、Run(RunInBehind)、StayWide | SupportWhen 包含进攻阶段、本人相对侧和离球距离、可选持球队友及其能力下限 |
| 对方控球 Defend | Press | DefenceWhen 包含防守阶段、本人相对侧和离球距离 |

能力表按分支列出动作、筛选字段，另列可选倾向、可限额跑动以及 16 项球队参数的默认值。参数范围和含义见[后端说明](../backend/scala-backend.md#战术数据)。当前[适配层](../../backend/tools/grf_manager.py)的协议号不足以区分支持七种与九种行为的构建。建议由 matches 在部署检查中核实实际 GRF 构建及其可解析动作集，T30 以已验证的构建清单与 Scala 支持范围取交集。未确认时仍可查看已有内容，显示执行能力待核实，不把规则当成已支持。

所有行都可限定比分和倾向。CarrierFilter 的门槛必须由同一名实际持球人全部满足。传输格式使用 `minimums: [[属性, 数值], …]`，拒绝重复属性。只有三种 Run 可以设 0–11 的共享名额，0 禁止相应命名任务。`Rarely` 仍保留机会。

T04 和 T03 共享一条校验路径。先解码，再检查球队、基版、阵型、条目和引用，最后合并。保持 [TacticalDirectives.from](../../backend/src/main/scala/services/tactics/objects/directives/TacticalDirectives.scala) 的语义并补充结构化诊断。归一化后最多 128 条偏好、64 条限制。草稿内同一个 ID 出现两次时，先按原数组下标指明重复，不能给歧义引用分配来源。

| 组合 | 结果 | 教练能做什么 |
| --- | --- | --- |
| 两条原话生成同一条 Rule | 只执行一次，保留两个 RuleRef | 删除其中一条仍有效 |
| 同目标、完整指令、比分相同，倾向不同 | 阻止保存，返回冲突双方 | 修改目标、条件或倾向 |
| 全队减少直塞，B 费个人多直塞 | 允许保存。两条同时命中时个人优先 | 在 T42 切换持球人观察覆盖 |
| 同组同类上限 1 与 0 | 有效值 0，两个 LimitRef 均可追溯 | 撤下 0 后恢复 1 |
| AB 和 BC 各限一人 | 分别满足两组。B 占两个组的名额 | 只看人数时允许 A 和 C 同时申请 |
| 规则只命中已离队球员 | 已知球员离队给提醒，保留个人引用 | 显式替换或移除，禁止自动换成同号码球员 |

### 局面判定

T42 给教练一个可反复切换的**条件检查器**。首版输入仅为假设，不读取当前比赛轨迹。提供下列传输约束，完整的阵型、目标和规则直接复用现有类型。

```scala
final case class Board(draft: TacticDraft, assignments: Vector[LineupAssignment])
enum PossessionCase:
  case Ours(phase: Option[AttackPhase], holder: OwnHolder)
  case Theirs(phase: Option[DefencePhase], confirmedHolder: Option[Boolean])
  case Disputed
  case Unknown
enum OwnHolder:
  case Player(id: AthleteId)
  case InFlight
  case Unknown
enum BallLane:
  case Left, Centre, Right
final case class Scene(score: Option[ScoreState], possession: PossessionCase,
  ballLane: Option[BallLane], distances: Vector[DistanceToBall])
final case class DistanceToBall(player: AthleteId, metres: Metres)
```

- 缺省可选字段代表未知。输入中位置或球员重复、持球人未在试排中、同一球员多条距离、距离为负或非有限值均拒绝。球员能力从服务端读取。空位没有执行者，门将不接外场个人任务，持球过滤按实际候选资格独立检查。
- 针对每一条原始规则和相关人，先判比分、球权、身份，再判阶段、侧别、距离与持球人。明确矛盾优先于缺少事实。无冲突但缺必要信息返回 Unknown 并列出待补字段。相对侧使用阵型基准槽位的横向三等分与 scene 中的球区，任一处中路均不命中强弱侧。离球距离等于门槛时命中。
- 争抢不启动新指令。本队传球在途允许不要求持球人的接应；要求 B 费持球的接应不能在此时新启动。防守逼抢要求对方有确认的持球者。推演不判断已启动跑动会否继续。
- 已命中规则按同一球员同一动作竞争。个人优先于具体位置，其次位置类别、全队；同级有附加条件且命中的优先，仍相同取较低倾向。同一优先级同一倾向保留来源。未知的高优先级条件可能改变结果时，不断言最终倾向。与 [GRF 求值](../../backend/football/third_party/gfootball_engine/src/coach/evaluate.hpp)使用同组固定局面做对照，只有引擎能作出正式比赛决策。
- 成功值 `SituationPreview(at, evaluations, preferences, constraints, gaps)`。evaluations 按原 RuleRef 和球员列出 Matched、Missed 或 Unknown 及原因，preferences 按球员和动作列有效、被覆盖和待定引用，constraints 列相关 LimitRef、有效值及零名额禁令，gaps 标出缺人和空位。上限大于 0 不能推算剩余名额，真实分配还需当前任务、路线、越位线和空间。

### 战术演练接口

两个认证 POST 都沿用 T42 的 `board` 和生涯读版本，允许完整的未保存草稿。T43 做静态搜索。只有明确运行 T71 才会启动 GRF。两者均不调用模型，不写生涯、训练、赛程或比赛数据。

| 接口 | 输入 | 成功值 |
| --- | --- | --- |
| [T43](../../backend/src/main/scala/services/tactics/api/FindTriggerExampleMessage.scala) `/api/findtriggerexample` | worldId、revision、teamId、board、可选 focus | `{at, scene, matched}`。focus 指向 `{entryId, index}`，条目内从 0 编号。未找到时 scene 为空，引用不存在时拒绝 |
| [T71](../../backend/src/main/scala/services/tactics/api/PreviewTacticRehearsalMessage.scala) `/api/previewtacticrehearsal` | worldId、revision、teamId、board、scene、setup | `{situation, replay}`。前者按实际起点检查草稿，后者包含 GRF 返回的 frames、decisions、outcome |

```ts
const query = { worldId, revision, teamId, board }
const example = await post('/api/findtriggerexample', { ...query, focus: null })
const stage = initialStage(board, example.scene ?? defaultScene(board))
const run = (useDirectives: boolean) => post('/api/previewtacticrehearsal', {
  ...query, scene: stage.scene, setup: setupFor(stage, useDirectives),
})
const current = await run(true)
const baseline = await run(false)
```

**起点。** [摆位函数](../../frontend/src/pages/tactics/functions/staging.ts)将阵型参考和临时坐标分开。board 保留原始阵型、职责、草稿与 11 名首发。[setup](../../backend/src/main/scala/services/tactics/objects/apiTypes/RehearsalSetup.scala) 的 players 和 opponents 各 11 项，均按阵型槽位顺序排列。每项有 `point: {x, y}`，可附带 `velocity: {x, y}`，单位为米每秒。两队坐标统一以我方为准，纵深 x 从我方球门向前，横向 y 从左向右，均在 0–100。指定比分状态与攻防阶段。我方持球时 scene 给出首发 ID，opponentHolder 为空。对方持球时 confirmedHolder 为 true，opponentHolder 为 0–10 的槽位序号。球区和离球距离按持球点与实际站位重算，场地为 110 × 72 米。

**执行。** Scala 固定阵容、战术与能力，按 T42 语义判定起点。比赛服务的内部消息 [SimulateRehearsalMessage](../../backend/src/main/scala/services/matches/api/SimulateRehearsalMessage.scala) 复用正式比赛的指令编译器。在数据库事务外由 [Python](../../backend/tools/grf_rehearsal.py) 创建独立 GRF 实例，关闭统计。返回前再次验证登录与生涯版本。错误时直接提示，不补画轨迹。

**同局面对照。** 前端使用 seed 42。useDirectives 为 false 时清空我方动作指令与跑动上限，仍保留球队参数和能力。陪练使用同样的能力与基础职责，球队参数取默认值，无个人指令。situation 始终解释输入草稿，仅在当前战术模式显示。T43 的 focus 只用于选局面，不能指定 GRF 必须执行哪条规则。

**回放。** [PracticeReplay](../../backend/src/main/scala/services/matches/objects/apiTypes/PracticeReplay.scala) 从 0 毫秒开始，通常每 100 毫秒一帧，最多 8 秒。每帧有双方坐标、球坐标、球高、owner 和 holder。owner 取 0、1、−1，分别为我方、对方、无人持球。holder 为从 0 开始的槽位序号或 −1。前端只在相邻采样间插值。Time、Stoppage、Goal 分别表示到时、死球和进球。decisions 保留我方启动跑动、传球出脚、射门或解围等记录。PassScore 和 PassThreshold 记录评分或阈值的首次变化，不保证球员出脚或传到某人。

**重新摆位。** 暂停后可将双方和当前持球人用于下一轮，移动速度按最近 100 毫秒估计。传球在途时需要重新选人。每轮从新的运动战开始，沿用选定阶段，不恢复上一轮的内部快照。

### 曼联的一次完整调用

下例使用曼联开局中的球员 ID。假设 r40 已读取曼联 v3，两个球员都在本队。教练在战术助教中复核提案。下面是一个 **entries 数组元素**，不单独发送给保存接口。

```json
{
  "id": "pair-1",
  "name": "直塞打身后",
  "instruction": "B 费多尝试直塞，他拿球时库尼亚打身后。",
  "rules": [
    {
      "target": {"Players":{"ids":["api-football-1485"]}},
      "instruction": {"WithBall":{"action":"ThroughBall","phase":null}},
      "tendency": "Often", "score": null
    },
    {
      "target": {"Players":{"ids":["api-football-1165"]}},
      "instruction": {"Support":{
        "action":{"Run":{"kind":"RunInBehind"}},
        "when":{"phase":null,"self":{"side":null,"within":null},
          "carrier":{"who":{"Players":{"ids":["api-football-1485"]}},"minimums":[]}}
      }},
      "tendency": "Often", "score": null
    }
  ],
  "runLimits": []
}
```

1. T51 返回候选后，由编辑器确定 ID 并保留原话。若原话要求「只准把球传给库尼亚」，应返回 Unsupported。ThroughBall 不能锁定接球人。若要求只在转换时触发，两个分支都要限定进攻转换，不能只改前插。
2. 保留 v3 的阵型、参数和其他条目，加入上述条目。T04 提交 `Revise(id, 3, draft)`。假设没有其他同类偏好，Ready 会列出两条有效规则，分别来自 `pair-1[0]` 和 `pair-1[1]`。
3. 在 T42 摆好两人，选「本方持球 → B 费」，再切换成另一名在场队友。第一种局面两条都命中，后一种两条都不命中。给库尼亚加一条 RunInBehind 上限 0，第一种局面的前插条件仍命中，但禁止新任务。撤掉限制再保存。
4. T03 用 `expectedRevision=40` 和新操作 ID 提交经确认的同一提案。以实际回执的 revision 和 TacticSaved 为准。假设得到 r41、v4，M01 传 r41、本场 ID、`MatchSelection(id, 4, lineup)`。若库尼亚是替补，预览给出 Substitute，B 费仍可直塞。把执行目标改成具体中锋槽位后，预览应显示该槽位的当前球员。
5. 报名或提交临场变更使用独立操作 ID。比赛写入失败时 v4 仍已保存。已开球时须区分 pending 和实际确认的版本。赛后只能据实际事件说「这个时段 B 费向库尼亚传了几次」，归因需另有决策证据。

## 服务边界与数据来源

| 事实或决定 | 负责服务 | 需要的协作 |
| --- | --- | --- |
| 条目原文、规则、阵型、参数、版本 | tactics | 用同一连接调用 squad 的 GetRegisteredCoach 和 GetRegisteredSquad、athlete 的 GetAthletes。每个读取时点批量取一次 |
| 自然语言候选 | tactics 发起，ai 执行 | 提供最小上下文和封闭结构，用 GenerateStructuredMessage，结果还要通过同一套 Scala 领域校验 |
| 资格、冻结能力、换人、事件和生效区间 | matches | 通过 GetTactic 精确读取版本。M01 和实际报名共用名单检查。T58 和 T65 通过 M02 核对来源与历史教练 |
| 跑动筛选、寻路、最终传射决定 | GRF 经 matches 调用 | 现有 Python 适配层传输双方配置、状态和回执。战术服务不直接调用引擎，也不写正式比赛数据 |
| 训练参与和完成记录 | training | 训练继续引用已保存版本、槽位和参与者。现有专项只有 BuildUp、Overlap、CoverTransition，直塞打身后尚无专属训练 |
| 收藏和主观评价 | tactics | 按生涯、教练和 use 追加有 revision 的收藏变更与评价。取消收藏保留评价。旧时点只读当时已生效的变更 |

**存什么。** 沿用 [tactic_versions](../../backend/src/main/scala/services/tactics/tables/TacticTable/TacticTable.scala) 保存完整方案和提交来源。草稿留在编辑器，预览、交集、冲突、可用人选和合并结果按需计算。战术库阶段新增收藏变更和评价历史，由各自表目录维护。版本差异从原始版本计算。跨服务的组合查询依次调用公开消息，不跨库联表，不通过 HTTP 回调自己。M03 只读取比赛已有的方案快照和事件，L01 只读取课程引用，避免 T10 反向递归。

**证据有多强。** M02 和 M06 可以先利用现有详细比赛记录。按开场方案和实际确认事件构造左闭右开区间，再与球员实际在场时间求交。时钟相同用 sequence 定序。多次启用同一版本要保留中间断点，合并条目统计时同一事件只能计一次。待执行、仅有比分、没有录像、记录被截断、确实没有发生是五种不同情况。

M04 和 M05 暂缓。[当前 trace](grf-directives.md#诊断与测试)有容量上限，不进正式存档。要回答「几次直塞由这条指令促成」，至少还需要比赛和球队、实际方案版本、编译后的规则到原始引用的映射、决策或任务 ID、物理步和比赛时钟、候选接球人、触球关联、记录覆盖区间。每帧加分不能累加成多次传球。即使能关联决策和触球，也只能说明当时采用过这条偏好，无法证明没有它就不会传。

## 接口实施约定

- 每项公开操作一个 Scala 消息文件和同名 TypeScript 调用器，按 [APIRoute](../../backend/src/main/scala/services/system/api/APIRoute.scala) 推导 POST 路径。领域枚举和分支两端一一对应。内部消息不注册 HTTP。每个组合请求一次加载所需事实，集合扫描和归一化在服务内复用，避免逐人逐条查库。
- 普通读取提交 worldId 和可选 revision，由服务端解析 ReadAt。鉴权核对生涯、球队、教练任期和数据可见性。前端无权提供可信 actor、时间、球员能力或正式事件。无效输入 400，未登录 401，越权 403，未知或不可见版本 404，时序冲突 409。能在草稿中修正的业务问题由 T04 返回 200 Rejected。
- T51 通过 [DeferredRoute.read](../../backend/src/main/scala/services/system/api/DeferredRoute.scala) 分阶段执行只读调用。先鉴权、解析 revision、读取必要事实并释放连接，再调用 AI，最后重新核对身份与请求版本。原始读取版本随响应返回。校验失败或模型报告不支持时最多复核一次。未通过的分组不能加入草稿，已通过的独立项仍可采纳。前端将结果与发起时的生涯版本、阵型、名单和输入绑定。翻译不占用 revision。
- T03 的 Create、Revise 使用[同一提案格式](tactics-api.md#草稿与版本)。前端和后端已同步替换旧 tactic 参数并更新测试，保留历史方案的读取语义。提交走 [TimelineWrite](../../backend/src/main/scala/services/timeline/api/TimelineWrite.scala)，检查 expectedRevision、执教权、基版与内容。同一操作 ID 原样重试返回旧回执，改内容返回 409。事务中版本、事件、回执一起提交或回滚。
- 全量预览可跳过，写入必须重做校验。T04 可对无名单方案运行，T42 只接受合法的试排与完整的规则结构。M01 读已保存版本，不能接受草稿顶替。线上不依赖 T42 的输出执行正式比赛。
- T40 和 T43–T50 等组合查询只接受有界集合，先按当前试排限定最多 11 名在场者，候选与场景设显式上限。搜索超过预算返回未完成和已检查范围，不能声称找不到反例。T47 首版只允许有限断言，如「两条指定规则不能同时命中」，禁止执行用户公式。

## 实施顺序和验收

| 顺序 | 交付物 | 最小验收 |
| --- | --- | --- |
| 1　能力和预览 | T30、T04 与 T03 改版 | 9 种行为逐一编解码。把 Press 放到 WithBall、给 StayWide 限人数、同目标相反倾向、同组不同上限，分别得到明确结果 |
| 2　试排和比赛 | T42、M01 | 同一草稿切换持球人，观察两条规则变化。个人指令与位置指令换人后表现不同。反复预览前后 revision、比赛时钟、待执行调整不变 |
| 3　教练输入 | T51 生成候选，教练确认后加入草稿 | 实测「他」有歧义、「只传给库尼亚」不可表达、模型超时、返回时草稿已改。失败不覆盖原条目，仍可调整阵型 |
| 4　使用证据 | M02、M03、M06，T58–T60、T65–T66 | 仅 pending 的版本不能收藏。同一条目两次生效分段展示。删录像后仍能读取正式事实。未评价与无法判断可区分 |
| 5　依实际需求扩展 | [目录](tactics-api-catalog.md)中其余扩展和研究项 | 每加一个消息先给出调用方和独立验收例。只有父查询使用的结果放回父查询。新增类型及接口分服务重新计数 |

**三分钟演示可以直接复用两套情景。** 沿用[现有分镜](../overview/demo-3min.md)时，选右边锋持球、右后卫槽位套上，用换人前后的高亮展示继承。若选择直塞打身后，则用上面的曼联组合做正反对照。两套都能在 T42 完成原理展示。正式比赛和赛后只展示真实发生的片段。
