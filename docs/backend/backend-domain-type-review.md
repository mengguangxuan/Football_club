# 后端领域类型审查

2026-12-12 · 基线 `2bf0838` · 静态审查，未改业务代码。与[上次 API 盘点](backend-api-type-audit.md)互补，本次重点检查[两条领域类型原则](../../AGENTS.md#二领域类型)。范围涵盖六个服务 `objects/` 下的 100 个枚举和数据类声明，含 API 类型及嵌套声明。对高风险路径追踪到写入、查询、结算或前端调用。未对每个分支做运行时复现。

> 第 1 项已按[本场球员视图](../statistics/match-field-types.md)实施。以下保留审查时的代码行为和建议，供回归对照。

**最先要统一的是“出过场”的含义。** 同一名球员在同一场比赛里可以同时被统计为上场零秒、按首发扣体能、被视为已经出场。相比之下，`CareerChange` 虽然名字宽泛，写入前后的边界却很明确，值得保留。

| 顺序 | 范围 | 判断 | 建议 |
| --- | --- | --- | --- |
| 1 | 出场、体能、更衣室 | 当前存在可达的口径冲突 | 先确定零分钟换人规则，共用出场区间 |
| 2 | 训练与球员行为 | 当前生产者恰好满足隐含假设 | 在新增训练反应前收窄早退判断 |
| 3 | 比赛记录与统计 | 现有类型不能承载可靠的因果引用和采集范围 | 在增加触球、犯规和助攻前处理 |
| 4 | 生涯、谈话与人物 | 有重复表达和含糊指代 | 按具体读取需求消除，保留历史兼容 |
| 保留 | 战术、任职、报名、版本写入 | 大部分职责有明确边界 | 增加边界测试，避免全库改名 |

## 1　报名、首发和实战出场出现分歧

**可按代码推演的路径**　开球时 A 首发、B 替补。尚未推进至中场，在 0′ 换下 A、换上 B，此后不再换人。前端在 `Playing` 状态展示[临场换人](https://github.com/mengguangxuan/Football_club/blob/2bf0838240374847453994918ae25e9014e99ee9/frontend/src/pages/coachDesk/components/MatchCentre.tsx#L184)，[后端调整方案](https://github.com/mengguangxuan/Football_club/blob/2bf0838240374847453994918ae25e9014e99ee9/backend/src/main/scala/services/matches/utils/MatchRules.scala#L53)也允许在该时刻换人。

| 读取方 | 当前依据 | 对这场比赛的解释 |
| --- | --- | --- |
| [比赛启动与换人](https://github.com/mengguangxuan/Football_club/blob/2bf0838240374847453994918ae25e9014e99ee9/backend/src/main/scala/services/matches/utils/MatchRules.scala#L45) | 初始首发加历次换入，组成 `appearances` | A、B 都已出场，消耗一个换人名额 |
| [赛后分析](https://github.com/mengguangxuan/Football_club/blob/2bf0838240374847453994918ae25e9014e99ee9/backend/src/main/scala/services/matches/utils/MatchAnalysis.scala#L37) | 同队相邻方案的生效时间差 | A 为 0 秒，B 为 5400 秒 |
| [体能结算](https://github.com/mengguangxuan/Football_club/blob/2bf0838240374847453994918ae25e9014e99ee9/backend/src/main/scala/services/matches/utils/MatchRules.scala#L116) | 最初两份方案的首发扣 12，其余出场者扣 7，最低为 0 | A 按首发扣 12，B 打完全场按替补扣 7 |
| [出场诉求](../../backend/src/main/scala/services/dressingroom/utils/RelationshipRules.scala#L55) | 初始替补与 `appearances` 之差，并检查原有不满者是否出场 | A 即使踢了 0 秒也满足清除原有出场不满的出场条件 |

**建议先定一条产品规则。** 对新开比赛，首次推进前允许修正首发，第一次实际模拟时确定首发，修正不消耗换人名额。另一种可行选择是开球即锁定首发，至中场才开放换人。两种做法都要让前端与 API 一致，保留旧存档的已生效方案。

在[球场类型草案](../statistics/match-field-types.md)中把 `Player` 落为本场查询视图。由报名、方案、实际比赛时间和已确认的离场记录构造出场区间。分别查询是否入选、是否首发、是否在场、上场秒数、能否再次登场。禁止重新登场属于换人规则，不能简单等价于上场秒数大于零。保留 `Athlete` 的赛前快照，转会后也能解释历史阵容。

**验收**　覆盖零分钟调整、中场换人、同刻连续两次调整、未用替补、换下后请求重返、只有比分的比赛。核对名单、换人次数、上场时长、体能和不满事件。摘要比赛缺少证据时不得默认全员未上场。

## 2　训练结果依赖一个过宽的事件类型

[训练结算](../../backend/src/main/scala/services/training/utils/TrainingRules.scala#L47)从全部反应中取第一条 `AthleteActed`，把当事人当成提前离场者，训练效果减半。它没有检查行动种类、训练 ID 或是否还有第二名早退者。

目前[更衣室规则](../../backend/src/main/scala/services/dressingroom/utils/RelationshipRules.scala#L41)只会返回至多一条 `LeaveTrainingEarly`，所以这是**扩展风险**。若以后先记录 A 与队友争执，再记录 B 早退，现有逻辑会减半 A 的训练效果。

- **最小修改**　只收集绑定当前 `session.id` 的 `LeaveTrainingEarly`，按球员 ID 去重。结算只消费该集合。无需先重写整个生涯事件系统。
- **事实边界**　早退及其时间由行动记录表达，训练前后体能由 [TrainingEffect](../../backend/src/main/scala/services/training/objects/training/TrainingEffect.scala) 表达。当前正常完成和历史缺字段都可能是 `leftEarly = None`。若要统计出勤，应先区分完整记录下未早退与历史未知。
- **验收**　其他行动在前、两人早退、同一人重复记录、其他训练的早退，都不应改变无关球员的体能。

## 3　比赛动作、时间线和证据

### MatchAction 与 MatchEvent

旧版 `MatchAction`（现已迁至 [TimelineFact](../../backend/src/main/scala/services/matches/objects/matchplay/timeline/TimelineFact.scala)）同时容纳传球、夺回球权、换人、半场结束、进球。它们共有的是可按时间排列。需要知道“谁出脚”的函数不该接受半场结束作为候选输入。

| 领域问题 | 应接收的概念 | 需要排除的反例 |
| --- | --- | --- |
| 谁触球？ | 有证据的触球，保留传球、射门等已知动作 | 取消的出脚指令、换人 |
| 谁建立控制？ | 控制观测及其变化 | 意外折射、确认无人控制时的空中球 |
| 谁犯规？ | 已确认的犯规及双方 | 仅观察到任意球、裁判的候选判罚 |
| 谁在场？ | 生效阵容、换人和已确认的离场 | 仅凭单帧缺失推断红牌 |
| 哪条记录先发生？ | 时间和稳定的先后顺序 | 仅凭同一回放采样点判断先后 |

建议让具体领域函数依赖各自需要的窄类型，统一的时间线仍可保留在展示和存储边界。把 `MatchEvent` 换成 `Timed[A]` 只能表达“带时间”，无法单独解决下列引用问题。

**现有反例**　[一次换人](https://github.com/mengguangxuan/Football_club/blob/2bf0838240374847453994918ae25e9014e99ee9/backend/src/main/scala/services/matches/utils/MatchRules.scala#L76)将 `Substitution` 和 `PlanApplied` 放在同一个 `MatchClock` 上。两条记录可按向量顺序显示，但时钟三字段合起来也不能唯一定位一条记录。[GRF 接入](https://github.com/mengguangxuan/Football_club/blob/2bf0838240374847453994918ae25e9014e99ee9/backend/src/main/scala/services/matches/utils/GrfMatchEngine.scala#L77)还会把多步动作归到同一个五秒采样点。需要关联传球与射门时，建议按比赛和稳定追加序号引用，保留原始发生顺序。旧记录可用未筛选的完整列表位置定位，不能据此补造精确触球时刻。

### 统计中“零次”的含义

[MatchAnalysis](https://github.com/mengguangxuan/Football_club/blob/2bf0838240374847453994918ae25e9014e99ee9/backend/src/main/scala/services/matches/utils/MatchAnalysis.scala#L13) 分别依赖进球归属、`shotTrackingComplete`、模拟器类型和已有事件推断可用性。旧比赛存在一次射门时，会推定其余人未射门。[前端](https://github.com/mengguangxuan/Football_club/blob/2bf0838240374847453994918ae25e9014e99ee9/frontend/src/pages/coachDesk/components/MatchAnalysis/PlayerStatsTable.tsx#L21)还要用球队总进球减去已归属进球，才知道个人零值能否显示。

建议按指标返回记录范围与已知次数，区分未记录、部分记录、完整记录。球队比分确定和个人进球归属完整是两个条件。保留已有采集声明，避免为每一项新统计都在 `DetailedMatch` 增加一个独立布尔字段。验证完整零次、仅部分时间有采集、全部进球未署名、旧数据只出现一次射门四种输入。

## 4　人物关系与生涯写入

| 类型 | 边界检查 | 处理意见 |
| --- | --- | --- |
| [AthleteActionKind](../../backend/src/main/scala/services/dressingroom/objects/athleteAction/AthleteActionKind.scala) | 早退、发言、转会请求、刻意避开传球横跨不同场景。一次传给 C 的记录不能证明故意避开 B | 保留“谁何时做了什么”的共用信息。各服务只消费具体行动。意图必须有独立证据 |
| [AthleteAction.relatedTo](../../backend/src/main/scala/services/dressingroom/objects/athleteAction/AthleteAction.scala) | 请求会面已有教练 ID，公开发言已有 `about`，早退时关联人却是竞争队友。[当前生成逻辑](../../backend/src/main/scala/services/dressingroom/utils/RelationshipRules.scala#L98)还会给转会请求附上教练 | 分清请求接收者、谈论对象和背景人物。能从具体行动取得的对象只记录一次，有独立含义时按角色命名 |
| [RelationshipPerson.Player](../../backend/src/main/scala/services/dressingroom/objects/relationship/RelationshipPerson.scala) | 持有 `AthleteId`，可跨比赛存在。与拟议的本场 `Player` 同名异义 | 领域代码优先写限定名，未来可改为 `RelationshipPerson.Athlete`。旧 JSON 标签先保留 |
| [CareerEvent](../../backend/src/main/scala/services/career/objects/career/CareerEvent.scala) | `MatchChanged` 同时用于模拟推进和更换方案。时间轴能指出哪场发生变化，单凭通知无法还原动作 | 保留版本摘要职责。需要区分变更原因时再细化通知，具体事实从比赛或训练记录查询 |
| [CareerChange](https://github.com/mengguangxuan/Football_club/blob/958debb5e3c5ca7d2181d8ff853ce4941a1df784/backend/src/main/scala/services/career/objects/apiTypes/CareerChange.scala) | 携带完整的新状态和事件，尚未分配版本。写入后才有 `CareerSnapshot`，调用者收到 `WorldUpdate` | 保留三者。[写入过程](https://github.com/mengguangxuan/Football_club/blob/958debb5e3c5ca7d2181d8ff853ce4941a1df784/backend/src/main/scala/services/career/tables/WorldFrameTable/WorldFrameWrites.scala#L88)清楚区分待写入步骤、持久版本、操作回执。不要用事件列表重新计算整个生涯 |

## 5　其余领域与保留理由

- **阵容与任职**　[SquadRules](../../backend/src/main/scala/services/squad/utils/SquadRules.scala#L13) 按起止时间查询成员和任职。保留 `SquadMembership` 与 `CoachAppointment`，不要在 `Athlete` 上再存一个可独立更改的当前球队。边界测试取转会时刻前后和任期终点。
- **战术**　`FormationSlot` 表达教练安排，`PlayerPosition` 表达实际站位。[TacticRules](../../backend/src/main/scala/services/tactics/utils/TacticRules.scala#L26) 检查版本、槽位和坐标。保留有球、无球、转换的拆分。战术方案已保存不代表 GRF 已执行该指令。
- **账号与目录**　保留目录条目、可选状态、账号资料和凭据的区分。[选队入口](../../backend/src/main/scala/services/accounts/api/ChooseClubMessage.scala#L27)用账号 ID 构造生涯 ID。当前是一种映射约定，未来支持一个账号多份存档时需显式建立关联，无需在本轮改造。
- **赛果与过程**　保留 `MatchState.Finished(result, detail)` 对摘要比赛的支持。详细比赛同时有正式赛果和过程比分，建议回归测试断言二者一致。赛果统计应以正式赛果为准。

## 6　动手前的兼容检查

1. 先用现有测试框架补零分钟换人、训练行动混排和重复时钟的回归用例，再调整行为。前两项可以独立完成，无需先迁移历史数据。
2. 新领域类型与存储格式分开评审。[回放表](https://github.com/mengguangxuan/Football_club/blob/2bf0838240374847453994918ae25e9014e99ee9/backend/src/main/scala/services/matches/tables/MatchReplayTable/MatchReplayTable.scala#L36)按数量追加事件和帧，重排或拆分已保存记录会影响历史引用。保留现有 `Shoot`、`TeamGoal` 等旧格式的解码能力。
3. [生涯表查询](https://github.com/mengguangxuan/Football_club/blob/958debb5e3c5ca7d2181d8ff853ce4941a1df784/backend/src/main/scala/services/career/tables/WorldFrameTable/WorldFrameTable.scala#L84)直接查找 JSON 中的 `AthleteActed.action.kind.SpeakPublicly`。只改 Scala 解码器仍可能漏查旧记录。改名时同步验证数据库筛选、操作回执、TypeScript 联合类型和历史时间轴。
4. 延用 [FootballBackendSmoke](../../backend/src/test/scala/services/system/FootballBackendSmoke.scala) 的中场换人、旧动作解码、公众发言筛选和历史回放测试。先验证兼容，再决定是否值得迁移标签。
