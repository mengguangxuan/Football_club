# 战术 API 目录｜从类型组合到教练操作

2026-12-25 设计稿 · [设计取舍与验收](tactics-api-design.md) · [保存与预览契约](tactics-api.md) · [比赛契约](match-plan-api.md) · [当前运行说明](grf-directives.md)

**读法**　按「教练要做什么」找到一行，向左看消息签名。编号只供评审引用。例：T04 对应 `PreviewTacticMessage` 和 `POST /api/previewtactic`。同一操作的 Scala 消息、HTTP 路由、TypeScript 调用器合计一次。已完成的消息标为「现」，页面计算标为「页」，其余仍为候选。

| 标记 | 含义 |
| --- | --- |
| 现 | 已实现的消息。T03 已改用 proposal，仍算同一个操作 |
| 页 | 复用现有查询，在页面完成，不计入消息数 |
| 扩 | 有明确使用场景的后续功能 |
| 研 | 需验证独立调用价值或补充数据。若只在父查询中使用，收回为响应字段或私有函数 |

## 参数和返回约定

T01–T71 归 `tactics`。除标「写」的行，均为只读，含 AI 提案。下表省略通用参数与 `Message` 后缀。括号里保留业务输入，箭头右边为**成功值**。单项查询封装多项结果时，用对应服务 `objects/apiTypes/` 下的具名响应。列表按稳定业务键排序，长历史查询使用与 revision、筛选条件绑定的游标。

