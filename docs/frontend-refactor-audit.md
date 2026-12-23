# 前端审计与重构方案

主仓库 `9e302db`，GRF Fork `2b03767`。本文是实施建议，代码仍为旧前端。

## 1. 先恢复哪条用户路径

先打通选队 → 进入教练台 → 获取赛程、阵容和战术 → 开赛 → 中场换人 → 完赛 → 独立复盘。每批同时切换真实页面、对象、API 和测试。单独搬文件无法修复以下故障。

- **生涯入口已失效。** [useCareer](../frontend/src/pages/coachDesk/hooks/useCareer.ts) 首次读取、导入后再读、写后刷新都调用已删除的 GetWorld。收到 404 会尝试导入，成功后仍回到失效路由。静态扫描在 16 个 TS/TSX 文件中找到 CareerState 或 CareerSnapshot，包含定义和引用。
- **领域和展示混在一起。** 8 个 `apis/*/objects/*.ts` 文件导出 66 个 interface/type，既有完整的 22 项球员能力，也有已删除的比赛事件和旧统计模型。应按来源取舍，不能整包搬走。
- **组件堆积主要在教练台内。** [全局组件](../frontend/src/components) 只有 ui/Crest.tsx。选队页 ClubPicker 和教练台 Navigation、Overview、MatchCentre 共 4 个文件直接使用。主要问题在 [coachDesk/components](../frontend/src/pages/coachDesk/components)，12 个平铺文件和一个 MatchAnalysis 目录并列，混有整页、布局、业务子组件和通用控件。
- **HTTP 200 也可能失败。** [useMatchAnalysis](../frontend/src/pages/coachDesk/components/MatchAnalysis/hooks/useMatchAnalysis.ts) 读取 report.players.length，新版实际是 report.statistics.players。成功回调内部异常不会由同一次 then 的第二个回调捕获。ApiMessage.send 直接返回 response.json() 的结果，TS 泛型无法校验网络数据。
- **验证范围。** 对照 [项目约定](../AGENTS.md)、本机课程原文 `../samples/samples/rules.txt` 第 13、20、24、39–58 条、教师样例、[路由装配](../backend/src/main/scala/services/system/Main.scala)、消息、序列化、前端导入关系和 [GRF 记录](grf-manager-status.md)。在 frontend 执行 `npm run build`，TypeScript 和 Vite 通过。未做浏览器联调，故障判断来自源码和传输格式。

## 2. 课程规范与对象归属

教师样例在 `../samples/samples/sample`。对读 `backend-sample/src/main/scala/services/books/objects/BookRecord.scala`、`frontend-sample/src/objects/books/BookRecord.ts` 和 `frontend-sample/src/apis/books/GetBookAPI.ts`，同一对象两端同名同字段，API 引用对象。样例另有 `pages/AdminLogin/objects/AdminCredentials.ts` 和 `pages/AdminDashboard/objects/DashboardAction.ts`，表单与导航状态可以留在页面。

| 依据 | 本项目实施约定 |
| --- | --- |
| 13、24 和老师对对象一致性的说明 | `src/objects/<服务>/` 与 `src/apis/<服务>/` 并列。前者按后端同名对象和子目录组织，专用响应放 apiTypes/。跨服务引用原定义。 |
| 39–47、57 | 课程允许全局组件被多个页面广泛复用。本项目采用更严格的约定，根组件仅收所有一级入口实际共用的基础控件。独占代码归使用者，工作区内部复用只提升到工作区。 |
| 48–53 | 每个注册给浏览器的消息一个同服务调用器。保留 XApi.ts ↔ XMessage.scala 并统一推导 /api/x。样例用 API 大写，沿用现有 Api 后缀可避免纯大小写迁移。内部 plan、Table、引擎请求和快照不向浏览器开放。 |
| 54–56 | 保留 React、TypeScript、Tailwind 和 Vite。检查 [styles.css](../frontend/src/styles.css) 的全局选择器，主题留入口，队徽裁切、草皮等样式跟随控件。无需新状态库。 |

**两端对象按实际 JSON 对齐。** Scala 的计算方法、内部工具、数据库专用记录和凭据不产生前端对象。默认响应 Option 对应 `T | null`，编码时省略的键才用 `?`。请求可选字段单独标注。Vector 和 Set 都传数组，后者按 ID 去重且不依赖顺序。ID 使用同名 TS 类型，日期和时刻保留 ISO 文本，显示时转换。数值版本检查安全整数。

