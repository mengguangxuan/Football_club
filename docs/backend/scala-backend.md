# 足球俱乐部 Scala 后端

在 `football/backend` 下用 JDK 21 和 sbt 运行：

```shell
sbt run
sbt "Test / runMain services.system.FootballBackendSmoke"
```

## 分层测试

[统一入口](../../backend/src/test/scala/services/system/FootballBackendSmoke.scala)依次运行以下三层，任一层失败就停止。日常修改可单独运行前两层，均无需启动 GRF。

| 层次 | 测试内容 | 运行命令 |
| --- | --- | --- |
| 单元 | 使用固定输入检查编解码、排赛与开赛条件、传球、助攻和控球关系，无需数据库 | `sbt "Test / runMain services.system.FootballUnitTests"` |
| 集成 | 分别使用临时 SQLite 数据库验证更衣室反馈、旧库保护和账号开局 | `sbt "Test / runMain services.system.FootballIntegrationTests"` |
| 完整流程 | 前两层通过后，再验证独立 GRF 演练、生涯开局、训练、GRF 比赛、赛后数据、回放存储和跨赛季操作 | `sbt "Test / runMain services.system.FootballBackendSmoke"` |

## 服务启动配置

服务默认监听 `127.0.0.1:8080`。可以用 `sbt "run 8081"` 改端口，用环境变量 `FOOTBALL_DB_PATH` 指定 SQLite 文件。默认使用 `data/football.sqlite3`。账号各自持有一个单人生涯存档。俱乐部目录在启动时从 `club-catalog.json` 导入 SQLite，包含五大联赛各四家俱乐部。

**旧库提示**　启动时检测到 `football_world_frames` 中存在存档会停止启动并提示更换数据库。若旧报告表包含 `native_report` 列且已有数据，也会停止启动。空表自动移除该列。原库保留给旧版本读取。请将 `FOOTBALL_DB_PATH` 指向新文件，重新导入开局数据并注册。没有自动迁移。原先单独用于开发的版本库也建议使用新文件。

## 服务边界

| 服务 | 对象和 API 的归属 |
| --- | --- |
| `career` | 生涯归属、开局创建和真实开局导入 |
| `timeline` | 版本、日历、操作回执、事件分页和球员主动行动查询 |
| `competition` | 赛季和积分榜 |
| `athlete` | 球员、能力、可用状态及体能变化 |
| `tactics` | 默认阵型、球队战术、校验、版本查询与保存 |
| `matches` | 比赛排期、本场名单和换人、战术应用、比赛推进、赛果和回放 |
| `training` | 安排训练、训练参与和到期结算 |
| `dressingroom` | 谈话、队内关系、出场反馈和球员主动行动 |
| `squad` | 球队、教练、时点阵容和归属，以及转会与任命 |

各服务注册自己的对外 API，由 `system/Main.scala` 合并。推进日历时由 `timeline` 校验比赛日边界，调用 `training` 结算到期训练。`matches` 通过 `squad` 查询名单资格，并调用 `dressingroom` 处理赛后反应。各服务仍在同一进程中使用同一个 SQLite 事务保存生涯变化。

## 详细比赛引擎

比赛操作由 [matches/api](../../backend/src/main/scala/services/matches/api) 中各消息的 `plan` 组织。例如，[开赛](../../backend/src/main/scala/services/matches/api/StartMatchMessage.scala)读取双方名单、校验阵容并创建比赛状态，[推进](../../backend/src/main/scala/services/matches/api/AdvanceMatchMessage.scala)调用 GRF、处理终场结算并保存正式报告。`FixtureRules` 和 `LineupRules` 提供赛程、阵容和换人校验等纯函数。

新开球的详细比赛统一使用 Google Research Football（GRF）经理模式。Scala 在后台调用无界面的 Python 进程。GRF 使用双方的开球布阵和位置角色，由内置 AI 操控球员。部署和冒烟测试都需要可运行的 GRF 环境。

