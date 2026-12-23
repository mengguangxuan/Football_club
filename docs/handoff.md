# 足球俱乐部执教游戏交接

更新于 2026-12-23。项目在 `D:\2026autumn\software_making\football`，主分支 `main`。本次交接以已推送的功能提交 [f730340](https://github.com/mengguangxuan/Football_club/commit/f73034059a0ef06ca67b070c7aac3a532806e44e) 为基准。[上一版交接](https://github.com/mengguangxuan/Football_club/blob/f73034059a0ef06ca67b070c7aac3a532806e44e/docs/handoff.md) 保留早期设计讨论，旧目录、旧快照与旧存档说明已过时。

## 最新进度（2026-12-23）

已接入完场统计对比和连续观看，经理模式采用 30 分钟模拟、90 分钟比赛时钟。引擎指针更新为 2b6389b，协议 13 分开传递开球站位和阵型纵深参考。新报告的赛后速览展示进球落点和门将位置，快照版本为 11。本机新解释器为 /home/mengguangxuan/touchline-grf-goals/venv/bin/python，旧引擎与新的 set_squads 参数不兼容。见[比赛中心说明](frontend.md)及[重新构建说明](grf-manager-status.md)。新开局已经使用[个人初始能力估算](initial-player-ratings.md)，本机数据库为 backend/data/football-grf22.sqlite3。原测试生涯继续保留此前的开局数据。

## 前端重构交接时的状态

**前端两轮重构已完成并推送。当前讨论的是玩家能通过界面执行哪些业务，最近一个例子是转会。** 用户尚未要求实现转会、合同或转会市场。没有待续跑的代码任务。若用户接着问“哪些操作还没有页面”，从下方调用清单继续核实。

- 先读 [AGENTS.md](../AGENTS.md)。本地课程原文在工作区 `samples/samples/rules.txt`，老师的示例在 `samples/samples/sample/{backend-sample,frontend-sample}`。
- 交接前 `git status -sb` 显示两处已有的本地改动，分别是 `.gitignore` 和 `backend/src/main/scala/services/athlete/objects/athlete/Athlete.scala`。请保留，勿随手暂存或还原。新上下文开始时重新核对工作区。
- 用户偏好简短中文回复，详细审计和设计写到 `docs/`。先读真实源码和课程规范，优先复用已有领域类型，避免为了历史兼容保留两条业务路径。未经用户决定，不开放全局共享表。

## 项目概况

玩家扮演足球俱乐部主教练，负责选队、阵容、训练、战术、临场指挥、赛后复盘和更衣室。引援、合同及多赛季经营是长期方向。详见[功能计划](football-club-feature-plan.md)和[世界类型设计](football-world-types.md)，其中包含尚未实现的目标。

| 层次 | 当前实现与入口 |
| --- | --- |
| 后端 | Scala 3、Cats Effect、Circe、SQLite。九个业务服务同进程运行，`system` 负责路由、事务和基础设施。[总入口](../backend/src/main/scala/services/system/Main.scala) · [后端重构记录](backend-refactor-status.md) |
| 前端 | React、TypeScript、Tailwind、Vite。[路由](../frontend/src/router.tsx)直接挂载十个并列页面，共用[生涯布局](../frontend/src/layouts/CareerLayout.tsx)。[运行说明](frontend.md) |
| 比赛引擎 | GRF 的 C++ 经理模式负责模拟和统计，Python 负责通信，Scala 负责比赛编排与持久化。[GRF 状态及复测](grf-manager-status.md) |

### 服务和时间轴

- `accounts` 管账号、会话和选队，`career` 管开局和生涯创建，`timeline` 管版本与事件，`competition` 管赛季和积分。
- `athlete` 管球员身份、22 项能力和身体状态，`squad` 管球队、教练任职及球员归属，`matches` 管比赛与战术，`training` 管训练，`dressingroom` 管谈话、关系和行动规则。
- 各服务保存自己负责的事实和历史。跨服务调用所属服务的 API 消息及 `plan(connection)`，同一业务共用连接和事务。课程允许公开 Table，项目约定更严格，Table 只在所属服务内部复用。不要恢复聚合全世界的 `CareerState` 或 `GetWorld`。
- 前端用 `ReadAt` 固定读取坐标，写入携带 `expectedRevision` 和 `operationId`，以回执版本刷新。结果不明时重试原请求，冲突时重新读取。世界日历与比赛内部时钟分开。[写入处理](../frontend/src/layouts/useWorldWrite.ts) · [日历推进](../frontend/src/layouts/advanceCalendar.ts)

### 比赛、回放与统计

- 已接通双方报名、赛前调整、死球窗口、中场、通用换人和断点续跑。阶段以引擎返回为准，待执行计划与实际出场分开。前端可编辑站位、防守宽度和进攻纵深，保存版本后可在比赛中心应用。
- **回放与统计独立。** 回放默认关闭，只记录渲染所需的时钟、球和球员位置等信息。关掉回放仍可得到详赛报告。简赛只有结果。
- GRF 在 C++ 侧检查统计内部一致性。Scala 只保留一个 [MatchReport](../backend/src/main/scala/services/matches/objects/apiTypes/MatchReport.scala) 承载报告。复盘按同一版本读取比赛和报告，按冻结报名表的 `side + squadIndex` 定位球员，区分未上场和零毫秒出场。当前报告结构 9、规则 11。关键传球、助攻等已有部分覆盖，具体看 `statistics.coverage`。[前端解析](../frontend/src/pages/matchAnalysis/functions/readReport.ts) · [统计需求](statics.md)
- 引擎源码在子模块 `backend/football`，当前主仓库指针为 `2b03767`。改 C++ 时先在 [GRF Fork](https://github.com/mengguangxuan/football) 验证并推送 `origin/master`，随后更新主仓库子模块指针。Google 上游仅供参考。

## 前端重构和课程规范

1. [58c43b2](https://github.com/mengguangxuan/Football_club/commit/58c43b2) 完成服务和对象对齐。[apis](../frontend/src/apis) 和 [objects](../frontend/src/objects) 平级，按九个服务划分，41 个浏览器调用器、88 个同名对象文件。请求、令牌等通用逻辑归 [system](../frontend/src/system)。
2. [f730340](https://github.com/mengguangxuan/Football_club/commit/f730340) 完成组件拆分。登录、注册、选队、总览、一线队、战术、训练、更衣室、比赛中心和复盘均在 [pages](../frontend/src/pages) 下。复查全部 58 个 TSX 文件，最长 98 行。用户希望每个组件尽量不超过 100 行。按职责把页面骨架、组件、状态、纯函数和局部类型分开，共享目录只放确实复用的内容。
3. [前端审计与重构方案](frontend-refactor-audit.md) 记录设计理由和统计口径，其中旧路径和迁移前问题属于历史基线。当前功能以源码和[前端说明](frontend.md)为准。

### 为什么 athlete 后端有 9 个 API，前端只有 1 个

课程第 20、33、48、49 条区分服务间消息和浏览器接口。**第 49 条明确规定，仅供后端使用且未注册到 routes 的内部 API 无需前端调用文件。** 示例中的 user 和 books 分别有 5、9 个消息，都注册了路由。图书服务也会调用用户服务的权限检查消息。同一消息可有两类调用方。

[球员路由](../backend/src/main/scala/services/athlete/routes/AthleteRoutes.scala)只公开 `GetAthletes`。其余 8 个消息用于初始化、注册、校验、可用性、训练效果和比赛疲劳等后端工作。不要为凑数量开放这些写入能力。球员的公开发言由更衣室规则产生，前端通过 [timeline/GetAthleteActionsApi](../frontend/src/apis/timeline/GetAthleteActionsApi.ts) 查询。聊天和反应目前沿用本地规则，未接入 Codex 服务。

### 转会的实际通路

[TransferAthleteApi.ts](../frontend/src/apis/squad/TransferAthleteApi.ts) → [SquadRoutes.scala](../backend/src/main/scala/services/squad/routes/SquadRoutes.scala) → [TransferAthleteMessage.scala](../backend/src/main/scala/services/squad/api/TransferAthleteMessage.scala)。

- 前端请求为 `write、athleteId、teamId`，其中 `teamId` 是目标球队。后端检查球员、目标队、进行中的比赛和归属冲突，结束旧归属、建立新 `SquadMembership`，写入 `AthleteTransferred` 事件。归属变化由 `squad` 管理，球员 ID 保持稳定。
- **已有后端业务和前端调用器，尚无页面调用。** 现有消息不处理报价、转会费、谈判和合同。若下一轮要设计引援，先明确玩家是直接调整名单还是参与交易，并核查操作权限、目标球员来源、导入资料与生涯内球员的身份关系。

### 哪些调用器还没有界面引用

在 `f730340` 对 `frontend/src` 排除 `apis/` 后按调用器类名检索，以下 9 个未发现直接引用。这个清单用于定位待核实的入口，部分功能可能已由其他业务路径间接完成。

| 服务 | 调用器 |
| --- | --- |
| career | `CreateWorldApi` |
| competition | `AddSeasonApi`、`GetSeasonApi` |
| matches | `GetMatchPlayersApi`、`GetTacticApi`、`ScheduleMatchApi` |
| squad | `AppointCoachApi`、`TransferAthleteApi` |
| timeline | `GetRevisionPageApi` |

下一步如需审计，逐项追踪玩家入口、前端调用器、HTTP 注册和后端实际效果，分清已有替代入口、仅供管理或测试、确实缺少页面三种情况。不要自动把上述九项都做成按钮。用户提出的可移动棋子并讲解战术的战术板仍为待办，当前只实现了基准站位与指令编辑。

## 本地运行与验证

- 先看[前端运行说明](frontend.md)、[后端说明](scala-backend.md)和 [GRF 环境记录](grf-manager-status.md)。默认前端端口 5173，后端 8080，Vite 通过 `FOOTBALL_API_TARGET` 指定代理目标。测试用 `FOOTBALL_DB_PATH` 指向独立库，避免污染现有生涯。
- 本机旧英超开局 JSON 曾因六维属性无法导入。请用 [开局生成工具](../backend/tools/build_premier_league_opening.py) 生成 `grf22-v1` 开局，导入与启动服务分别运行。上一轮独立测试库使用 20 队、625 人、250 场剩余比赛。临时测试库和构建缓存不属于仓库。
- **从小到大测试。** 先用固定输入测纯规则和编码，再测组件、服务协作，最后做真实流程。前端从 `frontend/` 执行 `npm test`、`npm run build`，涉及交互时联调本机后端。后端从 `backend/` 执行 `sbt compile` 和 `sbt "Test / runMain services.system.FootballBackendSmoke"`。仅改文档时检查内容、链接和 `git diff --check`。
- 最近一轮前端 18 项测试、生产构建和十页浏览器联调通过。新比赛验证了推进、提交及撤销换人，复盘使用已有完赛记录。前一轮另跑过完整详赛、中场换人和报告导出。不要把这些历史结果写成下一次修改后的验证结果。
- 按 [AGENTS.md](../AGENTS.md) 检查差异和暂存范围，只提交本次改动。主仓库推送到 [origin/main](https://github.com/mengguangxuan/Football_club)，核对远端提交号。用户偏好直接完成授权范围内的工作。