- [ClubOption](../backend/src/main/scala/services/accounts/objects/apiTypes/ClubOption.scala) 构造参数是 club 和 available，编码后 club 展开。TS 用 `ClubEntry & { available: boolean }`，保留扁平 JSON。[Team](../backend/src/main/scala/services/squad/objects/team/Team.scala) 的空 board 会省略，现有可选字段合理。
- [ManagerPhase](../backend/src/main/scala/services/matches/objects/matchplay/ManagerPhase.scala) 实际传 PreMatch、1stHalf、HalfTime、2ndHalf、FullTime 字符串。MatchState、LineupStatus 等要用实际带标签对象，不能按 Scala 类名猜编码。
- [MatchReport](../backend/src/main/scala/services/matches/objects/apiTypes/MatchReport.scala) 只有一个公开报告对象。GRF 正文保留 JSON，图表读取逻辑放复盘页。

### 对象迁移清单

| 服务 | 现状与处理 |
| --- | --- |
| accounts | 从 account.ts 分出 Account、ClubEntry、ClubLeague、apiTypes/AccountSession 和 ClubOption。leagueNames、ambitionNames 归选队展示。AccountCredentials 留在后端。 |
| athlete | 从 squad.ts 迁出 Athlete、Position。拆出 AthleteId、AthleteProfile、PositionProficiency、Foot、AthleteTrait、AthleteCondition、AthleteAttributes。保留现有 22 个能力键和量纲，traits 从 string[] 收紧为枚举数组。 |
| squad | 保留 Team、TeamBoard、BoardAmbition、Coach，补 ID 和 CoachControl。Membership → SquadMembership，Appointment → CoachAppointment。补 apiTypes/SquadAt，区分 coach、members 和 available。 |
| career | 保留 CareerSetup 给 CreateWorld。CareerWrite → apiTypes/WorldWrite，CareerUpdate → apiTypes/WorldUpdate，补 events: CareerEvent[]。移除 CareerState、CareerSnapshot。开局对象只用于创建。 |
| timeline | 补 ReadAt、apiTypes/RevisionEntry 和 RevisionPage。引用 career/CareerEvent，按封闭分支穷举。操作回执和事件分页分开。 |
| competition | 从 career.ts 迁出 Season → CompetitionSeason、Standing，补 SeasonId、PointsRule 和 initialStandings。积分以 GetStandings 为准，包含导入时已有战绩。 |
| matches | Fixture → Match，Score → MatchResult，MatchDetails → DetailedMatch。按 matchplay、tactics、apiTypes 组织。补 PlayerState、ManagerPhase、LineupStatus、TeamInstructions、Player 等。保留阵型、指令和名单结构。PlayingTime、SeasonResult 仅供后端服务使用。 |
| training | Training → TrainingSession，拆 TrainingId、TrainingContent、TrainingState、TrainingEffect 和两类练习枚举。战术训练保留 tacticId、version、slots。 |
| dressingroom | Conversation → CoachConversation，复用 CoachAppointment 和 ConversationSpeaker。Relationship、AthleteAction、PublicStatement 及其枚举仍归此服务。行动查询归 timeline，返回类型引用 dressingroom。 |

## 3. HTTP 对齐清单

9 个业务服务共 41 条消息路由。当前 24 个调用器中，19 个名称及目录对应，4 个同名但归属错位，1 个 GetWorld 多余，另缺 18 个。名称对应不代表参数和响应已经联调。CreateWorld、AddSeason、ScheduleMatch 没有静态导入，仍有公开端点，保留并测契约，无需强行增加菜单。

名称省略 Api/Message 后缀。R 代表顶层 `worldId, revision?`。write 是 `WorldWrite { worldId, expectedRevision, operationId }`。问号表示请求可省略。表中只列浏览器负责的字段。[RouteAccess](../backend/src/main/scala/services/system/RouteAccess.scala) 注入 actor、accountId 或 sessionToken，[APIRoute.atRevision](../backend/src/main/scala/services/system/api/APIRoute.scala) 解析读取用的 at 和 effectiveAt。令牌由共享发送器放入 Bearer 请求头。