从主项目根目录运行 `git submodule update --init -- backend/football`，检出主项目锁定的 [GRF Fork](https://github.com/mengguangxuan/football)。在 Ubuntu 24.04 或对应的 WSL 发行版中，安装 `build-essential cmake ninja-build python3-dev python3-venv libboost-all-dev libgl1-mesa-dev libsdl2-dev libsdl2-image-dev libsdl2-ttf-dev libsdl2-gfx-dev`，然后在 `backend/` 下运行 `bash tools/build_grf_linux.sh "$HOME/touchline-grf-behind"`。此命令为新版指定独立目录。脚本默认将引擎装入 Linux 用户目录下的 `touchline-grf-manager`。

构建脚本导出子模块的固定提交，在独立目录编译并运行原生规则测试。Scala 使用协议 15、快照格式 12，首次推进就检查引擎协议，续跑还校验 GRF 构建标识。安装和验证步骤见[经理模式实施记录](../grf/grf-manager-status.md)。

在 Windows 上从 PowerShell 启动 Scala 时，设置下列环境变量。将 `<用户>` 替换为 WSL 的用户名。

```powershell
$env:FOOTBALL_GRF_WSL_DISTRO = 'Ubuntu-24.04'
$env:FOOTBALL_GRF_PYTHON = '/home/<用户>/touchline-grf-behind/venv/bin/python'
sbt run
```

使用原生 Python 环境时，只需将 `FOOTBALL_GRF_PYTHON` 指向装有 GRF 的解释器。继续未踢完的比赛时应使用相同的 GRF 版本。一次推进在同一个数据库事务中保存赛况、保存正式事件并更新续跑状态。每场进行中的 GRF 比赛只保留一份原生续跑状态，终场后释放。含旧格式详赛的世界快照不自动转换。读取这类快照返回 409，原库请使用对应版本读取。

### 战术演练环境

新安装可让正式比赛与演练共用当前子模块构建。已有比赛需要续跑时，保留原来的 `FOOTBALL_GRF_PYTHON`，避免改写它所在的目录。在 WSL 的 `backend/` 下另建演练环境。

```bash
bash tools/build_grf_linux.sh "$HOME/touchline-grf-rehearsal"
cd tools
"$HOME/touchline-grf-rehearsal/venv/bin/python" -m unittest test_grf_rehearsal
```

在启动 Scala 的 PowerShell 中增加下列设置。Linux 上可以直接导出同名环境变量。未指定时沿用正式比赛解释器，该构建需要支持 `start_rehearsal`。

```powershell
$env:FOOTBALL_GRF_REHEARSAL_PYTHON = '/home/<用户>/touchline-grf-rehearsal/venv/bin/python'
sbt "Test / runMain services.system.PracticeSmoke"
```

## API

`GET /health` 用于检查服务。业务请求使用 `POST /api/<name>` 和 `application/json`。路由名从消息类型去掉末尾的 `Message` 再转小写，例如 `GetMatchMessage` 对应 `/api/getmatch`。时间使用 ISO 8601，ID 在 JSON 中用字符串表示。

无业务输入的操作继承 [NoRequestMessage](../../backend/src/main/scala/services/system/api/NoRequestMessage.scala)，仍由调用方提供连接。前端调用 `new ListClubsApi().send()` 时向 `/api/listclubs` 发送 `{}`，后端调用 `ListClubsMessage().plan(connection)`。初始化、查询开局球队 ID、扩充市场只供后端调用。可在 backend 运行 `sbt "Test / runMain services.accounts.ListClubsTest"` 单独检查编解码和路由。

注册与登录调用 `RegisterMessage` 或 `LoginMessage`，传入 `username`、`password`，取得账号资料与会话令牌。公开的 `ListClubsMessage` 返回俱乐部目录，并用 `available` 标明是否有开局数据。已登录的请求带 `Authorization: Bearer <token>`。新账号通过 `ChooseClubMessage` 选择已开放的球队，再用 `StartImportedCareerMessage` 建立生涯。先前选择了未开放球队且尚未建立存档的账号可以重新选队。路由校验存档归属和初始执教球队。用 `GetAccountMessage` 读取账号资料，用 `LogoutMessage` 撤销当前会话。

| 操作 | API 消息 |
| --- | --- |
| 创建存档，登记球员、球队、教练和初始归属 | `CreateWorldMessage` |
| 新增赛季，保存战术版本，安排比赛 | `AddSeasonMessage`、`SaveTacticMessage`、`ScheduleMatchMessage` |
| 安排训练，推进日历到下一场开球 | `ScheduleTrainingMessage`、`AdvanceWorldMessage` |
| 开赛，调整用人和布阵，推进详细比赛 | `StartMatchMessage`、`ChangeMatchPlanMessage`、`AdvanceMatchMessage` |
| 直接结算一场赛果 | `ResolveMatchSummaryMessage` |
| 调整球员归属、教练任职，记录一次谈话 | `TransferAthleteMessage`、`AppointCoachMessage`、`RecordConversationMessage` |
| 查询近期球员行动 | `GetAthleteActionsMessage` |
| 确定当前或历史版本、分页查询时间轴 | `ResolveRevisionMessage`、`GetRevisionPageMessage` |
| 球队、教练、时点阵容、球员 | `GetTeamsMessage`、`GetCoachesMessage`、`GetRegisteredSquadMessage`、`GetAthletesMessage` |
| [阵容深度与排阵建议](#阵容深度与排阵建议) | `GetSquadDepthMessage`、`RecommendLineupMessage` |
| [轮换与出场](#轮换与出场) | `GetRotationOverviewMessage`、`GetPlayerAppearanceHistoryMessage`、`GetSharedPlayingTimeMessage`、`GetAthleteClubHistoryMessage`、`GetConditionHistoryMessage` |
| 赛季和积分 | `GetSeasonsMessage`、`GetSeasonMessage`、`GetStandingsMessage` |
| 训练、谈话、关系 | `GetTrainingSessionsMessage`、`GetConversationsMessage`、`GetRelationshipsMessage` |
| [球队会议与赛前态度](#球队会议与赛前态度) | `HoldTeamMeetingMessage`、`GetTeamMeetingsMessage`、`GetMatchMotivationMessage` |
| [球员来信与承诺](#球员来信与承诺) | `GetPlayerRequestsMessage`、`RespondToPlayerRequestMessage` |
| 球队战术、版本历史、指定版本 | `GetTeamTacticsMessage`、`GetTacticHistoryMessage`、`GetTacticMessage` |
| 单场比赛和坐标回放 | `GetMatchMessage`、`GetMatchPlaybackMessage` |
| 查询球队赛程和赛果 | `GetTeamFixturesMessage` |
| 按战术版本反查比赛 | [`FindMatchPlanUsesMessage`](../tactics/match-plan-api.md#findmatchplanusesmessage) |
| 单场指定球队名单 | `GetMatchPlayersMessage` |
| 单场赛后报告 | `GetMatchReportMessage` |

旧的 `getworld`、`getworldattime` 和 `getworldhistory` 已移除。需要组合多项数据时先调用 `POST /api/resolverevision`，传入 `worldId`，可选 `revision` 或 `time` 其中一个。返回 `worldId`、`revision` 和 `instant`。分页查询 `getrevisionpage` 传入 `worldId`、`after`（首次为 -1）、`limit`（1–100）。后续页使用返回的 `nextAfter` 和固定的 `throughRevision`。

球队、教练、赛季、训练、谈话、关系、战术、阵容、球员、积分、赛程、单场和报告查询均使用顶层 `worldId` 和可选 `revision`。省略版本时读取最新提交，指定不存在的版本返回 404。服务端解析时间和版本。按球队查询使用 `teamId`，查球员使用 `ids` 数组，查单个赛季用 `id`，查积分用 `seasonId`。球队赛程 `getteamfixtures` 还需 `from` 和 `until`，开球时间区间左闭右开。单场 `getmatch` 使用 `matchId`。

`POST /api/getmatchplayers` 传入 `worldId`、`matchId`、`teamId` 和可选的 `revision`，返回当时的本队名单，含未上场替补。无详细名单返回 409，非参赛队返回 400。换人次数由本队非首发且有 `enteredMs` 的记录数确定。详赛 JSON 不再包含 `substitutionsHome`、`substitutionsAway`。犯规必须指定犯规者，受害者可缺省，移除坐标。

赛后通过 `POST /api/getmatchreport` 提交 `worldId`、`matchId` 和可选的 `revision`。返回 [MatchReport](../../backend/src/main/scala/services/matches/objects/apiTypes/MatchReport.scala)，结构版本 9，统计规则 11。外层保留 `matchId`、`revision`、`build`、`schemaVersion`、`rulesVersion`、`score`、`halfTime`、`teamIds`、`squads` 和 `statistics`。旧版报告请用原版本查询。

GRF 的统计正文保存在 `statistics`。下文的 `players`、`teams`、`coverage`、`openPlayMs`、`contestedMs` 都在这一层。球员行只包含实际出场者，使用 `playedMs`、`goals`、`shots` 和 `passing.keyPasses` 等原生字段。球队行的 `side` 为 0（主队）或 1（客队）。通过 `teamIds[side]` 和 `squads[side][squadIndex]` 取稳定 ID。报名顺序按开场阵型槽位再接替补，赛中换人和换位不改变此表。请勿使用 `players` 行号代替报名下标。

传球的 `passer`、`receiver`，射门的 `shooter` 和失权的 `lostBy` 使用当前队的报名下标。夺回者使用 `squads[1 - side][recoveredBy]`。处理缺失接球人时保留空值。已确认的越位会使同队仍在等待接球的传球记为失败。球员和球队都有 `discipline`（犯规、黄牌、直接红牌、罚下、越位）和 `passing`（触球、尝试、成功、失败、未判定、关键传球、助攻）。球队另有 `cornersAwarded`、`controlledMs`、`openPlayTurnovers`。

球员与球队的 `defense` 包含抢断成功 `tackles`、拦截 `interceptions`、解围 `clearances` 和地面对抗胜、负、未判定 `won`、`lost`、`unresolved`。对抗总数按三者之和计算，胜率只用已判定的对抗作分母。双方的胜负互相对应，未判定数相同。抢断成功不超过对抗胜场，拦截不超过对方失败传球数。过人成功 `takeOnsWon` 按连续控球期间的近身超越独立计数，等于对手被过 `dribbledPast`。高球争抢先触球胜负 `aerialWon`、`aerialLost` 单列。覆盖字段 `takeOns`、`aerialDuels`、`tackles`、`interceptions`、`clearances`、`duels` 均为 `partial`。

球员与球队共享 `shooting`。`shooting` 中的 `onTarget`、`offTarget`、`blocked`、`unresolved` 合计等于射门数。`woodwork` 单列，一脚射门最多记一次中框。防守方的 `blocks` 等于对手的 `blocked`。门将接住和拨出分别记为 `held`、`parried`，合计不超过对手射正数。`insideBox` 为禁区内射门数，覆盖为 `complete`。`multiDefender` 为射手遭至少两名对手干预的射门数，`goalLineBlocks` 为防守方在门线前一米内将球挡回场内的封堵次数。覆盖字段 `multiDefender`、`goalLineBlocks`、`shotsOnTarget`、`woodwork`、`blocks`、`saves` 均为 `partial`，请同时显示未判定数。

球员 `spatial` 和球队 `shape` 按 `firstHalf`、`secondHalf` 分组，分别报告跑动、热图、带球及疲劳和球队宽度、纵深及防线高度。无样本时均值和峰速为空。球队和球员的 `passContext` 按出脚三区及两米内有对手分别统计全场尝试、成功和未决数。近身组与三区重叠，明细见 `movement.passes[].nearbyOpponent`。详见[统计口径](../grf/grf-manager-status.md#2026-12-22-跑动站位带球与传球环境)。

当球队 `movement.throughBallsRecorded` 为真时，`passes[].throughBall` 标识直塞尝试。出脚时按最终目标队友和实时越位线重算引擎的直塞分类。排除传中和转移，要求引擎选择提前量传球、目标队友未越位、预计落点越过越位线，且比队友至少靠前 2 米、比出球人至少靠前 5 米。预计落点使用队友半秒后的预估位置加上传球距离的 20% 作为纵向提前量。这个判定不依赖教练指令是否开启。

直塞的 `throughTarget` 为意图接球人的本队报名下标，失败时仍保留。`receiver` 记录实际成功接球人。成功率为 `Completed` 次数除以已判定尝试数，排除 `Unresolved`。目标球员栏只统计本人实际接到的次数。`keyPass` 和 `assist` 沿用引擎对直接创造射门和助攻的归属。旧报告缺少采集标记时显示未采集。传球地图连接出球和下一次控制的位置，缺少终点时只标起点。

球队和球员的 `passContext.crosses` 提供传中尝试、成功和未决数，传球明细 `cross` 标识单次传中。球队 `movement.shotAttempts` 含射手报名下标、出脚采样、结果、中框及多人干预。结果 `Goal`、`Held`、`Parried` 计射正，另有 `Blocked`、`OffTarget` 和 `Unresolved`。可选 `phaseIndex` 指向本队 `movement.phases`，数组下标从零起，只在该场该队报告中有效。

每个回合有 `start`、`finish`、`fromTurnover`、`shots`、`goal`、`counterAttack`。全队反击次数见 `movement.counterAttacks`。失权记录的 `opponentPhase` 指向对手回合，`shotsAgainst`、`goalAgainst`、`counterAttack` 直接给出该回合后果。详见[统计口径与样例](../grf/grf-manager-status.md#2026-12-22-射门明细传中球权回合与反击)。

球队的 `movement` 提供传球和失权明细。坐标原点为中圈，主队向正 x 进攻。`xMeters`、`yMeters` 是场地米数，`matchMs` 为比赛时钟，`physicsTick` 为物理步。请与回放的 0–100 坐标分开使用。

- `passes` 的 `start` 是出脚点，`finish` 是确认接管点。结果为成功 `Completed`、对手控制 `OpponentControl`、本人收回 `SelfRecovery`、出界 `Out`、越位 `Offside` 或未判定 `Unresolved`。仅成功时提供队友 `receiver`，后三种结果的 `finish` 为空。
- `network` 以 `passer` 和 `receiver` 为有向球员对，`completed` 为成功次数。球员与球队 `passing` 增加 `forward`（净向前大于零）、`progressive`（净向前至少 10 米）、`finalThirdEntries` 和 `boxEntries`（从区外传入）。这些计数可以重叠。
- `turnovers` 归失权方。每条提供 `lostBy`、`loss`、`recoveredBy`、`recovery` 和 `cause`。`highRecovery` 表示夺回方在对方半场取得控制。`Unknown` 表示已发生易主但无法归因，不能据此断定球员犯错。明细条数等于 `openPlayTurnovers`。

传控覆盖为 `partial`。普通接球经连续两个物理步确认，双方同时争球时保留未决传球。`contestedMs` 包括争抢及无法归属的散球时间。报告给出原始计数。展示传球成功率时用 `completed / (completed + failed)`，另列 `unresolved`。控球率用本队控制时间除以两队控制时间之和。两项分母为零时均显示未知。两队 `controlledMs` 加 `contestedMs` 等于 `openPlayMs`，均按引擎每步 10 毫秒计，不能与 90 分钟比赛时钟直接相除。未完赛、简略赛果、缺失报告和不兼容的旧报告返回 409。删除回放不影响正式报告查询。

详赛中的 `openingPlans` 保存开场方案。`pending` 是待确认草稿。场中改阵生效后，`events` 中的 `fact.MatchPlan` 直接包含整份方案，时间和顺序取同一条记录的 `clock`。按球队从后向前查找最后一次改阵，未改阵的球队使用开场方案。旧的 `plans`、`PlanApplied` 和方案内的 `effectiveAt` 已移除。

含旧 `plans` 或 `detail.players` 的详赛无法继续读取或推进。旧的嵌套经理进度、分钟时钟和回放分块格式均已停用。继续旧格式详赛请使用原程序、原库和对应的 GRF 构建。

创建时提供 `worldId`、`operationId` 和 `setup`。之后的写操作在 `write` 字段里传存档 ID、预期版本和本次操作 ID。例如：

```json
{
  "write": {
    "worldId": "club-career",
    "expectedRevision": 8,
    "operationId": "advance-to-kickoff"
  },
  "target": "2026-08-01T14:00:00Z"
}
```

请求成功后使用响应中的 `revision` 作为下一次写入的预期版本。原样重试会返回原回执。同一操作 ID 对应不同请求，或者新操作使用过时版本，都会返回 409。一次推进可以完成多次训练，每次完成都会保存自己的提交版本。

写请求的 `actor` 由认证层根据会话填入。开赛需提交双方选择，至少一队由玩家执教。改阵要求本队当前玩家任职与比赛报名时一致。训练、转会、换帅和比赛共享同一条时间轴。

## 轮换与出场

[一线队](../frontend/frontend.md#轮换与出场)的五项只读查询使用顶层 `worldId`、可选 `revision` 和 ISO 时刻 `from`、`until`，起含止不含。读取同一版本时，后续转会、完赛或训练不会改变结果。

| 请求 | 其他字段 | 统计规则 |
| --- | --- | --- |
| `GetRotationOverview` | `teamId` | 按读取版本的当前阵容、可用性和体能展示。时段只限定本队出场统计，未出场不能直接推断为伤停 |
| `GetAthleteClubHistory` | `ids` | 返回与时段相交的归属记录，保留真实起止时间，转回同一队仍可见两段 |
| `GetConditionHistory` | `ids` | 返回起点前最近的基线及区间内的体能和伤停变动。内部 `GetRevisionTimes` 批量查询版本时刻，同一时刻按提交顺序保留 |
| `GetPlayerAppearanceHistory` | `teamId`、`ids` | 按开球时刻筛选已完赛场次，`members` 结合当时队籍和冻结报名。`players` 为 `null` 表示缺个人记录，空数组表示所选球员无人报名 |
| `GetSharedPlayingTime` | `teamId`、`ids` | 选择 2 至 11 名不同球员。内部 `BuildAppearanceIntervals` 求每场最晚登场和最早离场之间的正时长区间。`sharedMs` 为这些区间的毫秒总和 |

[逐场查询](../../backend/src/main/scala/services/matches/api/GetPlayerAppearanceHistoryMessage.scala)保留替补未上和终场登场的差别。前者没有登场时刻，后者起止相同。简赛缺记录和未同时在队都从共同时间的已知样本中排除。[固定样例](../../backend/src/test/scala/services/system/RotationTest.scala)覆盖换人、红牌、转会、简赛和历史版本。

## 阵容深度与排阵建议

两项查询都传入 `worldId`、`teamId` 和可选的 `revision`。可用性取查询版本对应的生涯时刻。两项查询均不修改生涯。

- `POST /api/getsquaddepth` 另传 `formation` 和可选的 `locked`。阵型要有 11 个不同槽位、恰好一名门将，坐标范围为 0 到 100。每项锁定含 `slotId` 和 `athleteId`，槽位和球员均不可重复，球员必须可用。返回各席候选与分配结果 `slots`、同时覆盖席数 `covered`、缺口 `vacancies` 和评分依据 `assessments`。
- `POST /api/recommendlineup` 另传 `matchId`、`tacticId`、`tacticVersion` 和 `locked`，未锁定时传空数组。仅限尚未报名的参赛队，使用该队已保存的指定战术版本。返回 `lineup`、按首发顺序排列的 `starterFits` 和本位缺口 `vacancies`。对手排阵传 `coverVacancies: true`，按相关能力从剩余可用球员中补位，外场优先用非门将。临时补位保留缺口标记。可用人数不足时返回实际人数。

[位置评分](../../backend/src/main/scala/services/athlete/api/EvaluatePositionSuitabilityMessage.scala)是内部查询，批量使用已读取的球员。位置适应程度未记录时评分为空，明确为零时评分为零。其余按百分制适应程度的 70% 加三项相关能力均值的 30% 计算，能力值先换算为百分制，最后四舍五入。例如中卫采用防守站位、站立抢断和头球。该分数只用于选人。

[首发分配](../../backend/src/main/scala/services/squad/utils/DepthRules.scala)保留锁定选择。其余球员一人最多占一席，优先让正分人选覆盖尽可能多的位置，再最大化总分。锁定非本位球员仍会提示该位置缺人。[替补选择](../../backend/src/main/scala/services/matches/utils/LineupRecommendations.scala)最多取 12 人，优先留一名门将，其余从外场球员中按阵型内最高适配分降序选择。正式报名时由 `StartMatchMessage` 重新校验。

## 战术数据

「战术演练」提供两条认证只读 POST。`/api/findtriggerexample` 接受完整战术板和可选优先规则，找出一个示例局面。`/api/previewtacticrehearsal` 接受原战术板、局面及双方试排，调用比赛服务返回起点规则判定和 GRF 实际采样。耗时推演在两次短事务之间执行，完成后复核登录和版本。见[演练接口及调用示例](../tactics/tactics-api-design.md#战术演练接口)。

[tactics](../../backend/src/main/scala/services/tactics) 独立注册[战术路由](../../backend/src/main/scala/services/tactics/routes/TacticRoutes.scala)，通过 [InitializeTacticsMessage](../../backend/src/main/scala/services/tactics/api/InitializeTacticsMessage.scala) 维护原有 `tactic_versions` 表。沿用同一 Scala 进程、数据库连接和时间轴事务。比赛和训练调用 [GetTacticMessage](../../backend/src/main/scala/services/tactics/api/GetTacticMessage.scala) 读取指定版本。战术服务的 `FormationPoint` 表示阵型基准点，比赛服务的 `PitchPoint` 表示场上坐标。两者仍以 x 和 y 传输。

战术由 id、version、formation、instructions 和 entries 组成。entries 保留多条有 ID 的教练原话、规则和人数上限。保存和预览的 draft 必须显式包含 entries，传空数组表示清空条目。见[实际使用与诊断](../tactics/grf-directives.md)。阵型固定 11 个有序槽位。槽位示例为 `{"id":"RB","position":"FullBack","point":{"x":38,"y":86}}`，同一套战术后续版本保持槽 ID 和顺序。坐标范围 0–100。16 个 GRF 指令均为 0–1 的数值，包含两端。默认值如下。

```json
{
  "defenseWidth": 0.70, "offenseDepth": 0.34,
  "offenseWidth": 0.74, "defenseDepth": 0.30,
  "offenseOwnHalf": 0.50, "defenseOwnHalf": 0.50,
  "offenseMidfieldFocus": 0.88, "defenseMidfieldFocus": 0.96,
  "offenseMidfieldFocusStrength": 0.50, "defenseMidfieldFocusStrength": 0.50,
  "offenseSideFocusStrength": 0.88, "defenseSideFocusStrength": 0.16,
  "offenseMicroFocusStrength": 0.92, "defenseMicroFocusStrength": 0.96,
  "dribbleCenterMagnet": 0.72, "dribbleOffensiveness": 0.50
}
```

通过 `POST /api/getteamtactics` 查询球队战术，用 `POST /api/gettactic` 读取指定版本。完整草稿 draft 含 formation、全部 16 项 instructions 和 entries。新建用 `{Create: {id, draft}}`，修订用 `{Revise: {id, baseVersion, draft}}`。baseVersion 取当前方案版本。用 `POST /api/previewtactic` 检查 proposal，确认后用新操作 ID 和同一提案调用 `POST /api/savetactic`。服务端分配版本，首版为 1。旧的 tactic 入参已移除，原有存储和读取格式保留。

[战术版本历史](../../backend/src/main/scala/services/tactics/api/GetTacticHistoryMessage.scala)使用 `POST /api/gettactichistory`。首请求传 `worldId`、可选的生涯 `revision`、`teamId`、`tacticId` 和 `limit`（1–100）。返回 `{at, entries, nextBeforeVersion}`，按战术版本降序排列。各项含 `version`、保存时的 `revision` 与 `coachId`，开局默认方案的教练为 null。

翻页沿用相同生涯、球队和战术，以首个响应的 `at.revision` 作为 `revision`，将 `nextBeforeVersion` 传给 `beforeVersion`，只读取比它更早的版本。返回 null 时结束。游标须为正整数，越过最早版本返回空页。首次查询时，战术不存在、尚不可见或球队不符均返回 404。按版本号读取详情仍用 `/api/gettactic`。

[首期五个接口与请求示例](../tactics/tactics-api-design.md#首期的五个新增接口)均走已认证的 POST。查询编辑能力用 `/api/gettacticcapabilities`，分项翻译用 `/api/translatecoachtactic`，整套检查用 `/api/previewtactic`，假设局面用 `/api/previewboardsituation`，已保存版本的本场名单检查用 `/api/previewmatchplan`。翻译依赖共享 AI 服务，返回 `{at, items}`，其中[每项含一段原话和对应结果](../tactics/coach-tactics.md#codex-的职责)。五项操作均不提交时间轴。

`offense` 和 `defense` 分别控制进攻和防守。Width 调整横向宽度，Depth 调整前后跨度，OwnHalf 越大越偏本方球门。MidfieldFocus 越大中场越靠前，MidfieldFocusStrength 调整影响强度。SideFocusStrength 增加纵向重心对控球态势的权重，MicroFocusStrength 增加向局部比赛焦点靠拢的程度。两个盘带参数分别控制向中路靠拢和向球门推进的倾向。它们都是球队输入，实际位置还受角色、球权和比赛局面影响。

保存新版本不会自动改变正在进行的比赛。赛中通过 `POST /api/changematchplan` 选择战术版本，再由 `POST /api/advancematch` 确认窗口。双方均按完整指令核对引擎回执。通过 `POST /api/findmatchplanuses` 批量查询指定战术版本在各场的生效时间、赛前报名和待确认调整。查询固定生涯版本，读取比赛快照和正式调整事件，无需回放文件。

旧双坐标、位置职责和指令枚举不能直接加载。请用独立库新开局，原库留给原版本读取。

开局使用 [PrepareTacticsMessage](../../backend/src/main/scala/services/tactics/api/PrepareTacticsMessage.scala) 在生涯版本 0 为每队创建第 1 版默认战术。[SaveTacticMessage](../../backend/src/main/scala/services/tactics/api/SaveTacticMessage.scala) 校验生涯所有者及球队当前玩家任职，通过时间轴提交。保存战术传入 `write`、`teamId`、`proposal`。查询指定版本时在球队查询参数外提供 `tacticId` 和 `version`。详见[战术方案](../tactics/grf-tactics-implementation-plan.md)。

## 导入真实英超开局

使用本地密钥，通过 `backend/tools/download_premier_league_squads.py` 下载 20 队的阵容。以所选开局日期的积分表 CSV 和 openfootball 赛程 JSON 作为另外两项输入，用 `build_premier_league_opening.py` 生成开局。个人初值使用 [22 项能力估算和导入流程](../overview/initial-player-ratings.md)，生成时需要传入 --ratings。工具的参数可通过 `--help` 查看。开局数据存放在已忽略的 `backend/data/import/`。

从 `backend/` 保存开局到默认 SQLite 数据库：

```shell
sbt "runMain services.system.ImportPremierLeague data/import/individual-opening.json"
```

`StartImportedCareerMessage` 验证所选球队后，从数据库为新账号建立独立生涯。积分榜以前置积分为基数，只累加存档里的新赛果。导入器校验 20 支球队及全季 380 场的区间总量。本次使用 API-Football 的当前阵容、截至 2026 年 12 月 3 日的积分表和 openfootball 后续赛程。未来开球时间以数据源公布的时间为准，可能随现实改期。游戏能力值、球队目标和未提供的身体状态由游戏模型初始化。[阵容接口](https://www.api-football.com/news/post/how-to-get-all-data-from-a-league-with-api-football) · [积分表，维基百科，CC BY-SA 4.0](https://en.wikipedia.org/wiki/2026%E2%80%9327_Premier_League#League_table) · [赛程，openfootball](https://github.com/openfootball/football.json/blob/master/2026-27/en.1.json)

### 一线队球衣号码

2026/27 英超开局使用[俱乐部号码表](../../backend/src/main/resources/shirt-numbers-2026.json)。数据来自本地 API-Football 名单和 2026 年 11 月身价快照，按球队与球员 ID 匹配。部分青年队重号按[英超赛季号码公告](https://www.premierleague.com/en/news/4725682/all-20-premier-league-clubs-squad-numbers-for-202627-season)、[曼联名单](https://www.premierleague.com/en/clubs/1/manchester-united/squad)等球队资料核对。备齐开局、球队名单和身价压缩包后，在 backend 目录执行 `python3 tools/build_shirt_numbers.py` 可重建这份参考表。

`GetRegisteredSquadMessage` 在 `SquadAt.shirtNumbers` 返回球员 ID、球衣号和是否由游戏分配。未核实的重号和缺号由游戏从空号中分配，先用 40–99，再用 1–39。转入英超时优先选择该球员在目标队的参考号码，其次尝试保留原队可用的号码。新号码随这次登记保存。已有生涯无需重新导入。只有 20 支可执教球队配置了号码表。

比赛报名时将号码保存在 `MatchPlan.shirtNumbers`，赛后回放读取本场开场名单。老比赛缺少该字段时保留未知。GRF 的报名下标、阵型槽位和战术引用均保持原义。

## 导入引援资料

`squad` 服务的 `recruitment_clubs` 和 `recruitment_roster_players` 保存西甲、意甲、德甲和法甲的球队与名单。球队记录包含联赛、赛季、球队编号和阵容采集日期。名单记录包含球员编号、姓名，以及来源有提供的年龄、位置大类和球衣号码。球员沿用英超开局所用的 `api-football-<编号>` 身份格式。后续引援查询可按赛季、联赛和球队编号关联两张表。新生涯的可选范围仍由完整开局数据决定。

从 `backend/` 下载并导入，日期改为实际采集日。用同一个日期重新运行下载命令会复用已下载的阵容。

```powershell
python -B tools/download_recruitment_squads.py --date 2026-12-11 --key-file ../API_football.md
sbt "runMain services.system.ImportRecruitmentSquads data/import/recruitment-2026-2026-12-11/squads.json"
```

2026–27 赛季参赛球队取自 openfootball，阵容取自 API-Football 的当前名单接口。`SquadImport` 描述导入文件，其中的球队编号来自 API-Football，球员编号沿用领域层的 `AthleteId`。导入器在一个事务内按赛季和联赛更新名单，并保留采集日期较新的已导入资料。下载缓存、密钥和本地数据库按项目约定由 Git 忽略。 [参赛球队数据](https://github.com/openfootball/football.json/tree/master/2026-27) · [当前阵容接口](https://www.api-football.com/news/post/football-players-squads)

## 当前范围

首次推进前可在报名名单内调整首发。开球后由 GRF 记录实际出场区间、牌和体能。临场调整先写入草稿，死球和中场停窗时读取 `detail.windowId` 以及待执行的重启类型 `restart`。下次推进用 `confirmWindow` 确认。操作顺序见[经理协议](../grf/grf-manager-status.md)。

`events` 保存进球、犯规、出牌、换人、战术生效和半场、终场事件。原生射门计入正式报告，不生成触球。时钟只保存 `matchTimeMs` 与 `sequence`，公开事件序号不含原生统计事件。球员实际出场看 `playerStates` 中的 `enteredMs`。赛前该数组为空，报名信息在 `openingPlans`。首发、球队与出场时长由 `getmatchplayers` 按版本返回。已上场但时长为零的球员有 `enteredMs`，未上场的球员没有。场内体能和牌数保留 GRF 回执值。

`advancematch` 的 `recordPlayback` 默认关闭。设为 true 时仅为本次推进采样，间隔为 5000 比赛毫秒，另保留开场、窗口确认和停点的原生采样。坐标与比赛状态分表、同事务写入。球员编号映射为生涯 ID，坐标换算到球场 0–100 展示坐标系，球出界时允许越界。

`POST /api/getmatchplayback` 接收 `worldId`、`matchId`、`afterRevision` 和 `throughRevision`，按左开右闭版本区间读取。每帧返回 `clock`、二维坐标 `ball`、可选高度 `ballHeight` 和 `players`。按返回顺序播放，窗口前后可能同毫秒，不能仅按毫秒去重。未采样的区间返回空数组。

`getrelationships` 返回 `teamId、from、to、score`。同一球队每个方向只允许一条记录，禁止指向自己，整数范围 −100 到 +100。客户端和服务端需同时更新。

启动时从 `relationship_versions` 向 `relationship_scores` 补齐缺失版本，保留原表。旧分数优先，包括 0 分。只有标签时，跟从、指导和信任取 +10，竞争和个人冲突取 −20，不信任和纪律摩擦取 −10，其他已知负面标签取 −5。多个候选取绝对值最大者，平局取较低分。未知标签会报错。

通过 `TalkToPlayerMessage` 可以主动向本队球员发消息。[球员回复](ai-service.md#更衣室私聊)通过共享 Codex 服务生成。教练任职、球员、时间、双方原文、发起方和回复来源随版本保存，使用 `GetConversationsMessage` 查询。

## 球队会议与赛前态度

- `HoldTeamMeeting` 接收 `write`、`teamId`、`topic`、`opening`、`participants` 和以请求 ID 为键的 `decisions`。检查当前任期和至少两名不同的在队球员。会议占 15 分钟，不能跨越本队开球、训练结算或与本队训练重叠。纪要、选中的来信答复、关系、事件和时间一起提交。会议 ID 取写入纪要的版本号。只存议题、发言、按参会顺序的回应及决定，不复制私聊原文。
- `GetTeamMeetings` 按球队和读取版本返回当时玩家任期的纪要，最近的在前。支持可选的 `participant`、`from` 和 `until`，按开始时间左闭右开筛选。当前承诺进度按请求 ID 关联同版本来信。
- `GetMatchMotivation` 接收 `teamId` 和非空的在队球员集合 `candidates`，可指定本队待赛的 `matchId`。按查询版本取本任期最近四场连续详赛。至少三次首发加 15，连续两次有机会上场却未上场减 20，机会证据不足不扣分。来信在第三次机会后仍未答复再减 10。加上对教练的评分后限制在 −100 至 +100。仅作只读预估。

## 球员来信与承诺

- `GetPlayerRequests` 接收 `worldId`、可选 `revision` 和 `teamId`，返回当时玩家教练任期的来信、引用场次、回复、核验记录和本次分数变化。与 `GetConversations` 一样按完整任职记录隔离。比赛时间使用毫秒，`bestMs` 记录承诺后单场最长时间。
- `RespondToPlayerRequest` 接收 `write`、`teamId`、`requestId` 和 `reply`。答复值为 `Explain`、`Decline` 或 `Promise`。只接受在队球员发给当前玩家教练的待回复来信。写入固定答复原文、来信版本、关系和生涯事件，共用一次事务与操作回执。沿用私聊 3 分钟的日历规则。
- [赛后核验](../../backend/src/main/scala/services/dressingroom/api/ReviewMatchParticipationMessage.scala)读取同一任期的连续详赛。用报名记录和开球时的队籍、伤停判断机会，未报名且无可用证据时跳过。连续两次未获得实际时间触发来信。未回复时新证据追加到同一封信，按第 3、6、9 次等条件触发原有球员反应。获得正时长后未答复的诉求撤回。已答复的同一轮诉求不会重复发起。
- 承诺核验只计答复后的有效机会。单场至少 1,800,000 毫秒即兑现，否则第二次机会后判失约。[评分](../../backend/src/main/scala/services/dressingroom/api/EvaluateConversationImpactMessage.scala)由后端依据前后状态计算，限制在 −100 到 +100。明细见[球员来信与承诺](../frontend/frontend.md#球员来信与承诺)。`ClosePlayerRequests` 由转会与换帅流程调用，终止待回复和待兑现事项，既有分数不变。
- `player_requests` 逐封按版本追加，`PlayerRequestChanged` 记录状态与实际分数变化。手动补录和模型生成的自由文本不能提交分值或承诺。没有自动改首发、换人或 GRF 行为。

## 生涯日历和比赛时钟

[ReadAt.instant](../../backend/src/main/scala/services/timeline/objects/ReadAt.scala) 用 `java.time.Instant` 表达生涯时刻。SQLite 的 `timeline_head` 保存当前时刻的秒和纳秒，版本表保留历史。同一时刻允许多个版本。比赛内部 `MatchClock.matchTimeMs` 由引擎推进。

[TimelineCommand](../../backend/src/main/scala/services/timeline/objects/TimelineCommand.scala) 定义对话及财务操作耗时。[ActivityTime](../../backend/src/main/scala/services/timeline/api/ActivityTime.scala) 在业务写入后、操作回执保存前结算日历。同一事务可包含多次版本变更，重试按操作 ID 返回最终回执。每个 WriteStep.base 指向上一步，Operation.Pending.base 指向整个操作开始时的版本。正式比赛报告版本指向终场事件，回执版本还包含日历推进和其他队简赛。

[前端日历](../../frontend/src/layouts/advanceCalendar.ts) 在手动推进和演练成功后按最近训练及开球时间选择目标。GRF 演练预览接口仍是只读，页面另外提交日历操作。
