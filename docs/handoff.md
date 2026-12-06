# 足球俱乐部执教游戏交接

截至 2026-12-06，最新功能提交为 `18c7ab1`（扩充更衣室关系和行动、加入公开发言）。项目位于 `D:\2026autumn\software_making\football`，仓库为 [Football_club](https://github.com/mengguangxuan/Football_club)，日常工作分支为 `main`。这份文档供切换上下文后继续开发。

## 先读哪里

- [AGENTS.md](../AGENTS.md) 是项目约定，包含课程规范、源码目录、验证和提交要求。课程原文在本地工作区的 `samples/samples/rules.txt`。
- [世界类型设计](football-world-types.md) 记录领域类型和建模边界。[功能计划](football-club-feature-plan.md) 记录玩家要做的事，其中也包含后续功能。
- [Scala 后端](scala-backend.md) 记录 API、存档和真实开局导入。[前端](frontend.md) 记录页面与启动步骤。

## 项目现状

玩家扮演主教练，能注册、登录、选择俱乐部，安排阵容、战术和训练，推进比赛并查看二维回放，也能与球员谈话。项目支持跨赛季的生涯，球队管理层已有领域类型。后端使用 Scala 3、Cats Effect、Circe 和 SQLite，前端使用 React、TypeScript、Tailwind 和 Vite。

选队目录包含五大联赛各四家俱乐部。配置了真实开局的本地数据库可为英超新存档提供 20 队的真实阵容、截至 2026-12-03 的初始积分和后续赛程。游戏从这份数据独立演化，已有存档继续使用创建时的数据，其余开局使用试玩数据。球员能力值和部分状态由游戏初始化。导入和数据源见 [Scala 后端](scala-backend.md#导入真实英超开局)。

### 已实现的更衣室

| 能力 | 实现和入口 |
| --- | --- |
| 教练先开口 | 「更衣室」可向本队球员发消息，接收本地规则回复，回看历史或补录原文。现有 `CoachConversation` 一条记录保存一轮双方发言，旧记录可以继续读取。实现见 [DressingRoom.scala](../backend/src/main/scala/services/football/utils/DressingRoom.scala)。 |
| 当前关系 | `Relationship` 保存球队、带方向的两个参与者及关系种类，两端都可以是球员或教练。现有 10 种关系。A 与 B 可以互相竞争，C 跟从 A 由另一条边表示。关系保存在 `CareerState.relationships`。 |
| 球员主动行动 | `AthleteActionKind` 有 13 种，行动由 `CareerEvent.AthleteActed` 写入时间轴。比赛行动保留场内时钟，训练行动关联训练。查询入口是 `GetAthleteActionsMessage`。 |
| 公开发言 | `SpeakPublicly` 持有 `PublicStatement`，保存原文、渠道、立场，以及可选的相关人物和比赛。渠道包括新闻发布会、媒体采访、社交媒体和俱乐部渠道。更衣室动态支持单独筛出公开发言并展示原文。界面在 [RoomDynamics.tsx](../frontend/src/pages/coachDesk/components/RoomDynamics.tsx)。 |

自动模拟已接入的关系和行动：

- 玩家队中条件相近的核心球员可能形成竞争，部分队友可以形成跟从。场上只有在战术评分接近时，关系才影响选谁接球。比赛引擎会记录确实改变选项的故意避传。
- 同场训练的球员如果存在战术地位竞争，体能较低的一方可能提前离场。该次训练的体能效果减半，提前离场的球员也拿不到该堂战术训练提供的熟练收益。
- 同一教练下，连续在详细模拟的比赛中坐替补席且没有登场，第二场触发请求面谈，第三场触发出场抱怨，第六场可通过媒体采访公开批评，第九场触发离队申请。公开批评会生成一条指向教练的不信任关系。重新登场会解除出场不满。离队申请作为历史行动保存。
- 诸如拒绝替补上场、向管理层申诉、私下道歉及调解争执等分支已能序列化和展示，自动触发和游戏后果仍待接入。主要规则见 [RelationshipRules.scala](../backend/src/main/scala/services/football/utils/RelationshipRules.scala)、[TrainingRules.scala](../backend/src/main/scala/services/football/utils/TrainingRules.scala) 和 [MatchEngine.scala](../backend/src/main/scala/services/football/utils/MatchEngine.scala)。

## 已定下的建模边界

- 从世界本身和类型出发，用场景检验类型。球员的场上分配与实际位置由 `Match` 持有。生涯日历和 `MatchClock` 分开。
- 时间轴已经存在，叫 [CareerTimeline](../backend/src/main/scala/services/football/objects/career/CareerTimeline.scala)。它按版本保存 `CareerSnapshot`，每帧包含当时的 `CareerState` 和这一帧的 `CareerEvent`。可按游戏时间或版本回查。同一个游戏时刻可以有多帧。球员的行动作为事件写入历史，关系等状态用快照表达。
- 多轮 `Conversation` 尚未实现。讨论中的方向是让球员和教练都能发言，也允许球员相互交流。原文保留在消息中，供系统查询的结构化信息在生成或解读消息时保存。听众和被谈论的人可以是两个不同的人，教练实际知道的信息也可以少于世界保存的信息。
- 「三场后给你出场机会」拟写成关联未来比赛的谈话信息。赛程中的 `Match` 可在开赛前引用，时间轴记录教练说过这句话，真正的登场仍由比赛记录。原话若确指第三场，可保留相对赛程引用，按顺序推算。赛程改期时，指定比赛和相对场次的含义各自成立。项目决定无需引入通用 `Commitment` 类型。
- 球员整体情绪、球迷情绪和它们与行动之间的因果引用是讨论过的后续领域设计。关系已有时间轴支撑，独立的情绪状态和球迷对公开发言的反应尚未接入。当前球员聊天和公开发言由本地规则生成，Codex 服务尚未接管。

## 本地运行与验证

后端需要 JDK 21、Scala 3 和 sbt。分别在两个终端执行：

```powershell
cd D:\2026autumn\software_making\football\backend
sbt run
```

```powershell
cd D:\2026autumn\software_making\football\frontend
npm ci
npm run dev
```

前端默认 [5173](http://127.0.0.1:5173/)，Vite 把 `/api/` 代理到后端 `127.0.0.1:8080`。改后端端口时设置 `FOOTBALL_API_TARGET`。后端默认使用 `backend/data/football.sqlite3`，测试或临时实例可使用 `FOOTBALL_DB_PATH` 指向独立数据库。上次改动结束时，本机前后端与受认证保护的行动查询接口均已验证可访问，切换上下文后可先检查端口。

- Scala 验证从 `backend/` 执行 `sbt compile` 和 `sbt "Test / runMain services.system.FootballBackendSmoke"`。上次已通过，覆盖旧存档读取、关系影响传球、出场争议升级、公开发言的原文持久化及过滤查询。若 PowerShell 找不到 `sbt`，可用 JDK 启动本机缓存的 sbt 1.12.2 启动器。
- 前端验证从 `frontend/` 执行 `npm run build`，上次已通过。仅修改文档时检查 Markdown、相对链接和 `git diff --check`。
- 每次完成修改都按 [AGENTS.md](../AGENTS.md) 检查暂存范围、提交并推送 `origin/main`。SQLite 数据、导入中间文件、日志、缓存和密钥属于本地数据。项目根目录内的 `API_football.md` 是本地凭据文件，已由 Git 忽略。
