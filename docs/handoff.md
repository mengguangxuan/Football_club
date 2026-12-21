# 足球俱乐部执教游戏交接

> 2026-12-21 更新。后端 HTTP、开局、比赛、转会、训练和更衣室已使用同一时间轴。全量世界帧路径已移除。旧库保留给原版本读取，前端尚未适配。先读[实施记录](backend-refactor-status.md)和[后端运行说明](scala-backend.md)。下文较早的实现描述仅作历史参考。

> 2026-12-20 更新。GRF 经理模式已接通 C++、Scala 和 SQLite，能在无回放条件下换人、续跑与查询终场报告。请先读[当前进度和复测方法](grf-manager-status.md)及[实施计划](grf-refactor-implementation-plan.md)。经理模式须在开赛时显式开启，比赛中心尚未切换。新开局采用 22 项能力，请用独立库。下文保留 12 月 11 日的历史背景。

截至 2026-12-11，最新功能提交为 `2d173c0`，完成第一批比赛类型精简。项目位于 `D:\2026autumn\software_making\football`，日常工作分支为 `main`。 [Football_club](https://github.com/mengguangxuan/Football_club)

## 先读哪里

- [AGENTS.md](../AGENTS.md) 是项目约定，包含课程规范、源码目录、验证和提交要求。课程原文在本地工作区的 `samples/samples/rules.txt`。
- [后端 API 与类型审查](backend-api-type-audit.md) 记录本轮确认的功能缺口、前端尚未接入的路由和可以精简的类型。
- [世界类型设计](football-world-types.md) 记录领域类型和建模边界。[功能计划](football-club-feature-plan.md) 记录玩家要做的事，其中也包含后续功能。
- [Scala 后端](scala-backend.md) 记录 API、存档和真实开局导入。[前端](frontend.md) 记录页面与启动步骤。

## 项目现状

玩家可以注册、登录、选队、安排阵容和训练、保存战术、推进比赛并查看二维回放，也能向球员发起谈话。生涯模型支持多赛季，自动生成下一赛季的完整流程待做。后端使用 Scala 3、Cats Effect、Circe 和 SQLite，前端使用 React、TypeScript、Tailwind 和 Vite。

- **服务和页面。** 后端在同一进程内按 `accounts`、`career`、`matches`、`training`、`dressingroom`、`squad` 分模块，共用 SQLite 事务。前端调用器按同样的服务划分。教练工作台的 `index.tsx` 直接列出六个业务区，页面共享状态由 Hook 管理。 [服务边界](scala-backend.md#服务边界) · [工作台入口](../frontend/src/pages/coachDesk/index.tsx)
- **选队和开局。** 选队目录包含五大联赛各四家俱乐部。当前本地开局数据只有英超，包含 20 队、625 名球员、截至 2026-12-03 的积分和 250 场剩余比赛。缺少开局数据的联赛显示「暂未开放」，已有生涯直接读取存档。 [英超开局](scala-backend.md#导入真实英超开局)
- **引援资料。** 本地 SQLite 已保存西甲、意甲、德甲和法甲的 76 支球队、2,366 名球员，共 2,367 条名单记录。这批资料还缺面向前端的查询入口。导入使用 `apiTypes/SquadImport`，球员身份复用 `AthleteId`。 [资料导入](scala-backend.md#导入引援资料)
- **比赛和回放。** 详细比赛使用本地 GRF，每次 API 请求推进至中场或终场，引擎在内部逐步模拟。完整回放每 5 个比赛秒采样站位，帧间补存逐步控球与比赛阶段。关键帧按分钟、进球、射门、犯规和出牌采样，前端可切换两种模式。回放片段独立追加，续跑状态单独保存。当前 GRF 使用开球布阵和位置角色，可换人，球队级战术指令和个体能力还待映射。 [引擎与续跑](scala-backend.md#详细比赛引擎) · [当前模拟范围](scala-backend.md#当前范围)
- **赛后分析。** `getmatchreport` 同时返回球员统计和双方控球数据，`getmatchanalysis` 仍返回球员数组。新比赛可查看[控球回合、传球失权和拦截](match-field-types.md#4从直接控制到连续回合)，旧回放只展示证据足够的统计。
- **历史兼容。** 现役模型已移除 `MatchField` 和 `MatchBall`。旧回放的 `TeamGoal` 和 `Shoot` 在 JSON 解码时转成 `Goal` 和 `Shot`，保留已有进球者和三维射门目标。继续推进旧引擎的未完场比赛会返回状态错误。 [比赛事件编解码](../backend/src/main/scala/services/matches/objects/matchplay/timeline/TimelineFactCodec.scala)

## 本轮待办

用户确认优先复用已有类型。新增功能应从明确的玩家操作出发，API 按课程约定实现为可执行的消息。导入文件、接口响应和真实生涯中的数据需要保留各自的语义。

建议下一步先做**导入球队名单查询**、**训练改期和取消**。再根据实际功能处理外部球员入队、新赛季开局和多轮谈话。类型精简可优先处理 `ClubEntry` / `ClubOption` 的公共字段，以及 `CareerChange` 和等价元组的重复表示。确定功能范围时，以新上下文里的用户请求为准。 [待办和统计](backend-api-type-audit.md)

## 已实现的更衣室

| 能力 | 实现和入口 |
| --- | --- |
| 教练先开口 | 「更衣室」可向本队球员发消息，接收本地规则回复，回看历史或补录原文。现有 `CoachConversation` 一条记录保存一轮双方发言，旧记录可以继续读取。实现见 [DressingRoom.scala](../backend/src/main/scala/services/dressingroom/utils/DressingRoom.scala)。 |
| 当前关系 | `Relationship` 保存球队、带方向的两个参与者及关系种类，两端都可以是球员或教练。现有 10 种关系。A 与 B 可以互相竞争，C 跟从 A 由另一条边表示。关系保存在 `CareerState.relationships`。 |
| 球员主动行动 | `AthleteActionKind` 有 13 种，行动由 `CareerEvent.AthleteActed` 写入时间轴。比赛行动保留场内时钟，训练行动关联训练。查询入口是 `GetAthleteActionsMessage`。 |
| 公开发言 | `SpeakPublicly` 持有 `PublicStatement`，保存原文、渠道、立场，以及可选的相关人物和比赛。渠道包括新闻发布会、媒体采访、社交媒体和俱乐部渠道。更衣室动态支持单独筛出公开发言并展示原文。界面在 [RoomDynamics.tsx](../frontend/src/pages/coachDesk/components/RoomDynamics.tsx)。 |

自动模拟已接入的关系和行动包括以下几项。

- 玩家队中条件相近的核心球员可能形成竞争，部分队友可以形成跟从。旧引擎记录的故意避传仍可在生涯时间轴中查询。
- 同场训练的球员如果存在战术地位竞争，体能较低的一方可能提前离场。提前离场时会按规则调整体能效果，训练记录会标出该行为。
- 同一教练下，连续在详细模拟的比赛中坐替补席且没有登场，第二场触发请求面谈，第三场触发出场抱怨，第六场可通过媒体采访公开批评，第九场触发离队申请。公开批评会生成一条指向教练的不信任关系。重新登场会解除出场不满。离队申请作为历史行动保存。
- 诸如拒绝替补上场、向管理层申诉、私下道歉及调解争执等分支已能序列化和展示，自动触发和游戏后果仍待接入。主要规则见 [RelationshipRules.scala](../backend/src/main/scala/services/dressingroom/utils/RelationshipRules.scala) 和 [TrainingRules.scala](../backend/src/main/scala/services/training/utils/TrainingRules.scala)。

## 已定下的建模边界

- 从世界本身和类型出发，用场景检验类型。球员的场上分配与实际位置由 `Match` 持有。生涯日历和 `MatchClock` 分开。
- 时间轴已经存在，叫 [CareerTimeline](https://github.com/mengguangxuan/Football_club/blob/958debb5e3c5ca7d2181d8ff853ce4941a1df784/backend/src/main/scala/services/career/objects/career/CareerTimeline.scala)。它按版本保存 `CareerSnapshot`，每帧包含当时的 `CareerState` 和这一帧的 `CareerEvent`。可按游戏时间或版本回查。同一个游戏时刻可以有多帧。球员的行动作为事件写入历史，关系等状态用快照表达。
- 多轮 `Conversation` 尚未实现。讨论中的方向是让球员和教练都能发言，也允许球员相互交流。原文保留在消息中，供系统查询的结构化信息在生成或解读消息时保存。听众和被谈论的人可以是两个不同的人，教练实际知道的信息也可以少于世界保存的信息。
- 「三场后给你出场机会」拟写成关联未来比赛的谈话信息。赛程中的 `Match` 可在开赛前引用，时间轴记录教练说过这句话，真正的登场仍由比赛记录。原话若确指第三场，可保留相对赛程引用，按顺序推算。赛程改期时，指定比赛和相对场次的含义各自成立。项目决定无需引入通用 `Commitment` 类型。
- 球员整体情绪、球迷情绪和它们与行动之间的因果引用是讨论过的后续领域设计。关系已有时间轴支撑，独立的情绪状态和球迷对公开发言的反应尚未接入。当前球员聊天和公开发言由本地规则生成，Codex 服务尚未接管。

## 本地运行与验证

后端需要 JDK 21、Scala 3 和 sbt。详细比赛和完整后端冒烟测试使用本机 WSL 中的 GRF。PowerShell 示例中的 `<WSL 用户>` 替换为本机 WSL 用户名。 [GRF 环境说明](scala-backend.md#详细比赛引擎)

```powershell
cd D:\2026autumn\software_making\football\backend
$env:FOOTBALL_GRF_WSL_DISTRO = 'Ubuntu-24.04'
$env:FOOTBALL_GRF_PYTHON = '/home/<WSL 用户>/touchline-grf/venv/bin/python'
sbt run
```

```powershell
cd D:\2026autumn\software_making\football\frontend
npm ci
npm run dev
```

前端默认端口为 5173，Vite 把 `/api/` 代理到后端 `127.0.0.1:8080`。改后端端口时设置 `FOOTBALL_API_TARGET`。后端默认使用 `backend/data/football.sqlite3`，测试或临时实例可使用 `FOOTBALL_DB_PATH` 指向独立数据库。启动后可请求后端的 `GET /health`。 [本地前端](http://127.0.0.1:5173/)

- Scala 验证从 `backend/` 执行 `sbt compile` 和 `sbt "Test / runMain services.system.FootballBackendSmoke"`。前端从 `frontend/` 执行 `npm run build`。功能提交 `2d173c0` 已通过这三项，并用旧存档副本验证了浏览器里的进球标签和完整回放终场比分。
- 仅修改文档时检查 Markdown、相对链接和 `git diff --check`。每次完成修改都检查暂存范围、提交并推送 `origin/main`。用户已授权后续推送本项目。SQLite 数据、导入中间文件、日志、缓存和密钥属于本地数据。根目录的 `API_football.md` 是已由 Git 忽略的本地凭据文件。 [项目约定](../AGENTS.md)

本机 PowerShell 若找不到 `sbt`，可在 `backend/` 用已有缓存运行相同的后端验证。先按上面的示例设置 GRF 环境。

```powershell
& 'C:/Program Files/Java/jdk-21/bin/java.exe' '-Dsbt.override.build.repos=true' `
  '-Dsbt.repository.config=target/tactic-sbt/repositories' `
  '-Dsbt.global.base=target/relationship-check/sbt-global' `
  -jar target/relationship-check/sbt-launch-1.12.2.jar compile 'Test / runMain services.system.FootballBackendSmoke'
```