| 服务 | 名称 | 客户端参数 | 成功响应 | 动作 |
| --- | --- | --- | --- | --- |
| accounts | Register | `username, password` | `AccountSession` | 已有 |
| accounts | Login | `username, password` | `AccountSession` | 已有 |
| accounts | ListClubs | `{}` | `ClubOption[]` | 已有 |
| accounts | GetAccount | `{}` | `Account` | 已有 |
| accounts | ChooseClub | `clubId` | `Account` | 已有 |
| accounts | Logout | `{}` | `Boolean` | 已有 |
| athlete | GetAthletes | `R, ids` | `Athlete[]` | 新增 |
| career | StartImportedCareer | `{}` | `Boolean` | 已有，移除 tactics |
| career | CreateWorld | `worldId, operationId, setup` | `WorldUpdate` | 已有，未引用 |
| competition | AddSeason | `write, season` | `WorldUpdate` | 从 career 迁入，未引用 |
| competition | GetSeasons | `R` | `CompetitionSeason[]` | 新增 |
| competition | GetSeason | `R, id` | `CompetitionSeason` | 新增 |
| competition | GetStandings | `R, seasonId` | `Standing[]` | 从 career 迁入，保留版本参数 |
| dressingroom | GetRelationships | `R, teamId` | `Relationship[]` | 新增 |
| dressingroom | GetConversations | `R, teamId` | `CoachConversation[]` | 新增 |
| dressingroom | RecordConversation | `write, teamId, athleteId, playerStatement, coachReply` | `WorldUpdate` | 已有 |
| dressingroom | TalkToPlayer | `write, teamId, athleteId, message` | `WorldUpdate` | 已有 |
| matches | GetTeamTactics | `R, teamId` | `Tactic[]` | 新增 |
| matches | GetTactic | `R, teamId, tacticId, version` | `Tactic` | 新增 |
| matches | SaveTactic | `write, teamId, tactic` | `WorldUpdate` | 已有，缺必填 teamId |
| matches | ScheduleMatch | `write, matchId, seasonId, home, away, kickoff` | `WorldUpdate` | 已有，未引用 |
| matches | StartMatch | `write, matchId, home, away` | `WorldUpdate` | 已有 |
| matches | ChangeMatchPlan | `write, matchId, teamId, selection` | `WorldUpdate` | 已有 |
| matches | AdvanceMatch | `write, matchId, targetMs?, stopAtRestart?, confirmWindow?, recordPlayback?` | `WorldUpdate` | 已有，补四个可选参数 |
| matches | ResolveMatchSummary | `write, matchId` | `WorldUpdate` | 已有 |
| matches | GetTeamFixtures | `R, teamId, from, until` | `Match[]` | 新增 |
| matches | GetMatch | `R, matchId` | `Match` | 新增 |
| matches | GetMatchPlayers | `R, matchId, teamId` | `Player[]` | 新增 |
| matches | GetMatchPlayback | `worldId, matchId, afterRevision, throughRevision` | `MatchFrame[]` | 已有，分钟改为版本范围 |
| matches | GetMatchReport | `R, matchId` | `MatchReport` | 已有，补 revision，替换旧报告 |
| squad | GetTeams | `R` | `Team[]` | 新增 |
| squad | GetCoaches | `R` | `Coach[]` | 新增 |
| squad | GetRegisteredSquad | `R, teamId` | `SquadAt` | 新增 |
| squad | TransferAthlete | `write, athleteId, teamId` | `WorldUpdate` | 新增 |
| squad | AppointCoach | `write, teamId, coachId, control` | `WorldUpdate` | 新增 |
| timeline | AdvanceWorld | `write, target` | `WorldUpdate` | 从 career 迁入 |
| timeline | ResolveRevision | `worldId, revision?, time?` | `ReadAt` | 新增 |
| timeline | GetRevisionPage | `worldId, after, limit, throughRevision?` | `RevisionPage` | 新增 |
| timeline | GetAthleteActions | `worldId, teamId, publicOnly?` | `AthleteAction[]` | 从 dressingroom 迁入，仅最新状态 |
| training | GetTrainingSessions | `R, teamId` | `TrainingSession[]` | 新增 |
| training | ScheduleTraining | `write, trainingId, teamId, startsAt, endsAt, content, participants` | `WorldUpdate` | 已有 |

