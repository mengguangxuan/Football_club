# 足球俱乐部 Scala 后端

在 `football/backend` 下用 JDK 21 和 sbt 运行：

```shell
sbt run
sbt "Test / runMain services.system.FootballBackendSmoke"
```

## 分层测试

[统一入口](../backend/src/test/scala/services/system/FootballBackendSmoke.scala)依次运行以下三层，任一层失败就停止。日常修改可单独运行前两层，均无需启动 GRF。

| 层次 | 测试内容 | 运行命令 |
| --- | --- | --- |
| 单元 | 使用固定输入检查编解码、排赛与开赛条件、传球、助攻和控球关系，无需数据库 | `sbt "Test / runMain services.system.FootballUnitTests"` |
| 集成 | 分别使用临时 SQLite 数据库验证更衣室反馈、旧存档分析和账号开局 | `sbt "Test / runMain services.system.FootballIntegrationTests"` |
| 完整流程 | 前两层通过后，再验证生涯开局、训练、GRF 比赛、赛后数据、回放存储和跨赛季操作 | `sbt "Test / runMain services.system.FootballBackendSmoke"` |

## 服务启动配置

服务默认监听 `127.0.0.1:8080`。可以用 `sbt "run 8081"` 改端口，用环境变量 `FOOTBALL_DB_PATH` 指定 SQLite 文件。默认使用 `data/football.sqlite3`。账号各自持有一个单人生涯存档。俱乐部目录在启动时从 `club-catalog.json` 导入 SQLite，包含五大联赛各四家俱乐部。

## 服务边界

| 服务 | 对象和 API 的归属 |
| --- | --- |
| `career` | 生涯存档、赛季、积分榜、日历推进、时间轴和真实开局导入 |
| `matches` | 比赛排期、战术版本、本场名单和换人、比赛推进、赛果和回放 |
| `training` | 安排训练、训练参与和到期结算 |
| `dressingroom` | 谈话、队内关系、出场反馈和球员主动行动 |
| `squad` | 球队、球员、教练、时点阵容和可用状态，以及转会与任命 |

各服务注册自己的对外 API，由 `system/Main.scala` 合并。推进日历时由 `career` 校验比赛日边界，调用 `training` 结算到期训练。`matches` 通过 `squad` 查询名单资格，并调用 `dressingroom` 处理赛后反应。公开请求路径和 JSON 结构沿用原格式，各服务仍在同一进程中使用同一个 SQLite 事务保存生涯变化。

## 详细比赛引擎

比赛操作由 [matches/api](../backend/src/main/scala/services/matches/api) 中各消息的 `plan` 组织。例如，[开赛](../backend/src/main/scala/services/matches/api/StartMatchMessage.scala)读取双方名单、校验阵容并创建比赛状态，[推进](../backend/src/main/scala/services/matches/api/AdvanceMatchMessage.scala)调用 GRF、处理终场结算并保存回放。`FixtureRules` 和 `LineupRules` 提供赛程、阵容和换人校验等纯函数。

新开球的详细比赛默认使用 Google Research Football（GRF）。Scala 在后台调用无界面的 Python 进程。GRF 使用双方的开球布阵和位置角色，由内置 AI 操控球员。部署和冒烟测试都需要可运行的 GRF 环境。

