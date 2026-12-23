# 后端 API 与类型审查

审查日期为 2026-12-11，代码基线为 `2d173c0`。以玩家能完成的操作检查 API，以独立的业务含义检查类型。沿用用户确认的原则，能用已有类型表达的数据就复用，导入和 HTTP 专用的数据结构放在 `objects/apiTypes/`。

## 当前数量

| 服务 | API 消息 | 已注册 HTTP 路由 | `objects/` 中的类型定义 |
| --- | ---: | ---: | ---: |
| `accounts` | 7 | 6 | 7 |
| `career` | 9 | 8 | 15 |
| `dressingroom` | 6 | 3 | 11 |
| `matches` | 10 | 8 | 37 |
| `squad` | 4 | 2 | 22 |
| `training` | 2 | 1 | 7 |
| **合计** | **38** | **28** | **99** |

消息按各服务 `api/` 下的 `*Message.scala` 统计。HTTP 路由按服务注册表统计，健康检查另计。类型数包含 ID、枚举、嵌套的导入记录及响应结构。一条开赛 API 就会使用阵容、战术、比赛时钟和比赛状态。后端内部还通过 `GetSquadAt` 等消息协作。 [课程约定](../../AGENTS.md) · [HTTP 注册入口](../../backend/src/main/scala/services/system/Main.scala)

前端有 23 个与路由同名的调用器。下面五个路由已经实现，前端暂未提供对应的调用器或入口。

| 路由 | 用途 |
| --- | --- |
| `GetMatchMessage` | 按场次读取比赛，可指定生涯版本。 |
| `GetWorldAtTimeMessage` | 按游戏时间读取生涯。 |
| `GetWorldHistoryMessage` | 分页读取生涯时间轴。 |
| `TransferAthleteMessage` | 调整生涯内球员的球队归属。 |
| `AppointCoachMessage` | 更新生涯内球队的教练任职。 |

前端当前通过 `GetWorld` 取得比赛、球员和训练数据。独立页面需要按对象或时点读取时，可优先接已有路由。 [比赛路由](../../backend/src/main/scala/services/matches/routes/MatchRoutes.scala) · [生涯路由](../../backend/src/main/scala/services/career/routes/CareerRoutes.scala) · [阵容路由](../../backend/src/main/scala/services/squad/routes/SquadRoutes.scala)

## 玩家操作的缺口