[ApiMessage.ts](../frontend/src/apis/ApiMessage.ts) 已统一 POST、令牌和 URL 转换。迁入 system/api，session.ts 归 system/session。每个调用器只声明一次稳定消息名，用测试比对文件名、消息名、路径和服务。避免依赖压缩后的 constructor.name。保留 HTTP status、code、message，区分冲突、非法状态和网络中断。无业务参数发送空对象。

## 4. 页面的实际归属

建议保留选队、教练工作区两个一级入口。工作区内的业务页面各有入口。比赛分析从比赛中心进入，支持独立打开、刷新和返回原赛程位置。可用 hash 和浏览器历史实现。地址只存 matchId、查询版本、视图和选中球员等导航参数，身份取会话。

```text
src/
  main.tsx
  router.tsx                         入口、历史导航、会话守卫
  system/api/                        发送、路由命名、错误处理
  system/session/                    令牌与失效通知
  objects/<service>/                 同名业务对象和 apiTypes
  apis/<service>/                    一条 HTTP 消息一个调用器
  components/ui/Crest.tsx            两个一级入口共用
  pages/
    onboarding/                      登录、注册、选队、目录状态
    coachDesk/
      index.tsx                      展示导航、标题、通知和当前页面
      components/                    Navigation、DeskHeader、DeskNotice、CareerLoadStatus
      ui/                            工作区复用的 PanelHeader、Empty、Pitch
      hooks/                         useReadAt、useWorldWrite、useLineupDraft
      functions/                     时间格式、跨区域球员显示、阵型投影
      objects/                       工作区导航、通知、阵容草稿
      overview/index.tsx
      squad/index.tsx
      tactics/index.tsx
      training/index.tsx
      dressingRoom/                  index.tsx、RoomDynamics、行动查询
      matchCentre/                   index.tsx、赛程、开赛、临场操作、回放
      matchAnalysis/                 index.tsx、三个视图、报告读取和图表
```

教练台自己的 components 只留壳层组件。新组件先放唯一使用处，提升前列出调用者和共享语义。若以后一级入口增加，重新检查 Crest 是否仍满足全局约定。按课程 46、47 条，只有内部确实复杂才建 hooks、objects、functions、components 子目录。

| 现有代码 | 处理与验收 |
| --- | --- |
| [onboarding/index.tsx](../frontend/src/pages/onboarding/index.tsx) | 当前由登录页挂载 CoachDesk，身份切换放到路由入口。保留 Credentials、ClubPicker、OnboardingStatus。把账号和选队 ID 传到工作区，禁止从球队列表第一项猜主队。 |
| [coachDesk/index.tsx](../frontend/src/pages/coachDesk/index.tsx) 和 useDesk | 保留可见布局。拆出导航、草稿、赛程和积分查询。Overview 自己加载概览，切到训练不强制查积分。页面接收 ID、ReadAt 和有限操作能力，禁止传完整世界。 |
| [objects/desk.ts](../frontend/src/pages/coachDesk/objects/desk.ts) | DeskPage、Notice、LoadState 可以是页面类型，成功分支改用 ReadAt。Command、Run、Transaction 属于写入 hook 的调用签名。多次 HTTP 请求分别提交，移除会误导为整体回滚的 Transaction 名称。 |
| [functions/football.ts](../frontend/src/pages/coachDesk/functions/football.ts) | 17 个文件直接引用。拆成日期显示、阵容编排、比赛状态读取、球场投影。eventLabel 归比赛事件，trainingLabel 归训练与概览共用的显示函数。删除用旧世界筛成员、猜战术和判断可用性的逻辑。 |
| Visuals.tsx | 11 个导入者都在教练台，按职责拆出 Empty、PanelHeader、Pitch。Pitch 只画球场与标记，米制坐标转换留在复盘，回放使用自己的坐标。 |
| [MatchCentre.tsx](../frontend/src/pages/coachDesk/components/MatchCentre.tsx) | 252 行同时处理赛程、FixtureBoard、计时、回放、开赛和换人。保留入口编排，拆 FixtureList、PreMatch、LiveControls、Substitutions、Replay。useMatchPlayback 只有此处使用，随 Replay 移入。 |
| Room、RoomDynamics | 后者只被 Room 导入。移入 dressingRoom，按谈话、关系和行动划分。筛选状态留在区域内，切换公开动态不重载工作区。 |
| [MatchAnalysis](../frontend/src/pages/coachDesk/components/MatchAnalysis) | 当前 13 个文件嵌在比赛中心下。迁为独立页面，保留三视图导航、热图画法和表格交互。AnalysisView 归页面导航，导出移出 AnalysisNavigation。重写 metrics、Insights 和旧 field、losses、possession 读取。 |
| Squad、Tactics、Training、Overview | 升为工作区子页。简单展示直接放入口，表单草稿、提交和验证在各自区域。首发草稿按生涯、比赛、球队、战术版本和可用名单识别，人员变化时提示重新确认。 |

