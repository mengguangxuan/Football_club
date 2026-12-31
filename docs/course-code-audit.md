# 课程代码审计｜足球世界的类型与操作

审计日期 2026-12-27 · 主仓库 [27e6421](https://github.com/mengguangxuan/Football_club/tree/27e6421) · GRF 子模块 [a5670d4](https://github.com/mengguangxuan/football/tree/a5670d4e2970cc70cb619da7309297c1c4848978)。初审覆盖 Scala 和 TypeScript，复审沿比赛、训练和更衣室的实际调用链补查了 Python、C++ 和前端展示。

## 结论与优先级

**先处理能从课程原文直接定位的代码偏差。新增业务操作优先考虑战术版本历史和差异。** 现有模型能表达球员能力、关系方向、训练计划和比赛结果。复审撤回了初稿中把单场传球报告和训练体能查询列为 P0 整改的建议。

| 复查对象 | 源码能证明什么 | 审计判断 |
| --- | --- | --- |
| 球员 | 22 项能力传入 GRF。个人习惯和教练下达的指令各有单独的类型 | 能力传输已接通。场上直接读取情况需按引擎版本说明，个人习惯接入属于后续功能 |
| 更衣室 | 10 类关系均能编码、查询和展示，当前规则会主动生成其中 4 类 | 另外 6 类缺少自动形成的路径。保留表达能力，按玩法需求补规则 |
| 比赛 | C++ 产生报告，Scala 核对正式结果并保存，前端读取和分析 | 保留 JSON 统计明细。当前单场展示不需要再建 Scala 传球模型或查询接口 |
| 训练 | 已按课记录并展示体能变化，可区分计划名单和有结算记录的球员 | 相同体能消耗本身没有违反规范。专项熟练度属于新业务需求 |

| 优先级 | 建议处理的工作 | 验收方式 |
| --- | --- | --- |
| P0 · 书面规范 | 无请求消息、两个 AI 消息签名、SQL 封装与排列 | 对照第 20、21、26、36、38 条，验证路由和解码行为，保留外部 AI 调用不占数据库事务的边界 |
| P1 · 操作设计 | 先支持按球队与生涯版本列出战术历史，再复用版本读取做差异分析 | 分清改名、重排、规则变化及真正应用到比赛的时刻。只需页面计算的差异可留在前端 |
| P1 · 代码和说明 | 核实 8 个未找到前端直接构造点的调用器，核对能力标签与当前 GRF 分支 | 逐项给出使用者或保留依据。能力说明区分场上直接读取、条件筛选和场外用途 |
| P2 · 玩法扩展 | 个人习惯、关系演变、合练熟练度、指定接球人及战术执行归因 | 先写出应产生不同结果的两个局面，再确认需要记录哪些事实并设计操作与测试 |

### 这次怎样理解课程要求

老师的思路可以用三个问题检验。**能否用少量事实描述世界？同一事实能回答多少不同的问题？改变一个事实，哪些操作的结果理应改变？** 一个操作可以组合多个类型，一个类型也可以经由其他服务产生价值。每个字段一个查询、每个枚举分支一个接口，会让接口数量上升，却无法检验模型。

复审按职责追踪每个问题。计算、条件判断、持久化、展示和玩家据此做决定都可能是类型的用途。只有需要系统自动改变后续状态时，才追问具体的触发条件、写入方和事后证据。第 1 节的数字只衡量 Scala 消息和文件结构，无法衡量 C++ 的模拟操作与前端的派生查询。

三种依据分开使用。

- **书面规定**来自课程工作区 `../samples/samples/rules.txt`，共 62 个编号，末尾另有 Deferred 提示。第 33、49 条明确允许后端内部消息没有浏览器调用器。全文未找到 API 倍数门槛。
- **课堂设计思想**由本次讨论补充。此前[战术 API 设计稿](tactics/tactics-api-design.md#接口规模怎么算)记录了 2～3 倍的参考值，分子、分母和是否分服务评分尚无书面口径。下文给出不同算法的结果，便于复查。
- **仓库约定**见 [AGENTS.md](../AGENTS.md)。例如课程允许跨服务使用公开表方法，项目要求跨服务通过消息。另有组件尽量不超过 100 行的项目偏好。这些要求单列。

## 1. 各服务有多少类型和操作

按[生产源码](../backend/src/main/scala/services)的顶层声明统计。`D` 是 `objects/` 下排除 `apiTypes/` 的类型数，`DTO` 是 `apiTypes/` 内的类型数。`M` 是独立的 `*Message.scala` 文件数。内部消息包含初始化，公开消息按路由注册统计。“使用”列表示在 `frontend/src` 的调用器目录外找到直接 `new XxxApi(`，不表示已实际执行。

| 服务 | D | DTO | M | 内部 | 其中初始化 | 公开 | 前端文件 | 使用 | 公开/D | M/D |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| accounts 账号 | 5 | 2 | 8 | 2 | 1 | 6 | 6 | 6 | 1.20 | 1.60 |
| ai 模型调用 | 4 | 0 | 2 | 2 | 0 | 0 | 0 | 0 | 0.00 | 0.50 |
| athlete 球员 | 11 | 1 | 11 | 10 | 1 | 1 | 1 | 1 | 0.09 | 1.00 |
| career 生涯 | 6 | 2 | 9 | 7 | 1 | 2 | 2 | 1 | 0.33 | 1.50 |
| competition 赛事 | 4 | 0 | 8 | 4 | 1 | 4 | 4 | 2 | 1.00 | 2.00 |
| dressingroom 更衣室 | 11 | 0 | 8 | 4 | 1 | 4 | 4 | 4 | 0.36 | 0.73 |
| finance 财务 | 5 | 1 | 5 | 2 | 1 | 3 | 3 | 3 | 0.60 | 1.00 |
| matches 比赛 | 28 | 14 | 22 | 11 | 1 | 11 | 11 | 9 | 0.39 | 0.79 |
| squad 球队 | 10 | 2 | 14 | 8 | 2 | 6 | 6 | 5 | 0.60 | 1.40 |
| tactics 战术 | 31 | 28 | 11 | 2 | 1 | 9 | 9 | 8 | 0.29 | 0.35 |
| timeline 版本与日历 | 4 | 2 | 10 | 6 | 1 | 4 | 4 | 3 | 1.00 | 2.50 |
| training 训练 | 7 | 0 | 5 | 3 | 1 | 2 | 2 | 2 | 0.29 | 0.71 |
| **合计** | **126** | **52** | **113** | **61** | **12** | **52** | **52** | **44** | **0.41** | **0.90** |

**统计边界会显著改变结论。**

- D 包含 73 个 `final case class`、43 个 `enum`、5 个 `opaque type`，另计 `HalfTime`、`FullTime`、`TimelineFact`、`Operation` 和 `WriteStep`。只计前三类得 121 个。排除伴生对象、枚举成员、嵌套定义、解码辅助对象、`system` 和前端镜像。`objects/` 也包含错误、凭据和事务协议类型，因此 126 是可复算的目录口径，不能直接等同于 126 个足球概念。
- 113 个消息文件中，99 个是 `final case class`，14 个是 `case object`。其中两个 AI 消息用 `plan()`，严格按实现或继承 `APIMessage` 的消息计为 111。剔除 12 个 `Initialize*` 及两个 AI 消息得 99，比例约 **0.79**，仍含导入、版本预留等基础操作。前端、路由和后端实现不重复计数。
- 固定 D 为 126，假设机械采用 2～3 倍，全项目对应 252～378 项。按公开消息还差 200～326 项，按所有消息文件还差 139～265 项。**这两组差值只说明对口径的敏感性，不作为待开发清单。** 例如 `timeline` 有 2.50 倍，很大一部分来自操作登记、保留版本、完成回执等事务步骤。
- `tactics` 有 31 个类型，按公开口径为 9/31。原[候选目录](tactics/tactics-api-catalog.md)的 71 项包含当时已实现的 9 项、37 项扩展、25 项研究候选。不能把候选计入实绩。引入新类型后要重算，不能预先认定 71 项都值得做。

## 2. 用足球问题审查类型

### 2.1 球员只有一个公开 API，是否意味着设计过度？

[GetAthletesMessage](../backend/src/main/scala/services/athlete/api/GetAthletesMessage.scala) 批量读取同一版本的球员。除定义文件外，14 个 Scala 生产文件直接构造它，覆盖本服务及更衣室、财务、比赛、球队、战术、训练六个其他服务。一个 HTTP 入口背后至少有以下几条不同的业务路径。

| 同一类事实 | 可以执行的操作 | 能区分的情况 |
| --- | --- | --- |
| `AthleteCondition.unavailableUntil` | [读报名名单](../backend/src/main/scala/services/squad/api/GetRegisteredSquadMessage.scala) → `GetAvailableAthletes` → `FilterAvailableAthletes` | 仍在球队但暂不可出场，恰好达到可用时刻 |
| `AthleteAttributes`、`Attribute`、`Rating` | [持球人能力阈值](../backend/src/main/scala/services/tactics/objects/conditions/CarrierFilter.scala)与[比赛报名预览](../backend/src/main/scala/services/matches/utils/PlanAssignments.scala) | 同一球员同时满足多项要求，或仅有一项低于阈值 |
| `PlayingTime`、`AthleteCondition` | [计算疲劳](../backend/src/main/scala/services/athlete/api/CalculateMatchFatigueMessage.scala) → [确认只结算一次](../backend/src/main/scala/services/athlete/api/ApplyMatchFatigueMessage.scala) | 没上场与最后一刻上场可通过 `None` 和 `Some(0)` 区分。当前扣减按首发和替补区分，未按分钟连续变化 |
| `TrainingEffect`、`AthleteCondition` | [应用训练结果](../backend/src/main/scala/services/athlete/api/ApplyTrainingEffectsMessage.scala) | 训练前体能不匹配、同一人重复出现或新体能越界时拒绝 |

**球员能力、个人习惯和教练指令应分别审查。**

1. **能力。** [Scala 组装请求](../backend/src/main/scala/services/matches/utils/grf/GrfRequestBuilder.scala#L21)按开场球员 ID 固定能力并按报名顺序发送。[Python](../backend/tools/grf_manager.py#L56)将两队 `squad` 交给 [C++ SetSquads](https://github.com/mengguangxuan/football/blob/a5670d4e2970cc70cb619da7309297c1c4848978/third_party/gfootball_engine/src/manager_bindings.hpp#L88-L100)，后者逐键校验并写入配置，随后[构造 PlayerData](https://github.com/mengguangxuan/football/blob/a5670d4e2970cc70cb619da7309297c1c4848978/third_party/gfootball_engine/src/data/playerdata.cpp#L509-L516)。两端 22 个字段名一致。[短传能力](https://github.com/mengguangxuan/football/blob/a5670d4e2970cc70cb619da7309297c1c4848978/third_party/gfootball_engine/src/onthepitch/player/controller/elizacontroller.cpp#L847-L849)参与一脚出球难度计算，该值又用于传球评分。
2. **个人习惯。** [AthleteTrait](../backend/src/main/scala/services/athlete/objects/athlete/AthleteTrait.scala) 的内切、套边、保持位置、前插身后保存在 `AthleteProfile.traits`。[英超开局](../backend/tools/build_premier_league_opening.py#L64)与[市场导入](../backend/src/main/scala/services/athlete/tables/InitialRatingTable/InitialRatingTable.scala#L39)均给出空集合，生日和惯用脚也为空。[正式比赛协议](../backend/src/main/scala/services/matches/utils/grf/protocol/GrfRequest.scala#L30)未携带这组习惯。现有证据无法说明球员会因为 `Overlaps` 自发套边。
3. **教练指令。** [GrfDirectives.compile](../backend/src/main/scala/services/matches/utils/grf/protocol/GrfDirectives.scala#L14)编译战术偏好并绑定报名球员或阵型槽位，单独传入 `directives`。即使球员个人习惯为空，教练仍可布置套边。两者能表达相同动作，但来源和生效条件不同。

**当前 GRF 分支与旧版能力调查有一处差异。** [旧版能力调查](grf/grf-player-attributes.md#L11)记录 19 项参与场上计算。门将改动 [22aa5ea](https://github.com/mengguangxuan/football/commit/22aa5ea66d9d72977ce548d5ac43b8c499629e34) 删除了同时读取视野和防守站位的旧公式，改用感知到的球路预测。当前分支在 `onthepitch` 找到 **17 项**按名称直接调用 `GetStat`。未命中的 5 项是头球、韧性、进攻站位、防守站位、视野。这里统计的是源码读取点，无法据此量化比赛表现。

这 5 项仍可参与其他业务判断。教练指定能力下限时，[GrfBinding](../backend/src/main/scala/services/matches/utils/grf/protocol/GrfBinding.scala#L26)可按能力筛选持球人。[卖方询价材料](../backend/src/main/scala/services/finance/utils/SellerBrief.scala#L30)读取防守站位和视野，[队内影响力](../backend/src/main/scala/services/dressingroom/utils/RelationshipRules.scala#L102)读取进攻站位。当前[能力标签](../frontend/src/ui/career/abilityLabels.ts)只给旧版三项标星，[提示语](../frontend/src/pages/squad/components/Abilities.tsx#L23)写着“当前引擎尚未使用”。建议将提示限定为场上动作的直接读取并按引擎版本核对，避免把间接作用也排除。

### 2.2 战术类型多，哪些拆分有价值？

[Rule](../backend/src/main/scala/services/tactics/objects/directives/Rule.scala) 把执行者、指令、倾向和比分条件组合起来。[Instruction](../backend/src/main/scala/services/tactics/objects/directives/Instruction.scala) 区分持球、无球支援和防守，[Target](../backend/src/main/scala/services/tactics/objects/selection/Target.scala) 区分指定球员、阵型槽位、位置类别和全队。好处可以通过换人验证。给 B 费的个人指令随他离场而失去执行者，给对应槽位的指令可由替补继承。把两者都写成球员姓名会丢失这个区别。

同一套类型已用于[规则校验](../backend/src/main/scala/services/tactics/utils/TacticRules.scala)、[局面推演](../backend/src/main/scala/services/tactics/utils/BoardRules.scala)、[演练](../backend/src/main/scala/services/tactics/api/PreviewTacticRehearsalMessage.scala)、[训练引用](../backend/src/main/scala/services/training/api/ScheduleTrainingMessage.scala#L45)和[比赛引擎协议](../backend/src/main/scala/services/matches/utils/grf/protocol/GrfDirectives.scala)。这些复用解释了为什么只按服务目录统计会漏掉实际价值。

**当前可表达范围的边界是“B 费优先直塞库尼亚”。** 目前可表达 B 费倾向直塞，也可让库尼亚在 B 费持球时前插。但 `WithBall(action, phase)` 配合 [BallAction.ThroughBall](../backend/src/main/scala/services/tactics/objects/actions/BallAction.scala) 没有指定接球人或相对防线落点的字段。两条规则同时触发，也不能证明 B 费曾优先评估库尼亚。应先用“换一个接球人、换一个落点、线路被封锁”三个反例验证语义，再决定如何组合传球目标与空间条件。这是进一步支持精确战术的功能需求。现有“多尝试直塞”和“趁机前插”两种操作仍有独立价值。

反向也要审查分层。`Board` 和 `Scene` 放在 `apiTypes/`，但在推演和演练中复用。建议验证去掉 HTTP 后它们是否仍拥有独立不变量，尤其是球权、比分、区域和距离。若成立可提炼共享领域值，保留请求包装在 `apiTypes/`。不要为了缩小分母把领域概念转移到传输层。

### 2.3 训练能区分计划、参加、完成和掌握吗？

**教练已经能查询到每节课的体能变化。** [GetTrainingSessions](../backend/src/main/scala/services/training/api/GetTrainingSessionsMessage.scala)返回球队在指定版本的训练记录，[训练历史](../frontend/src/pages/training/components/TrainingHistory.tsx#L52)展示已完成课程的前四条体能变化。若要查看其余球员的体能变化，展开现有结果即可。

[TrainingContent.Tactical](../backend/src/main/scala/services/training/objects/training/TrainingContent.scala) 保存项目、战术 ID、版本和一组位置。[TrainingSession](../backend/src/main/scala/services/training/objects/training/TrainingSession.scala) 另存计划参加者。[完成训练](../backend/src/main/scala/services/training/api/CompleteDueTrainingMessage.scala) 取计划名单、开始时可用球员、结束时在队球员的交集，处理更衣室反应并保存每人的体能变化。

| 教练的问题 | 证据和边界 |
| --- | --- |
| 谁计划参加？谁有实际结算记录？ | 对比 `participants` 和 `Completed(effects)` 中的球员 ID。不能把计划名单直接当出勤记录，也不能仅凭缺失断定缺勤原因 |
| 练边路套上和练丢球补位有什么区别？ | 课程内容不同。[TrainingRules.effects](../backend/src/main/scala/services/training/utils/TrainingRules.scala#L27) 对三种战术课统一取 −7，再处理提前离场和体能边界。同样的消耗可以对应不同课程内容，不能仅凭成本相同判定类型冗余 |
| 姆伯莫具体练了右边锋吗？ | 两个球员和两个槽位各自组成集合，交换分工后记录完全相同。若需要精确回答，增加实际球员与槽位的对应，并保留未分配情形 |
| 训练后执行得更好吗？ | 目前能比较训练前后体能。未找到比赛服务按专项训练记录计算配合熟练度的路径。需要先定义任务机会、执行证据和比较基准 |

**如果要新增个人位置熟练度，可以用交换分工检验这个模型。** 把同一节课中甲、乙的岗位对调，保持参加者集合和槽位集合不变。如果查询仍给出每个人的具体位置，就凭空增加了事实。这比新增三个按项目名称分开的查询更能检验类型设计。

### 2.4 单场统计保留 JSON，正式结算使用可校验的事实

**复审结论是维持[既定统计分工](statistics/grf-cpp-statistics.md#L9)。** GRF 根据实际触球和场上状态计算，Python 传输结果。[GrfReportMapper](../backend/src/main/scala/services/matches/utils/grf/GrfReportMapper.scala#L11)核对协议与规则版本、半场及全场比分、事件流连续性，把剩余统计保留为 JSON。[比赛推进](../backend/src/main/scala/services/matches/api/AdvanceMatchMessage.scala#L46)持久化报告，[读取时](../backend/src/main/scala/services/matches/api/GetMatchReportMessage.scala#L22)核对正式比分与冻结报名。Scala 对正式赛果和球员出场记录另有明确类型，积分、疲劳和更衣室反应依赖这些事实。

[TimelineFact](../backend/src/main/scala/services/matches/objects/matchplay/timeline/TimelineFact.scala) 把多种不同事实放到同一时间顺序中。[Shot](../backend/src/main/scala/services/matches/objects/matchplay/scoring/Shot.scala) 与 Goal 分开，射门无法直接推出进球。传球明细目前在 [MatchReport.statistics](../backend/src/main/scala/services/matches/objects/apiTypes/MatchReport.scala) 中，Scala 保存 `JsonObject`，TypeScript 接收 `Record<string, unknown>`。[读取报告](../frontend/src/pages/matchAnalysis/functions/readReport.ts#L50) 校验报名下标和覆盖范围，[直塞统计](../frontend/src/pages/matchAnalysis/functions/throughBalls.ts) 再统计尝试、成功、目标球员接到的次数、关键传球和助攻。

一次传球在 [GRF](https://github.com/mengguangxuan/football/blob/a5670d4e2970cc70cb619da7309297c1c4848978/third_party/gfootball_engine/src/onthepitch/team.cpp#L330-L346) 触球时按目标球员和防线位置判定是否为直塞，随后[结算实际接球结果](https://github.com/mengguangxuan/football/blob/a5670d4e2970cc70cb619da7309297c1c4848978/third_party/gfootball_engine/src/manager_possession.hpp#L110-L121)。[球队复盘](../frontend/src/pages/matchAnalysis/components/TeamPassing.tsx)和[球员复盘](../frontend/src/pages/matchAnalysis/components/PlayerDetail.tsx)已经复用这些数据。玩家可据此调整下一场战术，生涯状态在玩家提交调整后改变。

以 B 费和库尼亚为例，要分开回答四个问题。

1. **实际传给谁**看完成结果及 `receiver`，用开赛时的报名表解析球员身份。
2. **直塞原本找谁**看 `throughTarget`。目标是库尼亚、实际被队友接到的球，不能算库尼亚接球。普通传球缺少目标证据时保留未知。
3. **当时哪些战术生效**看实际应用版本和调整生效区间，不能直接读取赛后最新草稿。
4. **为什么没选库尼亚**需要候选路线、可行性和评分证据。射门、传球结果及演练中的样例都无法补回某场正式比赛缺失的决策过程。

**何时值得在 Scala 中增加类型？** 如果未来董事会要根据多场统计评价教练，或者训练系统要引用传球结果，再对所需字段建立版本化读取与校验，并区分简赛、未采集和实测为零。单场筛选继续由前端完成。新增 Scala 类型也无法恢复引擎未记录的候选评分。

### 2.5 更衣室关系从哪里来，又影响什么？

> 本节记录简化前的审计结果。现行模型只保留有向分数，详见[更衣室规则](overview/dressing-room.md)。

[Relationship](https://github.com/mengguangxuan/Football_club/blob/838ac7b/backend/src/main/scala/services/dressingroom/objects/relationship/Relationship.scala) 用 `from/to` 表示方向。[RelationshipKind](https://github.com/mengguangxuan/Football_club/blob/838ac7b/backend/src/main/scala/services/dressingroom/objects/relationship/RelationshipKind.scala) 的 10 种取值共用编解码和[关系查询](https://github.com/mengguangxuan/Football_club/blob/838ac7b/backend/src/main/scala/services/dressingroom/api/GetRelationshipsMessage.scala)，[前端标签](https://github.com/mengguangxuan/Football_club/blob/838ac7b/frontend/src/pages/dressingRoom/functions/labels.ts#L31)和[更衣室动态](https://github.com/mengguangxuan/Football_club/blob/838ac7b/frontend/src/pages/dressingRoom/components/RoomDynamics.tsx#L39)能展示全部 10 类。初稿只检索了 Scala 对象目录外的分支名，低估了通用读写和展示的价值。复审分别核对了生成规则和后续判断。

| 关系 | 当前生成证据 | 后续使用 |
| --- | --- | --- |
| 竞争、跟从 | [建立关系](https://github.com/mengguangxuan/Football_club/blob/838ac7b/backend/src/main/scala/services/dressingroom/utils/RelationshipRules.scala#L16)按位置、影响力和种子选择 | 若竞争涉及战术角色、双方同练且球员体能不高于 65，[训练规则](https://github.com/mengguangxuan/Football_club/blob/838ac7b/backend/src/main/scala/services/dressingroom/utils/RelationshipRules.scala#L43)可产生提前离场事件。跟从已有记录和展示 |
| 出场不满、不信任 | [赛后检查](https://github.com/mengguangxuan/Football_club/blob/838ac7b/backend/src/main/scala/services/dressingroom/api/ReviewMatchParticipationMessage.scala#L24)按连续出场记录处理球员诉求和公开发言 | [赛后规则](https://github.com/mengguangxuan/Football_club/blob/838ac7b/backend/src/main/scala/services/dressingroom/utils/RelationshipRules.scala#L60)会在恢复实际出场后清除相应出场不满，不能据此推定不信任也同步消失 |
| 信任、指导与提携、个人冲突、战术分歧、纪律摩擦、认为教练偏袒 | 未在本次检查的 Scala 生产路径发现主动创建这六类关系的规则 | 数据存在时可查询和展示。若要支持自动变化，需要明确依据、触发条件与撤销规则 |

[私聊提示](https://github.com/mengguangxuan/Football_club/blob/838ac7b/backend/src/main/scala/services/dressingroom/utils/PlayerReply.scala#L15)明确限制模型改变正式状态。[提交谈话](https://github.com/mengguangxuan/Football_club/blob/838ac7b/backend/src/main/scala/services/dressingroom/api/TalkToPlayerMessage.scala)保存回复和事件。这条边界是有意设计。球员说“我信任你”是一条可回看的谈话，只有后端根据业务规则确认后才能成为正式关系。无需为十种取值分别设置写入接口。

### 2.6 经营、时间轴和基础服务的复用

- **积分规则是有效的小类型。** [积分计算](../backend/src/main/scala/services/competition/api/CalculateStandingsMessage.scala)组合开局积分、赛果和胜平负分值。[联赛查询](../backend/src/main/scala/services/competition/api/GetStandingsMessage.scala)传入正式赛果，[财务查询](../backend/src/main/scala/services/finance/api/GetClubFinancesMessage.scala)用空赛果取开局末三名，再结合董事会目标计算紧急预算。开局风险和当前保级形势应分开，不能让赛后实时积分回写开局预算。
- **一次转会跨越多类事实。** [转会消息](../backend/src/main/scala/services/squad/api/TransferAthleteMessage.scala#L28)检查归属、执教关系和原队人数，再交给[转会结算](../backend/src/main/scala/services/finance/api/SettleTransferMessage.scala)核对报价、预算和可再投资金额。旧交接中“只在前端限制至少 11 人”的描述已过时，后端第 44 行也有限制。
- **同一游戏时刻允许多个版本。** [TimelineWrite](../backend/src/main/scala/services/timeline/api/TimelineWrite.scala)编排操作去重、修订、事件和回执。[推进日历](../backend/src/main/scala/services/timeline/api/AdvanceWorldMessage.scala)按到期时间结算训练。查询“那时哪套战术”需要区分生涯版本、战术版本与比赛时钟，不能只用日期。
- **账号、生涯和 AI 承担不同责任。** [可选球队](../backend/src/main/scala/services/accounts/api/ListClubsMessage.scala)将俱乐部目录和生涯可用球队组合，市场存在的球队未必可开局。AI 服务为多方提供文本和结构化生成，0 条公开路由符合调用场景，无需为了比例把它直接暴露给浏览器。

## 3. 建议实现哪些独立操作

第一批建议围绕一条实际问题推进。**我在赛前改了什么，哪一版真正用在了比赛里？** 现有 [GetTeamTactics](../backend/src/main/scala/services/tactics/api/GetTeamTacticsMessage.scala) 返回各方案的最新版本，[GetTactic](../backend/src/main/scala/services/tactics/api/GetTacticMessage.scala) 能按已知版本读取。还缺少从历史变更中找到待比较版本的直接操作。

| 顺序与所属服务 | 候选操作 | 复用的事实、调用者与验收反例 |
| --- | --- | --- |
| 1 · tactics | `GetTacticHistory(tacticId, page)` | 版本选择器按球队和可见生涯版本查询 [TacticTable](../backend/src/main/scala/services/tactics/tables/TacticTable/TacticTable.scala)。分页时后续提交不混入，历史存档看不到未来版本 |
| 1 · tactics | `CompareTactics(left, right)` | 先用两份已有方案计算差异，区分改名、重排、规则与人数上限变化。不同方案的局部 ID 同名不能推定同源。若只有单页使用，先做纯函数，多处需要统一领域判定时再考虑消息 |
| 2 · matches | `GetTacticUses(teamId, versions, range)` | 跨场反查时复用[开场方案与正式调整](../backend/src/main/scala/services/matches/objects/matchplay/DetailedMatch.scala#L10)。保存但未应用、仍在 pending 的调整均不计入。单场展示已有记录可用 |
| 2 · squad | `GetSquadDepth(teamId, formation, effectiveAt)` | 报名与引援共用。结合可用性和位置适应性，区分各位置候选人数与同时排满阵容的人数，一人不能同时占两席 |
| 3 · dressingroom | `GetRelationshipChanges(teamId, person, range)` | 若更衣室和教练工作台都需跨版本追溯，比较有向关系变化。甲对乙不代表乙对甲，缺少因果证据时只列同期事件 |
| 3 · training | `GetTacticPracticeCoverage(teamId, tacticId, version, range)` | 先用已有训练列表按战术版本和完成状态筛选。只有跨时段、跨队或多处复用确有需要时再建立查询，不能从两组集合推断个人分工 |

从首批移除 `GetPassingConnections` 和 `GetAthleteTrainingHistory`。单场传球筛选和单队训练明细已有数据通路。对任何候选操作，先写清业务问题、输入输出、真实调用者、两个应产生不同结果的样例和一个缺失证据或边界样例。确需公开时再补路由、前端调用器和契约测试。

## 4. 前后端对应和未接入的调用器

[服务路由合并](../backend/src/main/scala/services/system/Main.scala)、[契约测试](../frontend/tests/contracts.test.mjs)和[发送测试](../frontend/tests/requests.test.mjs)共同核对了注册、服务归属、消息名和请求路径。52 个路由都有同服务调用器。116 个前端对象文件通过同名归属检查。测试不会逐字段证明任意 JSON 都能在两端往返，也不证明每个按钮都能成功执行。

| 未找到直接构造的调用器 | 已有路径或缺口 | 建议 |
| --- | --- | --- |
| `career/CreateWorldApi` | [开局流程](../frontend/src/layouts/useReadAt.ts)使用 `StartImportedCareerApi` | 明确自定义开局是否仍向用户开放 |
| `competition/GetSeasonApi` | [页面查询](../frontend/src/layouts/queries.ts)批量读 `GetSeasonsApi`，后端积分和赛程也读取单赛季 | 保留内部用途，单赛季详情确有需求时再连接页面 |
| `competition/AddSeasonApi` | 未发现前端主动创建赛季 | 确定赛季交接由系统还是玩家发起 |
| `matches/GetMatchPlayersApi` | 复盘读取 `GetMatchApi` 和 `GetMatchReportApi`，另有按队出场查询 | 考虑给出场记录或轮换页用，先验证返回字段 |
| `matches/ScheduleMatchApi` | 已有开局赛程和后端 `PrepareFixturesMessage` | 明确是否支持手动约赛 |
| `squad/AppointCoachApi` | 已有选队入口，未发现独立任命页面 | 与生涯换帅需求一并决定 |
| `tactics/GetTacticApi` | 页面读球队方案列表，训练和比赛后端调用精确版本查询 | 优先用于版本详情与对比 |
| `timeline/GetRevisionPageApi` | 已有 [分页消息](../backend/src/main/scala/services/timeline/api/GetRevisionPageMessage.scala)，未见版本历史入口 | 供教练日志或历史浏览复用，分页锁定截止版本 |

与 [handoff 旧清单](handoff.md#哪些调用器还没有界面引用)相比，`TransferAthleteApi` 已有调用。以上八项的文件对应关系均存在。若决定某操作只供后端使用，应先核实其他消费者和测试，再同步调整公开路由与调用器。

## 5. 书面规范逐条核对

“符合”表示指定结构或抽查路径有正向证据。“有偏差”可直接定位到写法差异。“复核”表示有设计取舍或未穷尽验证。61、62 是使用场景提示。编号对应本地课程原文，不折算成分数。

### 5.1 服务、类型、API 与权限

| 条款 | 判断 | 核对结果及建议 |
| --- | --- | --- |
| 1、5、6、9 | 符合 | 检索 424 个 Scala 生产文件，未发现跨服务 `services.<其他服务>.tables/utils` 限定引用。课程允许公开表方法，仓库采用更严的消息边界。参考[边界回归检查](../backend/src/test/scala/services/system/BoundaryRegression.scala) |
| 2、3、4 | 符合 | 12 个服务和 `system` 分目录。业务模块按需使用 api、objects、routes、tables、utils。启动、导入入口、连接、事务与公共路由归 system |
| 7 | 基本符合 | 表内处理参数绑定、执行及行映射，抽查返回 IO。[SquadMembershipTable](../backend/src/main/scala/services/squad/tables/SquadMembershipTable/SquadMembershipTable.scala#L35) 的私有 SQL 片段由封闭分支选择。`all`、`market`、`marketPlayers` 可显式标明返回类型 |
| 8、12 | 复核 | 工具对象已有服务级限制，例如 [TrainingRules](../backend/src/main/scala/services/training/utils/TrainingRules.scala#L10)。46 个 utils 文件中，扫描到 80 行以两个空格和裸 `def` 开头。外层限制仍有效，但第 8 条具体写到方法级 `private[服务名] def`。先核对覆盖方法和局部声明，再统一可跨文件调用的工具方法，避免机械放宽私有方法 |
| 10 | 基本符合 | [积分查询](../backend/src/main/scala/services/competition/api/GetStandingsMessage.scala#L14)先构造消息再调用 `plan(connection)`，共用连接。无数据库依赖的 AI 消息例外见第 20 条 |
| 11 | 符合（抽查） | [会话解析](../backend/src/main/scala/services/accounts/api/ResolveSessionMessage.scala)归 accounts，路由校验生涯归属，转会另检查执教关系。未逐条运行权限负例 |
| 13 | 复核 | 未见 objects 执行 JDBC 或调用其他消息。[Operation.Pending](../backend/src/main/scala/services/timeline/objects/Operation.scala)持有连接用于事务身份，[TimelineCommand](../backend/src/main/scala/services/timeline/objects/TimelineCommand.scala)定义耗时策略，[Tactic](../backend/src/main/scala/services/tactics/objects/Tactic.scala)有来源查询。保留值约束，评估将事务句柄和可变更的耗时政策移到协议层或服务内规则 |
| 14 | 复核 | 多数传输结构有伴生编解码。ID 常用单值编码，[AthleteAttributes](../backend/src/main/scala/services/athlete/objects/athlete/AthleteAttributes.scala)有引擎字段映射。`AccountCredentials`、`AIRequest`、`DialogueTurn` 无成对派生，`RatingImport` 仅解码。说明内部或单向用途，避免给凭据增加通用序列化 |
| 15 | 基本符合 | 顶层独立领域类型按文件分开，伴生对象同文件。`Operation` 下有协议分支，`RatingImport` 和 `SquadImport` 有嵌套导入结构，不重复计入独立类型 |
| 16 | 有偏差 | 找到 5 个文件共 10 行缩进 import。`TacticRules` 4 行、`RelationshipRules` 1 行、`MatchWrite` 1 行、`InitialRatingTable` 2 行、`RecruitmentRosterTable` 2 行。优先移到顶部，通配名冲突用限定名 |
| 17、18 | 基本符合 | [BallAction](../backend/src/main/scala/services/tactics/objects/actions/BallAction.scala)在伴生对象集中转换并拒绝未知值。[ManagerPhase](../backend/src/main/scala/services/matches/objects/matchplay/ManagerPhase.scala)需要匹配 GRF 的 `1stHalf` 等取值。有参数的 Instruction 用结构化编码，避免压成任意字符串 |
| 19 | 基本符合 | [MatchState](../backend/src/main/scala/services/matches/objects/matchplay/MatchState.scala)区分未赛、进行中、完赛并校验终场比分。`PracticeDecision.action` 的字符串如需在业务规则中分支，先确认协议取值范围。仅用于展示的 GRF 报告按第 2.4 节处理 |
| 20、21 | 有偏差 | [APIMessage](../backend/src/main/scala/services/system/api/APIMessage.scala)定义单返回值与 `plan(connection)`。14 个无参单例未按 `final case class` 写法。[GenerateText](../backend/src/main/scala/services/ai/api/GenerateTextMessage.scala)和[GenerateStructured](../backend/src/main/scala/services/ai/api/GenerateStructuredMessage.scala)均未继承该抽象，只有 `plan()`。建议把数据库准备步骤与不持连接的网络任务明确分层，不能为统一签名让 AI 等待期间占用数据库事务 |
| 22 | 有偏差 | [Database](../backend/src/main/scala/services/system/Database.scala)统一提交及回滚，写入通过 IO 组合。`ResolveSessionMessage` 第 16 行在构造查询时读 `Instant.now()`，[BoardPolicy](../backend/src/main/scala/services/finance/utils/BoardPolicy.scala#L14)首次求值时读取资源。建议使用 IO 时钟和显式资源加载，将预算计算保持为纯函数 |
| 23 | 符合（抽查） | 未见普遍的转发服务层。`TimelineWrite` 负责去重、版本和回执，`MatchWrite` 负责比赛结算，`AIService` 负责限流与重试，都有具体共享职责 |
| 24 | 有偏差 | 52 个顶层 DTO 独立存放。[GetRecentMatchPlayers](../backend/src/main/scala/services/matches/api/GetRecentMatchPlayersMessage.scala#L14)返回 `Vector[(MatchId, Vector[PlayingTime])]`，调用方使用 `_2`。建议为每场出场记录命名，如 `MatchAppearances(matchId, players)`，保持一项返回 |
| 25、26 | 25 符合，26 有偏差 | 没有找到为了占位而创建的空请求类。缺 `NoRequestMessage[A]`。先以 `ListClubsMessage()` 验证无参解码、路由名与返回值，再逐一处理 12 个初始化单例及 `GetOpeningTeamIds`、`ExpandMarkets` |
| 27 | 符合（抽查） | 通用 plan 只接受连接，`MatchWrite.Context` 仅服务于比赛操作，未要求所有消息携带通用上下文 |
| 28、29 | 符合（抽查） | [RouteAccess](../backend/src/main/scala/services/system/RouteAccess.scala)解析令牌并写入可信账号或 actor，校验 worldId，前端无需自报可信身份。`APIRoute.atRevision` 重建读取坐标 |
| 30 | 复核 | [DeferredRoute](../backend/src/main/scala/services/system/api/DeferredRoute.scala)分离准备、外部任务和复核，支持查询与写入，具备实际需求。建议图示说明 `DeferredRead/DeferredQuery/Request` 的差别，不再叠加按身份排列的类别 |
| 31 | 基本符合 | [APIRoute](../backend/src/main/scala/services/system/api/APIRoute.scala)与 DeferredRoute 都按类名去掉 Message 后转小写。后端有三处同式推导，可共用一个实现。`RouteAccess` 特判 `createworld` 名称，改名时要同步测试 |
| 32 | 复核 | Main 负责分发，RouteAccess 还检查开局球队与任命关系。身份比对保留在边界，开局合法性如继续扩展，应交由 career 处理 |
| 33 | 符合 | 11 个面向浏览器的服务各有一个 Routes 模块，在 Main 合并公开、登录后和生涯三个集合。AI 仅内部调用 |

### 5.2 表、SQL 和事务

| 条款 | 判断 | 核对结果及建议 |
| --- | --- | --- |
| 34、35 | 符合 | 29 个 `XXTable` 目录均含同名定义和初始化文件，29 处建表声明。[VersionedStore](../backend/src/main/scala/services/system/VersionedStore.scala)调用所属服务初始化消息 |
| 36、38 | 有偏差 | 6 个表文件共 8 处将字符串直接传给 `prepareStatement`，明细见下。另有 SQL 已命名但排列顺序或一对一关系不一致 |
| 37 | 复核 | [InitialRatingTable.marketPlayers](../backend/src/main/scala/services/athlete/tables/InitialRatingTable/InitialRatingTable.scala#L39)决定位置映射、熟练度 `85 − 7 × 序号` 和初始体能 90。[MatchVersionTable.readPlayers](../backend/src/main/scala/services/matches/tables/MatchVersionTable/MatchVersionTable.scala#L101)计算出场状态。将可独立测试的足球规则抽到所属服务 utils，表保留行读取和解码 |

**可直接修改的 SQL 清单**（行号按本次基线）。每处提取为私有 `xxxSql`，紧邻使用它的方法之前，保持参数绑定顺序和事务不变。

| 文件 | 行号 | 操作 |
| --- | --- | --- |
| [ClubDecisionTable](../backend/src/main/scala/services/finance/tables/ClubDecisionTable/ClubDecisionTable.scala#L13) | 13、27 | list、append |
| [TransferLedgerTable](../backend/src/main/scala/services/finance/tables/TransferLedgerTable/TransferLedgerTable.scala#L13) | 13、27 | list、append |
| [CareerTable](../backend/src/main/scala/services/career/tables/CareerTable/CareerTable.scala#L35) | 35 | forOpening |
| [InitialRatingTable](../backend/src/main/scala/services/athlete/tables/InitialRatingTable/InitialRatingTable.scala#L45) | 45 | marketPlayers |
| [MatchVersionTable](../backend/src/main/scala/services/matches/tables/MatchVersionTable/MatchVersionTable.scala#L42) | 42 | hasFixtures |
| [RecruitmentRosterTable](../backend/src/main/scala/services/squad/tables/RecruitmentRosterTable/RecruitmentRosterTable.scala#L50) | 50 | market |

[MatchReportTable](../backend/src/main/scala/services/matches/tables/MatchReportTable/MatchReportTable.scala)先列 insertSql、readSql 再列两个方法，建议交错排列。[MatchEngineStateTable](../backend/src/main/scala/services/matches/tables/MatchEngineStateTable/MatchEngineStateTable.scala)的 save 根据快照是否存在选保存或删除，可拆私有执行步骤。[SquadMembershipTable](../backend/src/main/scala/services/squad/tables/SquadMembershipTable/SquadMembershipTable.scala)的共享 SQL 模板只接收内部选择的条件，审查时应与外部传入任意 SQL 区分。

**项目额外约定**要求表受包可见性保护。发现 `AccountTable`、`SessionTable`、`ClubCatalogTable`、`OpeningTable`、`RecruitmentClubTable`、`RecruitmentRosterTable` 六个公开对象仍有公开方法。未检出外部服务直接调用。建议核对测试与导入入口后收窄可见性，这条归仓库约定，课程第 6 条允许公开方法。

### 5.3 前端、文档与并发

| 条款 | 判断 | 核对结果及建议 |
| --- | --- | --- |
| 39、40 | 复核 | [matchMarkers](../frontend/src/ui/pitch/matchMarkers.ts) 在生产前端仅被比赛中心的 LivePitch 与 Playback 引用，可移入该页 functions。球场渲染等跨页组件继续共享 |
| 41、42、43 | 基本符合 | 11 个页面目录。训练和更衣室有 components、functions、hooks、objects。[比赛复盘](../frontend/src/pages/matchAnalysis/index.tsx)按速览、球队和球员分区，查询与计算已分离 |
| 44、45 | 复核 | [战术入口](../frontend/src/pages/tactics/index.tsx)委托 Editor。[转会入口](../frontend/src/pages/transfers/index.tsx)还处理关注名单读写与回退。建议提取关注名单 hook，入口保留业务区域与连接关系，避免继续堆逻辑 |
| 46、47 | 复核 | 90 个 TSX 文件中 9 个超过 100 行。最长 [Rehearsal.tsx](../frontend/src/pages/tactics/components/Rehearsal.tsx) 281 行，含选择、运行、两版缓存与回放比较。按职责拆分运行状态和对比计算。100 行仅作排查提示，避免把简单组件拆成多层目录 |
| 48、49 | 符合 | 11 个前端服务目录，52 组对应文件，内部 61 条无须逐一暴露。8 个未找到直接实例化的调用器见第 4 节 |
| 50、51、52、53 | 基本符合 | [ApiMessage](../frontend/src/system/api/ApiMessage.ts)集中 POST、路由名推导、会话与错误，调用器继承 send。每个子类传入消息类名字符串，契约测试能检查漂移。保留统一推导，规模增大时再分离传输与错误处理 |
| 54 | 复核 | [依赖清单](../frontend/package.json)运行时只有 React 与 React DOM，未见默认样板资源目录。未做逐项打包可达性分析，8 个调用器需结合用途判断 |
| 55 | 复核 | [styles.css](../frontend/src/styles.css)引入 Tailwind、主题和 @apply，另有下拉箭头、盾徽、草皮等自定义 CSS。能用工具类表达的优先迁移，其余说明保留理由 |
| 56、57、58 | 基本符合 | 服务对象、页面对象和系统基础设施分开。训练页定义 `TrainingPlanProps`。战术组件间复用的 `TacticView` 仍从 Situation 导出，可移到页面 objects。报告解析对 unknown 先做检查 |
| 59 | 符合 | 项目文档在 docs，主仓库生产源码树未发现混放的 Markdown 报告 |
| 60 | 复核 | [useReadAt](../frontend/src/layouts/useReadAt.ts)有明确的不可用状态，[useQuery](../frontend/src/system/api/useQuery.tsx)区分加载、错误和就绪，空结果由各页面表达。战术回放分别保存 cache、pending 和 error，建议区分初次运行、带旧结果重试、失败后保留回放 |
| 61 | 场景建议 | `CompleteDueTrainingMessage` 按时间和 ID 顺序写版本，共用连接，存在先后依赖。不能为展示 parTraverse 并行提交。独立只读外部任务才评估有界并发 |
| 62 | 已有实例 | [AIService](../backend/src/main/scala/services/ai/api/AIService.scala#L31)以两个 Semaphore 控制准入与执行，使用 bracket 和 permit 释放。课程末尾还提到 Deferred。项目 `DeferredRoute` 表示分阶段执行，与 Cats Effect 的 Deferred 原语含义不同 |

## 6. 验证记录与复算

初审读取工作区的 424 份 Scala 生产文件及前端 321 份 TS/TSX 文件。以提交 `27e6421` 为代码基线，相关源码的本地差异为行尾或注释，不计入结论。课程原文留在本地，SHA-256 为 `752051da0a5a8f8f9e5568c0b104698aba88b32e5567cb4624c95ed1b2c65090`。

- 初审完成了静态声明和依赖扫描、主要业务路径抽查。前端运行了 `node --test 'tests/*.test.mjs'`（67/67 通过）、`tsc -p tsconfig.contracts.json` 和 `tsc --noEmit`（均通过）。前端测试使用 Node 24.19.0。前后端同名及归属由现有测试和下方脚本交叉核对。
- 复审对比 Scala 传输字段与 GRF 绑定的 22 个键，检查门将改动前后差异，并核对训练和更衣室的前端消费者。能力直接读取的计数限定在子模块 `third_party/gfootball_engine/src/onthepitch`，剔除注释后匹配调用 `GetStat(能力枚举名)` 的不同键。通过变量、缓存或战术条件间接引用的路径不在该统计范围。
- 本次未运行 Scala 编译、[后端完整回归](../backend/src/test/scala/services/system/FootballBackendSmoke.scala)、浏览器联调和 GRF 仿真。未逐行审查引擎子模块与 Python 实现。结论限于静态结构、所列调用路径和本次通过的前端测试，不能由此判定完整赛季均可运行。

<details>
<summary>复算第 1 节及未调用项的 Python 3 脚本（在 football 根目录运行，只读）</summary>

按当前 Scala、TS 命名与注册写法匹配，不解析反射、别名、代码生成和动态调用。改变这些约定后需要同步更新复算方法。

```python
from pathlib import Path
import re

root = Path("backend/src/main/scala/services")
src = Path("frontend/src")
assert root.is_dir() and src.is_dir()
read = lambda p: p.read_text(encoding="utf-8")
decl = re.compile(
    r"^(?:private\[\w+\] )?(?:final case class|enum|opaque type|"
    r"type|case object|sealed trait|final class) \w+", re.M)
route = re.compile(
    r"(?:APIRoute(?:\.withErrors)?|DeferredRoute(?:\.(?:read|query))?)"
    r"\[(\w+)Message[,\]]")
app = "\n".join(read(p) for p in src.rglob("*.ts*") if "apis" not in p.parts)
totals = [0] * 8
seen = set()
print("service D DTO M internal init public clients used | missing new")
for s in sorted(root.iterdir()):
    if not s.is_dir() or s.name == "system":
        continue
    counts = [0, 0]
    for p in (s / "objects").rglob("*.scala"):
        counts[int("apiTypes" in p.parts)] += len(decl.findall(read(p)))
    messages = {p.stem[:-7] for p in (s / "api").rglob("*Message.scala")}
    routes = [x for p in (s / "routes").rglob("*Routes.scala")
              for x in route.findall(read(p))]
    clients = {p.stem[:-3] for p in (src / "apis" / s.name).rglob("*Api.ts")}
    assert len(routes) == len(clients) and set(routes) == clients <= messages
    for name in routes:
        assert name.lower() not in seen
        seen.add(name.lower())
    missing = [x for x in sorted(clients) if "new " + x + "Api(" not in app]
    init = sum(x.startswith("Initialize") for x in messages)
    row = counts + [len(messages), len(messages) - len(routes), init,
                    len(routes), len(clients), len(clients) - len(missing)]
    totals = [a + b for a, b in zip(totals, row)]
    print(s.name, *row, "|", *missing)
print("total", *totals)
```

本次输出合计为 `126 52 113 61 12 52 52 44`。只按顶层声明计数会低估嵌套类型，目录归类也可能把协议类型算入 D。对新类型的取舍应回到第 2 节的具体反例。

</details>