| 操作 | 现状 | 可复用的数据结构 |
| --- | --- | --- |
| 查询四个联赛的球队阵容 | 名单已在 SQLite 中，后端只有导入流程。可以先提供按联赛和球队查询名单的入口。 | 使用已有的 `ClubRoster` 和 `PlayerRecord`。若导入与查询需要同一结构，可将这两个现有定义放到共享的 API 类型位置。 [名单类型](../../backend/src/main/scala/services/squad/objects/apiTypes/SquadImport.scala) |
| 从外部名单签入球员 | `TransferAthlete` 要求球员和目标球队已经存在于生涯内。还缺从名单选人、校验并建立生涯记录的操作。合同、租借和预算规则也待实现。 | 用 `AthleteId` 和 `TeamId` 引用球员与球队，入队后用 `Athlete` 和 `SquadMembership` 表达。现实名单提供姓名和位置大类等资料，模拟需要的能力值可沿用英超开局的初始化方式。 [转会校验](../../backend/src/main/scala/services/squad/utils/SquadRules.scala) |
| 改期、取消训练 | 对外目前只有 `ScheduleTraining`，结算由推进日历触发。应先支持改动仍待执行的场次。 | 沿用 `TrainingId`、`TrainingSession`、`WorldWrite` 和 `WorldUpdate`。需要保留取消记录时，在现有 `TrainingState` 中表达。 [训练路由](../../backend/src/main/scala/services/training/routes/TrainingRoutes.scala) |
| 开启下一赛季 | `AddSeason` 与 `ScheduleMatch` 能分别登记赛季和场次。缺少检查上一季结束并建立新赛程的一次操作。 | 沿用 `CompetitionSeason`、`Match` 和生涯写入回执。 [赛季交接计划](../overview/football-club-feature-plan.md#5-带队跨赛季) |
| 延续同一段谈话 | `TalkToPlayer` 保存一轮问答。还缺稳定的关联方式，让后续消息接到原谈话上。 | 从 `CoachConversation` 演进，保留球员、教练任职和原文。 [谈话记录](../../backend/src/main/scala/services/dressingroom/objects/conversation/CoachConversation.scala) |

建议近期先做**球队名单查询**和**训练改期、取消**。两项都能用现有结构实现明确的页面操作。当前战术保存和比赛推进已有 API，球队级指令、个体能力和训练配合影响 GRF 的部分属于模拟实现。 [战术数据与引擎说明](scala-backend.md#战术数据)

## 类型精简待办

| 位置 | 建议 |
| --- | --- |
| `ClubEntry` 和 `ClubOption` | 复用 `ClubEntry` 的标识、名称、联赛和目标，`ClubOption` 只表达额外的可开局状态。调整时兼容选队接口已有的 JSON 字段。 [目录响应](../../backend/src/main/scala/services/accounts/api/ListClubsMessage.scala) |
| `CareerChange` 和 `(CareerState, Vector[CareerEvent])` | 在训练、比赛和存档写入间统一使用已有的 `CareerChange`，减少转成元组再解包的步骤。 [日历推进](https://github.com/mengguangxuan/Football_club/blob/958debb5e3c5ca7d2181d8ff853ce4941a1df784/backend/src/main/scala/services/career/api/AdvanceWorldMessage.scala) · [存档写入](https://github.com/mengguangxuan/Football_club/blob/958debb5e3c5ca7d2181d8ff853ce4941a1df784/backend/src/main/scala/services/career/tables/WorldFrameTable/WorldFrameWrites.scala) |
| `AthleteTrait` | 当前决策逻辑未读取球员特征，在本地审查过的存档中该列表也为空。可等个人风格参与模拟时再明确字段和行为，处理旧存档时保留读取兼容。 [球员资料](../../backend/src/main/scala/services/athlete/objects/athlete/AthleteProfile.scala) |
| `CareerTimeline`、`MatchSelection` 和 `ImportedOpening` | 核对放置位置。`CareerTimeline` 是分页查询结果，`MatchSelection` 是提交的名单及战术版本，`ImportedOpening` 是导入文件和开局表的载荷。可按各自边界放置。 [历史查询](https://github.com/mengguangxuan/Football_club/blob/958debb5e3c5ca7d2181d8ff853ce4941a1df784/backend/src/main/scala/services/career/api/GetWorldHistoryMessage.scala) · [阵容选择](../../backend/src/main/scala/services/matches/objects/matchplay/lineup/MatchSelection.scala) · [开局载荷](../../backend/src/main/scala/services/career/objects/career/ImportedOpening.scala) |
| `AccountCredentials` | 这份内部记录供账号验证和表读写使用，可以限制到账号服务并移除未用到的 JSON 编解码器。 [凭据记录](../../backend/src/main/scala/services/accounts/objects/AccountCredentials.scala) |
| `Finished.result` 和 `DetailedMatch.score` | 详细比赛结束时，同一个比分同时保存在两个字段里。后续可统一比分来源，覆盖摘要赛果、详细赛果、积分榜和旧存档读取。 [终场结算](../../backend/src/main/scala/services/matches/api/AdvanceMatchMessage.scala) |

第一批比赛类型精简已在 `2d173c0` 完成。旧引擎的 `MatchField` 和 `MatchBall` 已移除，回放读取 `MatchFrame`。新代码统一使用 `Goal` 和 `Shot`，旧事件在后端 JSON 解码时转换，HTTP 响应输出统一格式。阵容导入记录已在 `5686eed` 收到 `apiTypes/SquadImport`。 [比赛事件](../../backend/src/main/scala/services/matches/objects/matchplay/timeline/TimelineFact.scala) · [导入格式](../../backend/src/main/scala/services/squad/objects/apiTypes/SquadImport.scala)