## 5. 不依赖世界快照的业务流程

### 5.1 进入生涯和一致读取

1. 复用 GetAccount、ChooseClub，确认 account.clubId。现有世界 ID 使用 account.id。先 ResolveRevision({worldId})。仅当该路由明确返回生涯缺失时尝试 StartImportedCareer({})。true 后再解析最新 ReadAt，false 显示该俱乐部暂无开局并允许重选。[导入逻辑](../backend/src/main/scala/services/career/api/StartImportedCareerMessage.scala) 目前查询英超开局。401、403、网络错误和历史版本 404 分开处理。
2. 以 ReadAt.revision 固定本轮查询。并行读 GetTeams、GetSeasons 和 GetRegisteredSquad。以 clubId 定位选队，再核对 coach.control。若任职已变，按各队当前任职核实。按 members 批量 GetAthletes，按 available 限制可上场人选。
3. 概览按需取 GetTeamFixtures、GetStandings、GetTeamTactics。对手和更衣室详情延迟到相关页面。缓存键含会话、生涯、版本、服务和筛选条件。换号清空，过期响应不得覆盖新选择。训练和谈话按同版本读取。
4. GetAthleteActions 只收 worldId、teamId、publicOnly。[RoomDynamics](../frontend/src/pages/coachDesk/components/RoomDynamics.tsx) 把 revision 放在本地键中不会让服务器按历史过滤。历史页用 GetRevisionPage 固定 throughRevision，从 after=-1 开始，每页 1–100 条，跟随 nextAfter，提取 CareerEvent.AthleteActed 并按队筛选。无法复现公开范围时只在最新动态提供该筛选。

### 5.2 写操作、日历和训练

- 一次操作分配一次 operationId，连同 expectedRevision、请求内容保存到结果确定。网络结果不明时用相同请求重试。409 Conflict 重读最新版本并保留草稿，让用户重新确认。409 InvalidState 展示具体原因。写成功而刷新失败时只重试读取。
- 采用 WorldUpdate 返回的 revision，不能假设只加 1。用 ResolveRevision 固定新坐标，按需重读受影响资源。用 events 辅助刷新，不能只靠最后一个事件还原跨多次提交的变化。
- [advanceCalendar](../frontend/src/pages/coachDesk/functions/calendar.ts) 目前遍历全世界比赛。[AdvanceWorld](../backend/src/main/scala/services/timeline/api/AdvanceWorldMessage.scala) 禁止越过任何未结算开球点，并在推进中结算训练。只查本队会漏场。第一阶段对各队限流调用 GetTeamFixtures，窗口从当前时刻到目标时刻，按 matchId 去重，按开球时间分组。比赛进行中先回比赛。推进到每组开球点，只对其他球队的未开赛场次逐一 ResolveMatchSummary，同刻遇到本队则停下交给玩家。每步用最新回执，失败从已确认进度恢复。区间左闭右开，恰在目标时刻的比赛留待下一步。完成后刷新训练和赛程。
- 若按队请求开销过大，建议另行评审 matches 的轻量查询，按版本和时间区间返回待赛 ID、双方和开球时刻。GetNextKickoff 是内部 API，只返回时刻。新增接口不计入当前 41 条，无需开放共享 Table。

### 5.3 战术、开赛、中场、换人和回放