| 记号 | 具体约定 |
| --- | --- |
| 读、写 | 读加 `at: ReadAt, teamId: TeamId`。写加 `write: WorldWrite, actor: String, teamId: TeamId`，返回 `WorldUpdate`。若 use 已含 teamId 就从 use 取，避免重复字段。actor 由路由提供 |
| v、e | v 为 `TacticVersionRef(tacticId, version)`，e 为 `TacticEntryRef(tacticId, version, entryId)`。二者均在指定生涯和球队内解释。T02 仍传两个平铺字段 |
| draft、proposal、entry | 分别为 `TacticDraft`、`TacticProposal.Create / Revise`、`CoachTactic`。draft 包含 formation、全部 16 个参数和有序 entries |
| rule、limit、target | 分别为 `Rule`、`RunLimit`、`Target`。ruleRef 和 limitRef 为条目 ID 加原数组内从 0 开始的下标，必须连同同一份草稿或版本解释 |
| board | 战术板布置，含 draft 和球员到槽位的试排，允许空位。人选来自本队名单，能力按 at 查询。排人变化不改变规则引用。涉及正式比赛一律走 M01 |
| scene | 教练指定的假设局面，含比分状态、球权与阶段、球区、可选持球人和到球距离。缺失、确认无人持球、争抢分别表达。见[局面判定](tactics-api-design.md#局面判定) |
| use | `MatchTacticUse(matchId, teamId, entry: TacticEntryRef)`，代表一次比赛实际用过的特定版本条目。归档和评价须核实该场身份 |
| page、range | page 为有上限的分页参数，range 为起含止不含的生涯时间范围。比赛内时段使用 MatchClock。分页返回 items、next 和读取时的 at |

## 方案与版本

| 编号 | 阶段 | 消息与返回 | 教练要做什么，如何判定结果 |
| --- | --- | --- | --- |
| T01 | 现 | `GetTeamTactics() → Vector[Tactic]` | 打开方案列表。各 ID 只取 at 可见的最新版，不把列表末项当作本场方案 |
| T02 | 现 | `GetTactic(tacticId, version) → Tactic` | 还原当时的完整方案。错队、超出读取时点或版本不存在均不可见 |
| T03 | 现 | 写 `SaveTactic(proposal) → WorldUpdate` | 新建或修订。一次追加完整版本，事件返回 ID 和版本。提案格式，见[变更说明](tactics-api.md#草稿与版本) |
| T04 | 现 | `PreviewTactic(proposal) → TacticPreview` | 保存前同时看错误、提醒、有效规则和全部来源。校验失败可定位到具体条目，不分配正式版本 |
| T05 | 现 | [`GetTacticHistory(tacticId, limit, beforeVersion?) → TacticHistoryPage`](../../backend/src/main/scala/services/tactics/api/GetTacticHistoryMessage.scala) | 按战术版本倒序查看提交 revision、教练与下一页游标，开局默认方案允许无教练。选中两版后由 T06 展示变化 |
| T06 | 页 | [`compareTactics(from, to, roster)`](../../frontend/src/pages/tactics/functions/compareTactics.ts) | 在版本历史比较阵型、球队参数、条目、倾向和人数上限。改名和重排与合并后的规则变化分开显示 |
| T07 | 扩 | `GetEntryHistory(tacticId, entryId, page) → EntryHistory` | 追溯一条战术何时新增、修改、撤下或重新出现，略过只改其他条目的版本 |
| T08 | 扩 | `RebaseTacticDraft(baseV, draft) → MergePreview` | 他人先保存后找回本地编辑。三方比较基版、本地和最新版本，双改同字段、改删冲突、顺序冲突留给教练选择 |
| T09 | 研 | `FindTacticVersions(criteria, page) → VersionHits` | 找出曾同时给两名指定球员布置某种配合的版本。按同一条目或同一方案分别检索，返回命中引用 |
| T10 | 研 | `GetTacticDependencies(v) → VersionUses` | 决定是否沿用旧版。分列已排训练、待确认安排、比赛实际采用记录，分别读取训练和比赛服务，缺失信息保留未知 |

## 阵型与站位

这里分析战术板基准点。X 沿进攻方向，Y 从左到右，均为 0–100。板上距离只表示相对刻度。实测距离、真实轨迹和 GRF 角色投影另有依据。

| 编号 | 阶段 | 消息与返回 | 教练要做什么，如何判定结果 |
| --- | --- | --- | --- |
| T11 | 扩 | `CheckFormation(formation, baseV?) → FormationCheck` | 导入或摆阵时一次标出人数、门将数、重复槽位、越界和修订时改序的问题。只检查阵型即可工作 |
| T12 | 扩 | `PreviewFormationChange(draft, formation) → FormationImpact` | 拖动或改变位置类别，列出哪些接应者、持球人、限额组的槽位覆盖和基准侧别会改变 |
| T13 | 研 | `AnalyseFormationShape(formation, lines) → ShapeReport` | 比较教练指定的两条或多条线的宽度、纵深、重心和线间距。组员按槽位集合指定，单人宽度为 0 |
| T14 | 研 | `FindIsolatedSlots(formation, radius, minimumNeighbours) → IsolationReport` | 检查哪些外场位置缺少近邻。返回实际邻居与最近的圈外位置，不宣称传球线路畅通 |
| T15 | 研 | `FindFormationOverloads(ours, theirs, zones) → ZoneBalance` | 对照双方已知或教练自摆的阵型，镜像到同方向，逐区列人数差和槽位。禁止读取对方隐藏方案 |
| T16 | 扩 | `MapFormationSlots(from, to, fixedPairs) → SlotMapping` | 复制方案时按用户锁定、门将身份、角色和位置差异找一对一映射候选。并列或无人可替时要求确认 |
| T17 | 研 | `MirrorFlankPlan(draft, slotPairs, entryIds) → MirrorPreview` | 将右路套路移到左路，显式映射执行、持球和限额三类位置引用。个人引用须另选，不按号码猜测 |
| T18 | 研 | `FindShapeBreaks(formation, missingSlots, links) → ShapeBreaks` | 试排少打一人。以教练指定的配合连线为图，报告移除位置后断开的连接、孤立组和剩余路径 |

## 执行者、持球人和替补

| 编号 | 阶段 | 消息与返回 | 教练要做什么，如何判定结果 |
| --- | --- | --- | --- |
| T19 | 扩 | `ResolveTarget(board, target) → TargetResolution` | 点选任意新目标，显示槽位、人选、空位和离队引用。区分个人、具体槽位、位置类别和全队 |
| T20 | 扩 | `CompareTargets(board, left, right) → TargetOverlap` | 查看两组人选的交集、各自独有人以及换位后是否仍按同一身份选人。保留两边的选择依据 |
| T21 | 扩 | `GetPlayerInstructions(board, athleteId) → PlayerBrief` | 向一名球员交代有球、接应、防守任务，以及他作为别人持球条件和限额成员的责任 |
| T22 | 扩 | `GetInstructionCoverage(board) → CoverageReport` | 查整套方案哪些任务找不到人，哪些球员仅被当作持球条件。分开汇总空目标和部分缺位 |
| T23 | 扩 | `GetQualifiedCarriers(board, filter) → CarrierEligibility` | 给接应者挑传球人。按同一人全部能力门槛筛选，返回逐人实际值和不足项 |
| T24 | 扩 | `FindSupportPairs(board, ruleRef) → SupportPairs` | 找出指定接应规则下可搭档的有向人对。排除自己给自己接应，区分无执行者、无持球者和仅有同一人 |
| T25 | 扩 | `PreviewBoardChange(board, assignments) → AssignmentDiff` | 同时换位或试换人，对比个人任务、继承的槽位任务、失去的配合和限额成员。正式换人资格由 M01 审核 |
| T26 | 扩 | `FindTacticalReplacements(board, slotId, requiredRefs) → ReplacementOptions` | 轮换时找能保住指定配合的队内候选人。逐人试排，说明保留、失去和必须重新指定的个人任务 |
| T27 | 研 | `FindFragilePartnerships(board) → DependencyReport` | 逐个假设一名球员缺席，列出会失去全部有效搭档的条目和缺口。空位不自动补人 |
| T28 | 研 | `AssessRecruitFit(board, slotId, candidateIds) → RecruitmentFit` | 比较可见转会候选人的已公开能力与角色门槛。无权查看或未披露能力标为未知，不将候选人登记为队员 |
| T29 | 扩 | `AuditSquadChange(tacticIds, beforeRevision) → RosterImpact` | 冬窗后批量检查当前所选方案，区分离队个人引用、新增达标人选和仍缺人的位置。固定方案内容，仅改变名单读取时点 |

## 指令组合、冲突与名额

| 编号 | 阶段 | 消息与返回 | 教练要做什么，如何判定结果 |
| --- | --- | --- | --- |
| T30 | 现 | `GetTacticCapabilities() → TacticCapabilities` | 动态构建编辑器。返回球权分支、动作、可附条件、数值范围、可限额跑动和能力版本，支持手动与 AI 共用 |
| T31 | 扩 | `CheckCoachTactic(formation, entry) → EntryCheck` | 导入单条套路、还没建完整方案时检查引用和内在矛盾。如只选同一人持球和接应，指出无法同时成立 |
| T32 | 扩 | `ComposeCoachTactics(draft, additions) → CompositionPreview` | 批量加入多条收藏，区分新增、被去重、冲突和限额收紧。入选条目可暂有 ID 碰撞，先报告再决定如何复制 |
| T33 | 扩 | `PreviewEntryRemoval(draft, entryIds) → RemovalImpact` | 撤下几条战术，展示消失的偏好、其他来源仍保留的偏好以及恢复的较宽限额 |
| T34 | 扩 | `TraceDirectiveSources(v, directive) → SourceTrace` | 从已归一化的偏好或上限反查所有原始引用。上限同时标出决定最小值的来源与被压低的来源 |
| T35 | 扩 | `FindRuleOverlaps(board, action) → RuleOverlaps` | 两个不同目标可能选中同一人。列出可同时命中的同动作规则、相交条件和示例人选，区别于保存时的硬冲突 |
| T36 | 研 | `FindRedundantRules(board) → RedundancyReport` | 找出在当前试排下始终被更具体规则覆盖的候选，附覆盖依据。证明不足返回未知，不自动删除 |
| T37 | 扩 | `ExplainRuleConflict(draft, leftRef, rightRef) → ConflictExplanation` | 定位两条相反偏好的共同键、差异字段及可分开的条件。给出一组不会改变其他条目的修订选项 |
| T38 | 扩 | `GetRunConstraints(board, kind) → ConstraintGroups` | 画出指定跑动的重叠限额组、成员、有效上限、来源及未受限人员，标出禁止组 |
| T39 | 扩 | `CheckRunRequests(board, active, proposed) → RunFeasibility` | 已有人跑动时，检查再加入一组指定申请是否违反一人一任务或任一重叠上限，返回违规组和超额人数 |
| T40 | 研 | `FindRunAlternatives(board, active, candidates) → FeasibleRunSets` | 在明确的候选集合中列出不能再加人的合法组合。例：AB、BC 各限一人，可选 AC 或 B。只算名额，不代替 GRF 选路 |
| T41 | 研 | `CheckTacticEquivalence(leftV, rightV, board) → EquivalenceReport` | 判断改写前后能否证明规则等价。区分规范化结果相同、仅当前人选相同、存在反例和未知。排除站位与物理结果的等价承诺 |

## 战术板局面推演

以下输入都是假设，用于解释指令。「局面推演」看规则判定，「战术演练」看 GRF 模拟和同局面对照。两者都不写比赛状态。详见[战术演练接口](tactics-api-design.md#战术演练接口)。

| 编号 | 阶段 | 消息与返回 | 教练要做什么，如何判定结果 |
| --- | --- | --- | --- |
| T42 | 现 | `PreviewBoardSituation(board, scene) → SituationPreview` | 指定 B 费持球，显示谁符合哪些偏好、谁被更具体指令覆盖、谁受零名额限制。切换持球人即可做对照 |
| T43 | 现 | `FindTriggerExample(board, focus?) → TriggerExample` | 为整套配合或指定规则寻找一个可以演示的局面，返回假设条件与生效来源。未找到示例时 scene 为空 |
| T71 | 现 | `PreviewTacticRehearsal(board, scene, setup) → TacticRehearsal` | 用双方站位、持球人、阶段和种子启动 GRF，返回起点规则判定、双方和球的回放帧、决策与停止原因 |
| T44 | 扩 | `CompareSituations(board, before, after) → SituationDiff` | 从甲局面切到乙局面，逐人展示新增、停止符合或更换优先来源的偏好，并列出改变的条件 |
| T45 | 研 | `FindTriggerBoundaries(board, scene, athleteId) → DistanceBands` | 拖动离球距离滑块时，预先找出会实际切换倾向的米数和端点归属。被更高优先级覆盖的界限不展示 |
| T46 | 扩 | `GetScorePlan(board, sceneWithoutScore) → ScorePlan` | 临场前准备领先、持平、落后三套交代。固定其余条件，只列因比分而变的责任和限额可用性 |
| T47 | 研 | `FindCounterexample(board, claim, scope) → ClaimCheck` | 检验「两人不会同时收到前插偏好」等有限命题。返回反例、指定范围内成立或条件不足，不能推断两人实际不会压上 |
| T48 | 研 | `CompareBoardPlans(leftBoard, rightBoard, scenes) → PlanTrials` | 同一批局面下比较两个方案的规则效果，按身份或经确认的槽位映射对齐，报告不可比项 |
| T49 | 扩 | `GetBallSidePlan(board, sceneWithoutBallLane) → LanePlan` | 分别把球放在左、中、右，画出强弱侧接应切换。球或执行槽位处于中路时不推定强弱侧 |
| T50 | 研 | `FindUncoveredSituations(board, requiredActions, scope) → CoverageGaps` | 检查指定局面集合中哪些场景没有人收到要求的偏好，列出最小失败示例。未布置仍允许原生行为 |

## 教练输入与建议

业务接口归 `tactics`，模型调用经共享 `ai`。只有需要理解或生成自然语言的部分调用模型。选择、权限、数值和引用统一由 Scala 检查。

| 编号 | 阶段 | 消息与返回 | 教练要做什么，如何判定结果 |
| --- | --- | --- | --- |
| T51 | 现 | `TranslateCoachTactic(matchId?, formation, lineup?, selected?, instruction) → TranslationResult` | 将一段话分组，逐组返回候选、澄清问题、能力限制或校验失败。按组采纳到草稿，禁止直接写入 |
| T52 | 扩 | `ResolveCoachReferences(formation, lineup?, mentions) → ReferenceCandidates` | 消解「B 费」「右后卫」「他」等指代。保留球员与位置两种含义，重名时给出候选供选择 |
| T53 | 扩 | `ExplainCoachTactic(formation, entry) → CoachExplanation` | 读回结构化战术的含义、换人继承和无法承诺的结果。按规则生成可追溯说明，离线也能用 |
| T54 | 研 | `ProposeTacticRevision(board, entryId, request) → RevisionOptions` | 修改已有条目，如「只在落后时这样打」。列出前后差异、未变字段、删掉的要求，不能改其他条目 |
| T55 | 研 | `SuggestTacticsForSquad(board, objective) → TacticOptions` | 按教练目标和可用人选提出方案，逐项引用符合要求的球员及短板。缺可行搭档时允许空结果 |
| T56 | 研 | `PrepareOpponentPlan(board, opponentId, fixtureIds) → OpponentOptions` | 只依据可见且已结束的比赛报告提出针对性布置。引用场次与指标，不能假设知道对方下场首发 |
| T57 | 研 | `DraftTacticDebrief(use, question) → DebriefDraft` | 按该条目生效时段、可查事实和证据缺口拟赛后总结。教练自行评价，缺证据不得推测成功率 |

## 条目复用、收藏与复盘

| 编号 | 阶段 | 消息与返回 | 教练要做什么，如何判定结果 |
| --- | --- | --- | --- |
| T58 | 扩 | 写 `ArchiveCoachTactic(use) → WorldUpdate` | 从已结束的比赛收藏确实使用过的条目，固定来源版本。同一教练、同一来源只保留一个有效收藏 |
| T59 | 扩 | 写 `UnarchiveCoachTactic(use) → WorldUpdate` | 取消收藏。撤销关联，保留比赛、旧版本和评价，旧 revision 仍能看到当时的收藏 |
| T60 | 扩 | `GetCoachTactics(coachId, page) → ArchivePage` | 浏览授权教练的收藏夹。返回来源场次、原条目和该次评价。教练由任职关系校验 |
| T61 | 扩 | `SearchCoachTactics(query, page) → ArchiveHits` | 按意图文本、执行对象、行为组合、比赛区间和评价筛选库，返回匹配字段与原始引用 |
| T62 | 扩 | `PreviewTacticReuse(e, destination, bindings) → ReusePreview` | 将历史条目复制进新草稿，重新绑定人和槽位，给出未解决引用、冲突和新条目候选。未收藏也可从可读历史复制 |
| T63 | 研 | `FindCompatibleTactics(board, requiredRoles, page) → CompatibleEntries` | 从库中筛出当前人选可执行、且能与当前草稿合并的条目。列出因无人匹配或冲突而排除的依据 |
| T64 | 研 | `FindSimilarTactics(entry, page) → SimilarEntries` | 收藏前找同一套路的变体。按规范化规则、人数限制和对象身份比较，区分仅同名与内容相同 |
| T65 | 扩 | 写 `ReviewCoachTactic(use, review) → WorldUpdate` | 追加或修订本场评价，允许独立于收藏提交。已评价为「无法判断」与未评价分开 |
| T66 | 扩 | `GetMatchTacticReviews(matchId) → Vector[ReviewedTactic]` | 复盘一场比赛，取每个已评价条目的最新可见评价，包含未收藏项 |
| T67 | 研 | `GetTacticReviewHistory(use, page) → ReviewHistory` | 追溯同一次使用的历次评价、作者和修改时间，不把修改次数当作使用次数 |
| T68 | 扩 | `GetEntryTrackRecord(tacticId, entryId, range) → EntryRecord` | 纵向看同一条目历次真实使用、时段和评价。按实际版本分组，跨方案复制后独立统计 |
| T69 | 研 | `GetUnreviewedTactics(range, page) → ReviewQueue` | 查找教练赛后遗漏的条目。比赛实际使用集合减去已评价集合，排除仅待执行的方案 |
| T70 | 研 | `CompareTacticReviews(leftE, rightE, range) → ReviewComparison` | 比较两种打法的主观评价分布、样本数与未评价量。同场两版分别列出，不能解释为胜率或因果效果 |

## 服务内部与跨服务

`tactics` 另有两条已实现的内部消息。[InitializeTacticsMessage](../../backend/src/main/scala/services/tactics/api/InitializeTacticsMessage.scala) 建表，[PrepareTacticsMessage](../../backend/src/main/scala/services/tactics/api/PrepareTacticsMessage.scala) 在开局事务按球队产生默认方案。它们不注册前端路由。

下表单列其他服务的能力，按各服务的公开消息调用，不能计入 tactics 消息数。M01、M02 带 at、matchId、teamId。M03 以球队与版本跨场查询，M04–M06 带 at 并用 use 指定比赛与球队。M07 带 at 和 teamId。L 行带 at 和 teamId。

| 编号 | 阶段 | 所属服务与消息 | 结果和数据来源 |
| --- | --- | --- | --- |
| M01 | 现 | matches · `PreviewMatchPlan(selection) → MatchPlanPreview` | 用已保存版本和本场候选名单，按本场资格、冻结能力、红牌与空位逐条分配。见[本场预览](match-plan-api.md) |
| M02 | 扩 | matches · `GetMatchTacticUses() → MatchTacticUses` | 返回已确认条目、左闭右开生效时段及记录可用性。仅有比分时返回不可用 |
| M03 | 现 | matches · [`FindMatchPlanUses(at, teamId, versions, from?, until?) → Vector[MatchPlanUse]`](match-plan-api.md#findmatchplanusesmessage) | 批量反查精确版本的生效区间、赛前报名和待确认调整。保留无条目战术，简赛标为缺少详情 |
| M04 | 研 | matches · `GetDirectiveDecisions(use, interval, page) → DecisionPage` | 定位特定规则受理、落选或调整评分的依据。需新增可持久化的决策证据和来源映射 |
| M05 | 研 | matches · `GetTacticExecutionStats(use) → ExecutionStats` | 按动作列可观察分母、启动任务与完成数、缺失区间，必须先有可去重的任务标识和采集范围 |
| M06 | 扩 | matches · `GetTacticEventWindow(use, interval, kinds) → EventWindow` | 截取生效时段内真实传球等事件，附回放可用性。时段内发生与由指令引起分开显示 |
| M07 | 研 | matches · `PreviewEngineFormation(formation) → EngineShape` | 复用本服务 GRF 适配器展示角色、参考点和通道。区分战术板坐标、引擎目标和实际坐标 |
| L01 | 扩 | training · `FindTacticSessions(versions, range?) → TacticSessions` | 按版本批量反查排期、完成状态、参与者和训练位置，供 T10 读取 |
| L02 | 研 | training · `PreviewTacticalExercise(v, exercise, slots, participants) → ExercisePreview` | 报告训练项目、位置与人选是否可用，显式列出无对应专项的战术行为 |
| L03 | 研 | training · `GetTacticPracticeCoverage(v, range) → PracticeCoverage` | 按完成记录列出谁参加了哪些课、覆盖哪些位置；无具体人位配对数据时不得推断配对或熟练度 |

**已有调用继续复用。** 比赛用 [StartMatch、ChangeMatchPlan、AdvanceMatch、GetMatch、GetMatchReport、GetMatchPlayback](../../backend/src/main/scala/services/matches/routes/MatchRoutes.scala)。训练用 [ScheduleTraining](../../backend/src/main/scala/services/training/api/ScheduleTrainingMessage.scala) 与 [GetTrainingSessions](../../backend/src/main/scala/services/training/api/GetTrainingSessionsMessage.scala)。球员资料与阵容用 [GetAthletes](../../backend/src/main/scala/services/athlete/api/GetAthletesMessage.scala) 与 [GetRegisteredSquad](../../backend/src/main/scala/services/squad/api/GetRegisteredSquadMessage.scala)。共用 [GenerateStructuredMessage](../../backend/src/main/scala/services/ai/api/GenerateStructuredMessage.scala) 生成结构化建议。以上均不增加本目录的新操作数。