将 [GRF 源码](https://github.com/google-research/football) 克隆到 `backend/football/`。已验证的上游提交为 `3d9e754720a95621bba6475c4d3b0d56fe919014`。在 Ubuntu 24.04 或对应的 WSL 发行版中，安装 `build-essential cmake ninja-build python3-dev python3-venv libboost-all-dev libgl1-mesa-dev libsdl2-dev libsdl2-image-dev libsdl2-ttf-dev libsdl2-gfx-dev`，然后在 `backend/` 下运行 `bash tools/build_grf_linux.sh`。脚本默认将引擎装入 Linux 用户目录下的 `touchline-grf`。

构建脚本会对引擎的构建副本应用 [比赛事实采集补丁](../backend/tools/grf_facts.patch)。旧版 GRF 仍可推进比赛。重跑构建脚本可启用完整采集和冒烟测试。使用 GRF 虚拟环境的 Python 从 `backend/` 运行 `python -B tools/test_grf_match.py` 可检查归属和延迟判罚。

在 Windows 上从 PowerShell 启动 Scala 时，设置下列环境变量。将 `<用户>` 替换为 WSL 的用户名。

```powershell
$env:FOOTBALL_GRF_WSL_DISTRO = 'Ubuntu-24.04'
$env:FOOTBALL_GRF_PYTHON = '/home/<用户>/touchline-grf/venv/bin/python'
sbt run
```

使用原生 Python 环境时，只需将 `FOOTBALL_GRF_PYTHON` 指向装有 GRF 的解释器。继续未踢完的比赛时应使用相同的 GRF 版本。一次推进在同一个数据库事务中保存赛况、追加回放并更新续跑状态。每场进行中的 GRF 比赛只保留一份原生续跑状态，终场后释放。旧引擎的赛果和回放仍可查询。尝试推进旧引擎的未完场比赛会返回明确的状态错误。

## API

`GET /health` 用于检查服务。业务请求使用 `POST /api/<name>` 和 `application/json`。路由名从消息类型去掉末尾的 `Message` 再转小写，例如 `GetMatchMessage` 对应 `/api/getmatch`。时间使用 ISO 8601，ID 在 JSON 中用字符串表示。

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
| 查询当前状态、历史帧、比赛回放和积分 | `GetWorldMessage`、`GetWorldAtTimeMessage`、`GetWorldHistoryMessage`、`GetMatchMessage`、`GetStandingsMessage` |
| 传球结局、得分关系 | `GetPassOutcomesMessage`、`GetScoringRelationsMessage` |
| 控球回合、失权及其后果 | `GetPossessionsMessage`、`GetTurnoversMessage` |
| 跑动与热图、传球网络 | `GetPlayerMovementMessage`、`GetPassingNetworkMessage` |
| 球员统计、球队统计 | `GetPlayerMatchStatsMessage`、`GetTeamMatchStatsMessage` |
| 综合报告、兼容旧版球员统计 | `GetMatchReportMessage`、`GetMatchAnalysisMessage` |

各查询的筛选字段、响应类型及调用关系见[赛后查询分层](match-statistics.md#赛后查询分层)。

`POST /api/getmatchreport` 接收 `worldId`、`matchId`，一次返回球员统计 `players`、按主客队排列的控球 `possession` 和球队分析 `teams`。区域、接球位置、门将组织、失权后果和运动采样见[赛后统计口径](match-statistics.md)。每队返回控球回合数 `periods`、回合累计引擎步数 `steps` 和运动战失权次数 `turnovers`。缺少连续控球观测时 `possession` 为空数组。球员的 `passLosses` 和 `interceptions` 还要求全场采集触球，否则返回 `null`。详见[判定规则](match-field-types.md#4从直接控制到连续回合)。

`POST /api/getmatchanalysis` 接收 `worldId` 和 `matchId`，按出场球员返回统计。进球只计已记录进球者的事件。全场启用了射门采集时，未射门的球员返回 0。只有部分时段启用时，返回已记录的次数，其余球员返回 `null`。热图是 6 行、10 列的站位样本数量，坐标和回放一致。缺少完整回放时按每分钟至多一帧取关键帧。只有赛果的场次返回空列表，未完赛返回 409。

`keyPasses` 统计直接创造队友射门的最后一传，`assists` 统计其中该脚射门直接得分的次数。[判定规则](match-field-types.md#用组合构造助攻)要求完整回放包含比赛阶段和控球观测。全场同时启用触球和射门采集时，未形成关键传球返回 0。助攻返回 0 还要求该队所有进球归属已知。采集范围不完整或未知时，只返回已确认的正数，其余为 `null`。`contactTrackingComplete` 由各半场的原生采集能力共同决定，旧存档允许缺失。

`passing` 返回[传球结果](match-field-types.md#从传球构造接球关系)汇总。总次数 `attempts` 等于 `completed`、`opponentControl`、`outOfPlay`、`returnedToPasser`、`unresolved` 五项之和。成功率为 `completed / (attempts - unresolved)`，分母为零时无定义。`connections` 按实际接球队友汇总，包含 `receiver` 和 `count`，次数之和等于成功次数。缺少完整回放、比赛阶段或控球观测时返回 `null`。采集覆盖不明时仅对有明确传球记录的球员返回汇总。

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

请求成功后使用响应中的 `revision` 作为下一次写入的预期版本。原样重试会返回原回执。同一操作 ID 对应不同请求，或者新操作使用过时版本，都会返回 409。一次推进可以完成多次训练，每次完成都会保存自己的时间轴帧。

Scala 领域层将执教存档的状态和历史称为 `CareerState`、`CareerSnapshot` 和 `CareerTimeline`。已发布的 API 路径、`worldId` 等 JSON 字段及 SQLite 存档格式继续沿用。

## 战术数据

以下是 `SaveTacticMessage` 中 `tactic.instructions` 的示例：

```json
{
  "inPossession": { "passing": "Short", "focus": "Right" },
  "outOfPossession": { "block": "Mid", "pressing": "WideReception" },
  "transition": { "onRegain": "Counter", "onLoss": "Regroup" },
  "mentality": "Balanced",
  "width": "Standard",
  "adaptToScore": true
}
```

同一槽位可以分别保存有球和无球职责。例如 `{"slotId":"rb","inPossession":"Overlap","outOfPossession":"Cover"}`。有球与无球各有基准站位。回放记录引擎模拟后的实际坐标，历史回放中的逼抢等事件仍可读取。

攻防心态、阵型宽度和比分调整保存在战术版本里，默认值分别为平衡、标准和关闭。当前 GRF 接口读取阵型和位置角色，球队战术指令的映射待接入。[Google Research Football 代码来源与许可](licenses/google-research-football.md)

旧战术数据读取时会映射为新结构。例如原来的 `Wide` 读取为混合传球与偏重两翼，原来的 `HighPress` 读取为高位阵线与接球时逼抢。旧的单项位置职责也有对应映射。既有比赛回放使用此前已保存的事件和坐标。

## 导入真实英超开局

使用本地密钥，通过 `backend/tools/download_premier_league_squads.py` 下载 20 队的阵容。以所选开局日期的积分表 CSV 和 openfootball 赛程 JSON 作为另外两项输入，用 `build_premier_league_opening.py` 生成开局。两个工具的参数可通过 `--help` 查看。开局数据存放在已忽略的 `backend/data/import/`。

从 `backend/` 保存开局到默认 SQLite 数据库：

```shell
sbt "runMain services.system.ImportPremierLeague data/import/premier-league-2026-12-04.json"
```

`StartImportedCareerMessage` 验证所选球队后，从数据库为新账号建立独立生涯。积分榜以前置积分为基数，只累加存档里的新赛果。导入器校验 20 支球队及全季 380 场的区间总量。本次使用 API-Football 的当前阵容、截至 2026 年 12 月 3 日的积分表和 openfootball 后续赛程。未来开球时间以数据源公布的时间为准，可能随现实改期。游戏能力值、球队目标和未提供的身体状态由游戏模型初始化。[阵容接口](https://www.api-football.com/news/post/how-to-get-all-data-from-a-league-with-api-football) · [积分表，维基百科，CC BY-SA 4.0](https://en.wikipedia.org/wiki/2026%E2%80%9327_Premier_League#League_table) · [赛程，openfootball](https://github.com/openfootball/football.json/blob/master/2026-27/en.1.json)

## 导入引援资料

`squad` 服务的 `recruitment_clubs` 和 `recruitment_roster_players` 保存西甲、意甲、德甲和法甲的球队与名单。球队记录包含联赛、赛季、球队编号和阵容采集日期。名单记录包含球员编号、姓名，以及来源有提供的年龄、位置大类和球衣号码。球员沿用英超开局所用的 `api-football-<编号>` 身份格式。后续引援查询可按赛季、联赛和球队编号关联两张表。新生涯的可选范围仍由完整开局数据决定。

从 `backend/` 下载并导入，日期改为实际采集日。用同一个日期重新运行下载命令会复用已下载的阵容。

```powershell
python -B tools/download_recruitment_squads.py --date 2026-12-11 --key-file ../API_football.md
sbt "runMain services.system.ImportRecruitmentSquads data/import/recruitment-2026-2026-12-11/squads.json"
```

2026–27 赛季参赛球队取自 openfootball，阵容取自 API-Football 的当前名单接口。`SquadImport` 描述导入文件，其中的球队编号来自 API-Football，球员编号沿用领域层的 `AthleteId`。导入器在一个事务内按赛季和联赛更新名单，并保留采集日期较新的已导入资料。下载缓存、密钥和本地数据库按项目约定由 Git 忽略。 [参赛球队数据](https://github.com/openfootball/football.json/tree/master/2026-27) · [当前阵容接口](https://www.api-football.com/news/post/football-players-squads)

## 当前范围

开球后首次推进前可以在原报名名单内互换首发和替补，不占换人名额。已有零分钟正式换人记录的旧比赛沿用原换人限制。上场时间按方案有效区间累计，只有正时长计入实际出场，首发扣 12 点体能，替补出场扣 7 点，未出场不扣。详见[本场球员视图](match-field-types.md)。

每次请求推进至下一个半场边界。开球后第一次到第 45 分钟，保存中场续跑快照，可换人。第二次到第 90 分钟，清除快照。旧存档按当前时间推进到中场或终场。GRF 在内部逐步推进，完整回放按比赛时间每 5 秒采样一次，关键帧还会记录整分钟、进球、射门、犯规和出牌的采样点。前端通过 `getmatchplayback` 按需读取追加的回放片段。开球布阵用于初始化球员站位和角色，临场换人替换该位置对应的名单球员。球队战术指令和个体能力目前还未映射到 GRF。其他比赛可以直接结算赛果。接着登记另一届赛事即可延续存档。

详细比赛的 `events` 通过 `Timed[TimelineFact]` 输出，字段为 `clock`、`fact` 和可选的 `engineStep`。旧 `action` 在读取时转换。引擎步号表示收到信号的公开观测步，不能据此推断引擎内部精确触球时刻。帧中球的位置由 `ball.position` 提供，另有球高和每引擎步运动分量。帧的 `control` 缺失表示未采集，控制人为空表示该次观测未指定人。球员运动使用与位置相同的横纵坐标比例。旧二维帧仍可读取。前后端需要同步更新。

原生 `take_facts` 每步按发生顺序交出触球、传球、射门、进球和裁判记录，读取后清空。位置取自触球时刻，传球目标是出脚时的意向队友。持续抱球不重复计数。旧引擎可回退到 `take_shots` 或仅记录比分变化。

进球归属由 `Goal.credit` 区分正常进球、乌龙和未知。以比分增量校验归属，缺少进球者时只记得分队。明确的射门指令实际触球时，GRF 记录一次 `Shot`，按当时生效的阵容归属到球员，并在对应的 5 秒回放采样点保存关键帧。明确的射门范围包括常规射门和点球。GRF 尚未记录三维射门目标。旧回放中的 `TeamGoal` 和 `Shoot` 在读取时转换，保留已有的球员和目标信息。

通过 `TalkToPlayerMessage` 可以主动向本队球员发消息。后端用本地规则生成回复，保存教练任职、球员、时间、双方原文和发起方。谈话可从生涯状态中的 `conversations` 读取。Codex 球员反应、电脑自动排阵、合同财务和自动生成赛程属于后续工作。