| 时点 | 应用行为 |
| --- | --- |
| 赛前 | 移除 club-match-plan、opponent-match-plan 固定 ID 和导入 tactics。后端已为各队准备战术。用 GetTeamTactics 查询双方，选定 id/version，必要时 GetTactic。SaveTactic 必传 teamId。无战术时说明原因，不借用另一队的战术。 |
| 开赛 | 到开球时刻读取双方 SquadAt、球员和战术。StartMatch 需要 home、away 两份 MatchSelection。玩家确认本队，沿用自动排阵能力为对手生成合法阵容。校验 11 个槽位、最多 12 名替补、双方报名不重叠、仅可用球员。以 [LineupRules](../backend/src/main/scala/services/matches/utils/LineupRules.scala) 为准。 |
| 赛中 | GetMatch 按 Scheduled、Playing、Finished 展示。DetailedMatch 使用 clock、phase、score、openingPlans、participants、playerStates、events、windowId、restart、pending。MatchClock 为 matchTimeMs、sequence。阶段按 phase，删除 minute < 45 的推断。推进可选 targetMs、stopAtRestart。 |
| 指挥 | 按队取最近的 Timed(MatchPlan)，没有则取 openingPlans。MatchPlan 无 effectiveAt。ChangeMatchPlan 提交新 selection，区分 pending 和已生效方案。窗口存在时下次推进带对应 confirmWindow，否则省略。同一时钟允许多次提交。换人从冻结报名表选择，检查已离场、红牌锁位和 5 次上限。执行以确认的 PlayerState 和 Substitution 为准。 |
| 事件 | Timed 仅含 clock、fact。[TimelineFact](../backend/src/main/scala/services/matches/objects/matchplay/timeline/TimelineFact.scala) 只接受 Foul、CardShown、Goal、MatchPlan、Substitution、HalfTime、FullTime。Foul 的 offender 必填，victim 可空。删掉触球开关、过时的传射和重启事件分支。 |
| 回放 | 需要回放时每次推进显式 recordPlayback=true，默认关闭。GetMatchPlayback 取 (afterRevision, throughRevision]，首次从 -1 开始，按返回顺序追加。MatchFrame 只含 clock、ball、ballHeight、players，球员用 athleteId、point。删除 details.frames 回退、球权、方向和中间模拟步。帧 sequence 为本批序号，不能和事件序号跨流比较。 |
| 完赛 | Finished.detail 为空是简略赛果，只显示比分。详赛提供复盘入口。GetMatch 和 GetMatchReport 固定同一查询版本，报告 revision 是完赛提交，可早于查询版本。 |

## 6. 独立比赛复盘页

