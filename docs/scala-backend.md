# 足球俱乐部 Scala 后端

在 `football/backend` 下用 JDK 21 和 sbt 运行：

```shell
sbt run
sbt "Test / runMain services.system.FootballBackendSmoke"
```

服务默认监听 `127.0.0.1:8080`。可以用 `sbt "run 8081"` 改端口，用环境变量 `FOOTBALL_DB_PATH` 指定 SQLite 文件。默认使用 `data/football.sqlite3`。账号各自持有一个单人生涯存档。俱乐部目录在启动时从 `club-catalog.json` 导入 SQLite，包含五大联赛各四家俱乐部。

## API

`GET /health` 用于检查服务。业务请求使用 `POST /api/<name>` 和 `application/json`。路由名从消息类型去掉末尾的 `Message` 再转小写，例如 `GetMatchMessage` 对应 `/api/getmatch`。时间使用 ISO 8601，ID 在 JSON 中用字符串表示。

注册与登录调用 `RegisterMessage` 或 `LoginMessage`，传入 `username`、`password`，取得账号资料与会话令牌。公开的 `ListClubsMessage` 返回可选俱乐部。已登录的请求带 `Authorization: Bearer <token>`。新账号通过 `ChooseClubMessage` 提交一次 `clubId`，再以账号 ID 作为 `worldId` 创建自己的存档。路由校验存档归属和初始执教球队。用 `GetAccountMessage` 读取账号资料，用 `LogoutMessage` 撤销当前会话。

| 操作 | API 消息 |
| --- | --- |
| 创建存档，登记球员、球队、教练和初始归属 | `CreateWorldMessage` |
| 新增赛季，保存战术版本，安排比赛 | `AddSeasonMessage`、`SaveTacticMessage`、`ScheduleMatchMessage` |
| 安排训练，推进日历到下一场开球 | `ScheduleTrainingMessage`、`AdvanceWorldMessage` |
| 开赛，调整用人和布阵，推进详细比赛 | `StartMatchMessage`、`ChangeMatchPlanMessage`、`AdvanceMatchMessage` |
| 直接结算一场赛果 | `ResolveMatchSummaryMessage` |
| 调整球员归属、教练任职，记录一次谈话 | `TransferAthleteMessage`、`AppointCoachMessage`、`RecordConversationMessage` |
| 查询当前状态、历史帧、比赛回放和积分 | `GetWorldMessage`、`GetWorldAtTimeMessage`、`GetWorldHistoryMessage`、`GetMatchMessage`、`GetStandingsMessage` |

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
  "transition": { "onRegain": "Counter", "onLoss": "Regroup" }
}
```

同一槽位可以分别指定有球和无球职责。例如 `{"slotId":"rb","inPossession":"Overlap","outOfPossession":"Cover"}`。有球与无球各有基准站位，回放记录该回合角色实际移动后的坐标。逼抢会产生 `Pressure` 事件。夺回球权后会尝试一段转换，对手此时应用丢球后的指令。

旧战术数据读取时会映射为新结构。例如原来的 `Wide` 读取为混合传球与偏重两翼，原来的 `HighPress` 读取为高位阵线与接球时逼抢。旧的单项位置职责也有对应映射。既有比赛回放使用此前已保存的事件和坐标。

## 当前范围

详细比赛按 15 分钟为一个结算步，回合和二维回放共用同一组事件。详细开赛由调用方提交双方比赛方案。其他比赛可以直接结算赛果。接着登记另一届赛事即可延续存档，球员、球队、教练和已记录的历史仍可查询。

更衣室目前保留教练任职、球员、谈话时间和双方原文。谈话可从世界状态中的 `conversations` 读取。理解谈话含义和生成球员反应的 Codex 服务、电脑自动排阵、合同财务和自动生成赛程属于后续工作。