依据本地需求 `docs/statics.md`、[报告说明](scala-backend.md)、[GRF 导出](https://github.com/mengguangxuan/football/blob/2b037677a3312f074143674f315ee6970472ba70/third_party/gfootball_engine/src/manager_bindings.hpp) 和 [空间采样](https://github.com/mengguangxuan/football/blob/2b037677a3312f074143674f315ee6970472ba70/third_party/gfootball_engine/src/manager_spatial.hpp)。先展示能核对的比赛事实。建议入口为 `#/matches/<matchId>/analysis?revision=R&view=overview`，从赛程、赛后页面均可进入。

### 6.1 数据通路与边界

```text
GetMatch(R) ────────→ 参赛名单、正式时间线、出场状态
GetMatchReport(R) ──→ 比分、冻结报名表、GRF 统计正文
                         ↓
                  复盘页按需读取字段
                         ↓
              赛后速览 / 球队分析 / 球员分析

GetMatchPlayback ───→ 比赛中心回放，可独立关闭
```

- `objects/matches/apiTypes/MatchReport.ts` 对齐 Scala 的 matchId、schemaVersion、rulesVersion、build、revision、score、halfTime、teamIds、squads、statistics。最后一个字段用 `Record<string, unknown>` 作为 JSON 对象的安全读取边界。禁止 any、整包强转以及重新创建一套全局 GRF 类型。
- `matchAnalysis/hooks/useMatchAnalysis.ts` 接受 worldId、matchId、revision。先确认详赛完赛，复用同版本的 GetMatch，按需获取报告。使用 try/catch 同时处理网络和解析失败。区分加载中、未完赛、简赛、版本不支持、报告缺失、可重试失败及成功。切换比赛时清空上次选中项和迟到响应。
- `matchAnalysis/functions/readReport.ts` 识别结构 9、规则 11，检查比赛 ID、查询版本上界、比分、双方顺序和下标范围。读取 statistics.players、teams、coverage、openPlayMs、contestedMs。只检查消费所需的形状、有限数值和枚举。错误定位到具体板块，附重试入口。未知新增字段透传，未知结构不猜读。内部一致性由 C++ 校验。
- 身份使用 `teamIds[side]` 和 `squads[side][squadIndex]`。按 participants 中的 Athlete.id 查当场姓名，优先于当前俱乐部名单。players 只含实际出场者，不能拿数组下标代替 squadIndex。passer、receiver、shooter、lostBy 属于本方，recoveredBy 查 `squads[1-side]`。未使用的替补从报名名单补行并标记“未上场”，末刻上场 0 毫秒要保留出场记录。
- `functions/metrics.ts` 只作显示换算，`functions/pitch.ts` 只作投影。表格排序、筛选、图表点属于页面。删掉旧 matchPlayerAnalysis.ts、matchRelations.ts 的平行报告结构。导出整份 MatchReport，保留版本、覆盖和身份映射，按需另导出显示表格。绝不从回放坐标重建统计。

### 6.2 三个视图

| 视图 | 首屏 | 继续查看 |
| --- | --- | --- |
| 赛后速览 | 固定双方、终场和半场比分。下方两列分别显示射门/射正、控球、传球成功率、角球、犯规和红黄牌对比，以及进球、换人、牌和半场时间线。 | 最多三条带证据的观察。点进“失权后被射门”筛选对应回合，点球员跳到个人页。没有证据就少显示。 |
| 球队分析 | 主客切换，默认本队。进攻看射门分布与结果，组织看传球网络、向前/渐进、传中与三区传球，防守看抢断、拦截、解围、封堵、地面对抗和高球争抢。 | 失权表按原因、区域和后果过滤。点选一行突出失权点、对手夺回点和关联射门。空间面板对比两半场阵型宽度、纵深、防线高度与平均位置。 |
| 球员分析 | 可排序表显示姓名、分钟、进球、助攻、射门、关键传球、传球成功率、触球、对抗、失权。区分首发、替补、下场、罚下。 | 选择球员查看热区、传球去向与近身环境、过人与被过、防守、跑动和体能。门将突出接住、拨出。支持与同队球员切换比较，手机先显示关键列和展开详情。 |

大屏并排展示图和明细，小屏按结论、图、表顺序排列。图表同时给文字和键盘可达的表格，成功、失败和未决除颜色外另有符号。只有 spatial、shape 及具有明确时间戳的明细支持分半场显示。全场累计指标不随局部筛选变成伪半场数据。

### 6.3 口径、坐标和证据

| 展示内容 | 来源或算法 | 边界 |
| --- | --- | --- |
| 进球、出场时间 | players[].goals、playedMs；团队比分取 score | 计时以毫秒换算。乌龙和无法归属的进球用 ownGoalsFor、uncreditedGoals 单列。 |
| 射门与门将 | shots、shooting.onTarget、insideBox、woodwork、blocks、held + parried | blocked 是射手被封堵，blocks 是防守方封堵。中框可重叠。射门未判定单列，禁止补成射偏。 |
| 传控 | passing.completed / (completed + failed)，另列 unresolved；controlledMs / 双方 controlledMs 之和 | contestedMs 单列。传中成功率用 passContext.crosses.completed / (attempts − unresolved)。分母为零显示“—”。 |
| 机会与推进 | passing.keyPasses、assists、forward、progressive、finalThirdEntries、boxEntries；movement.network 为有向连线 | 关键传球和助攻已有部分覆盖，不能虚构每脚射门对应的传球。nearby 仅表示附近存在对手。 |
| 纪律与对抗 | discipline、cornersAwarded；defense.won / (won + lost) | 两黄罚下和直接红牌分列。unresolved 单列，aerialWon、aerialLost 和 takeOnsWon 独立展示。 |
| 失权与反击 | movement.turnovers，按 lostBy 汇总。按本方进攻方向用 x = ±55/3 米分三区。由 opponentPhase 关联对手 phases 和同 phaseIndex 的 shotAttempts | 保留 Interception、FailedPass、Tackle、Clearance、Unknown。counterAttack、shotsAgainst、goalAgainst 可以重叠，描述随后发生的结果，不能判个人责任。越位独立显示。 |
| 负荷与阵型 | spatial.firstHalf/secondHalf 的 running.meters、sprints、highMs、sprintMs、accelerations、decelerations、carryMeters、progressiveCarries；shape 的 widthMeters、depthMeters、lineHeightMeters | 两半场总量相加，均值按 samples 加权，防线高度按 lineSamples 加权。球员比赛体能看 PlayerState.fitness，与生涯 Athlete.condition.fitness 分开。 |

- 统计球场统一从左向右进攻。BallSample 的 xMeters、yMeters 为中圈原点，主队 d=1，客队 d=-1。投影百分比为 `100 × (55 + d×x) / 110` 和 `100 × (36 − d×y) / 72`，平均位置同理。叠加两队同一回合时全图统一用所选视角，避免把相邻点画到对角。heat 已按本队方向组织，60 个格子按 6 行 × 10 列读取，不能再旋转客队。热区合并先逐格相加，再按样本归一化。回放坐标已是 0–100，单独渲染。
- coverage.complete 表示该指标按规则完整记录，partial 显示“部分覆盖”和定义。实际键位是 `statistics.coverage[指标名]`，值为 complete 或 partial。部分覆盖的零显示“已记录 0”，缺失显示“未采集”，无有效分母显示“—”。优先显示样本数，避免给没有校准的置信度打分。
- 示例验收夹具可用 20 次完成、5 次失败、1 次未决，显示“80%（20/25），另有 1 次未决”。若 2 次失权后的对手回合分别出现 1、2 脚射门，显示“2 次失权后对手射门，共 3 脚”，点开保留两个回合。反击次数另看 counterAttack。
- 当前不展示 xG、xA、重大机会、PPDA、医疗风险、自动评分或战术因果结论。士气、媒体评价、训练建议需有相应业务来源。保留可操作入口，例如从球员详情跳到轮换和训练页面，不能从单场跑动量推断伤病。

## 7. 分批实施和验收

| 顺序 | 同批改动 | 从小到大的验收 |
| --- | --- | --- |
| 0 建基线 | 在测试中从后端注册路由列出名称和服务，保存真实 Circe 编码的小样本。前端目前只有 dev、build、preview 脚本，补轻量测试入口。 | 先验 ClubOption、Team.board、阶段字符串、事件标签、空值和参数序列化，再比较本表。页面未用的公开 API 也做请求契约测试。 |
| 1 进入教练台 | 迁基础对象、认证、开局、时间轴、球队、球员、比赛读取和概览。切换实际入口并删除 GetWorld。 | 测首次导入、已有生涯、无开局、令牌失效、切换账号、旧响应迟到和多次同刻提交。主界面刷新可恢复，不请求旧端点。 |
| 2 联赛和日常管理 | 分页面切换阵容、战术、日历、训练、更衣室和行动。移除整份快照参数，接上 WorldUpdate。 | 测写入冲突、同操作重试、同刻多场、到期训练、公开动态和历史隔离。多个步骤中途失败后恢复，不重复结算。 |
| 3 比赛中心 | 切换新比赛对象、双边开赛、窗口确认、换人、回放。 | 固定样本测红牌锁位和阶段，再跑实赛。中场换人、死球改阵、断点恢复，分别开关回放，核对比分和出场记录。 |
| 4 独立复盘 | 先上赛后速览，再接球队和球员分析，替换旧报告结构与导出。 | 先测空分母、客队方向、下标越界、零毫秒、部分覆盖，再测版本 9 真实报告、缺报告、简赛、无回放、历史读取、手机和键盘。 |
| 5 收口 | 清理失效类型、脚手架、样式和导入，核对所有前端对象及调用器。 | 运行 npm run build，再连本机后端走注册/选队/训练/比赛/复盘全流程。检查 41 条路由一一对应，0 个 GetWorld、0 个旧快照依赖，根组件逐项列出实际消费者。 |

迁移按依赖组织提交。若旧页面仍阻碍编译，把依赖同一旧类型的调用点放在同一批切换，不能引入模拟 GetWorld、万能页面仓库、双份报告适配或 any 过渡。若未来训练、合同或更衣室需要某项比赛统计，由 matches 提供明确的业务 API，禁止其他服务依赖展示 JSON。
