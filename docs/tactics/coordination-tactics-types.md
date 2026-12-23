# 多人协作的类型审查

2026-12-23 · 静态审查 RoboTeam Twente `d56259f`、B-Human `8ab2b6e`、Open Football `19ba5b4`。按“定义、构造、消费者、失效条件”追踪。下文讨论代码能表达的关系，不评价比赛效果。

## RoboTeam Twente 把多人方案拆成哪些对象

| 类型 | 负责的决定 | 实现边界 |
| --- | --- | --- |
| [Play](https://github.com/RoboTeamTwente/roboteam/blob/d56259f1b26618976d395e013c4139a5ff0ad439/roboteam_ai/include/roboteam_ai/stp/Play.hpp#L24) | 什么时候可以开始，什么条件下继续，如何评分，需要哪些角色 | [PlayDecider](https://github.com/RoboTeamTwente/roboteam/blob/d56259f1b26618976d395e013c4139a5ff0ad439/roboteam_ai/src/stp/PlayDecider.cpp#L9) 从可启动方案中择优。[维持条件](https://github.com/RoboTeamTwente/roboteam/blob/d56259f1b26618976d395e013c4139a5ff0ad439/roboteam_ai/src/stp/Play.cpp#L193) 另查结束条件。启动、继续可以不同，具体方案也可以共用同一条件集 |
| [Role](https://github.com/RoboTeamTwente/roboteam/blob/d56259f1b26618976d395e013c4139a5ff0ad439/roboteam_ai/src/stp/Role.cpp#L6) | 一个执行者要依次完成哪些步骤 | 当前执行者可以变化。缺必要信息会失败，未完成时步骤失败可重置状态机。外层不会总能直接观察到内部失败 |
| [Tactic](https://github.com/RoboTeamTwente/roboteam/blob/d56259f1b26618976d395e013c4139a5ff0ad439/roboteam_ai/include/roboteam_ai/stp/Tactic.h#L28) | 将上层输入加工成技能参数，判断失败、重置和是否持续执行 | 这里的 Tactic 是个人任务中的一步。直接照搬名称会和我们表示整套教练方案的 Tactic 冲突 |
| [Skill](https://github.com/RoboTeamTwente/roboteam/blob/d56259f1b26618976d395e013c4139a5ff0ad439/roboteam_ai/include/roboteam_ai/stp/Skill.h#L25) | 更新动作并输出设备命令 | 在 GRF 中这一层已有移动、传球和物理执行机制 |
| [StpInfo](https://github.com/RoboTeamTwente/roboteam/blob/d56259f1b26618976d395e013c4139a5ff0ad439/roboteam_ai/include/roboteam_ai/stp/StpInfo.h#L20) | 在层间传递机器人、球、位置及动作参数 | 移动、射门和防守目标都可缺省。[OrbitKick](https://github.com/RoboTeamTwente/roboteam/blob/d56259f1b26618976d395e013c4139a5ff0ad439/roboteam_ai/src/stp/tactics/active/OrbitKick.cpp#L12) 必须运行时再查球、执行者和目标 |

### 从一个传球候选追到两个执行者

[PassInfo](https://github.com/RoboTeamTwente/roboteam/blob/d56259f1b26618976d395e013c4139a5ff0ad439/roboteam_ai/include/roboteam_ai/stp/computations/PassComputations.h#L18) 同时携带传球者、接球者、起点、接球位置与评分。[AttackingPass](https://github.com/RoboTeamTwente/roboteam/blob/d56259f1b26618976d395e013c4139a5ff0ad439/roboteam_ai/src/stp/plays/offensive/AttackingPass.cpp#L49) 先得到一个候选，分配时把两名执行者的 ID 交给 Dealer，随后传球者的瞄准点和接球者的跑动点共用同一个接球位置。

- [Passer](https://github.com/RoboTeamTwente/roboteam/blob/d56259f1b26618976d395e013c4139a5ff0ad439/roboteam_ai/src/stp/roles/active/Passer.cpp#L9) 按拿球、调整并踢球、回到阵型推进。[PassReceiver](https://github.com/RoboTeamTwente/roboteam/blob/d56259f1b26618976d395e013c4139a5ff0ad439/roboteam_ai/src/stp/roles/active/PassReceiver.cpp#L7) 同时执行接球。单人的顺序和多人的并行是两个独立关系。
- [方案结束判断](https://github.com/RoboTeamTwente/roboteam/blob/d56259f1b26618976d395e013c4139a5ff0ad439/roboteam_ai/src/stp/plays/offensive/AttackingPass.cpp#L108) 用名为 passer 的角色是否进入 Formation 步骤推测已经踢球。若重命名步骤或更换流程，推断也会改变。GRF 应优先以实际触球事件判断出球，另查谁接到，不能把计划接球人当作既成事实。
- 该实现以字符串关联角色和参数，以特殊坐标判断缺少传球候选。建议用带身份的配合实例关联执行者，用显式的无候选结果保留球场原点的合法含义。

### 优先级不是可行性保证

[Dealer](https://github.com/RoboTeamTwente/roboteam/blob/d56259f1b26618976d395e013c4139a5ff0ad439/roboteam_ai/src/utilities/Dealer.cpp#L40) 先处理指定人选，再按优先组分别做匈牙利匹配，移除已分配的人。指定 ID 不在场时[记录错误并忽略该指定](https://github.com/RoboTeamTwente/roboteam/blob/d56259f1b26618976d395e013c4139a5ff0ad439/roboteam_ai/src/utilities/Dealer.cpp#L173)。部分能力不符会[增加代价](https://github.com/RoboTeamTwente/roboteam/blob/d56259f1b26618976d395e013c4139a5ff0ad439/roboteam_ai/src/utilities/Dealer.cpp#L230)。REQUIRED 是优先级，仍可能因人手不足而缺员。

对我们而言，“只能由队长执行”“优先由队长执行”“必须有人执行”是三种不同语义。第一种限制候选集合，第二种改变排序，第三种决定缺员时整套配合能否启动。应分别表达。

## B-Human 如何保留位置并临时改变职责

1. [Strategy](https://github.com/bhuman/BHumanCodeRelease/blob/8ab2b6e5148edf13768c738d90f9d1da2049e897/Src/Tools/BehaviorControl/Strategy/Strategy.h#L36) 用状态及转换表达全队计划。单个条件里的场上人数、比分、球在阈值一侧的持续时间等要求共同成立。同一转换可列多个备选条件。[实际选择](https://github.com/bhuman/BHumanCodeRelease/blob/8ab2b6e5148edf13768c738d90f9d1da2049e897/Src/Modules/BehaviorControl/StrategyBehaviorControl/Behavior.cpp#L413) 依次扫描，首个满足条件的转换获选。重叠规则会受声明顺序影响。
2. [Tactic](https://github.com/bhuman/BHumanCodeRelease/blob/8ab2b6e5148edf13768c738d90f9d1da2049e897/Src/Tools/BehaviorControl/Strategy/Tactic.h#L31) 声明位置、基准点、留任代价优惠及优先组。[SetPlay](https://github.com/bhuman/BHumanCodeRelease/blob/8ab2b6e5148edf13768c738d90f9d1da2049e897/Src/Tools/BehaviorControl/Strategy/SetPlay.h#L117) 可以覆盖部分位置，以球为参照，指定发起位置和必要优先级。保留基础战术的引用便于说明哪些要求只是本次重启有效。
3. [位置分配](https://github.com/bhuman/BHumanCodeRelease/blob/8ab2b6e5148edf13768c738d90f9d1da2049e897/Src/Modules/BehaviorControl/StrategyBehaviorControl/Behavior.cpp#L463) 按人数取可用位置子集，比较镜像和不同分配。调用 [LBAP](https://github.com/bhuman/BHumanCodeRelease/blob/8ab2b6e5148edf13768c738d90f9d1da2049e897/Src/Tools/BehaviorControl/Strategy/LBAP.h#L1) 处理瓶颈分配，再对候选的[降序代价向量](https://github.com/bhuman/BHumanCodeRelease/blob/8ab2b6e5148edf13768c738d90f9d1da2049e897/Src/Modules/BehaviorControl/StrategyBehaviorControl/Behavior.cpp#L925) 做字典序比较。若两套方案代价为 (1, 9) 和 (6, 6)，总和最小选前者，优先降低最大代价选后者。教练在意的是总跑动量还是最晚归位者，必须先说清楚。
4. [职责分配](https://github.com/bhuman/BHumanCodeRelease/blob/8ab2b6e5148edf13768c738d90f9d1da2049e897/Src/Modules/BehaviorControl/StrategyBehaviorControl/Behavior.cpp#L757) 先按位置写入各人的下一职责，再为主动处理球等任务调整人选，最后统一提交。旧职责仍可参与本轮判断，避免先处理的球员改掉后面球员看到的局面。
5. [SkillRequest](https://github.com/bhuman/BHumanCodeRelease/blob/8ab2b6e5148edf13768c738d90f9d1da2049e897/Src/Representations/BehaviorControl/SkillRequest.h#L23) 的构造入口区分传给某人、移动到姿态、向某方向盘带。底层仍共享目标和号码字段。Scala 可让每个枚举分支只携带合法参数。

可复用的是“常规位置、当前职责、候选职责”三个概念。GRF 的阵型槽位仍由比赛方案约束。临时去补防的球员不必取得另一个人的槽位。被罚下后原槽位保持空缺，人数变化只触发重新分配可承担的任务。

## Open Football 中哪些类型真正参与了决策

| 定义 | 追到的使用点 | 可借鉴或需要警惕的地方 |
| --- | --- | --- |
| [SlotInstructions](https://github.com/ZOXEXIVO/open-football/blob/19ba5b4e11b27562664d71722bcf4218d853e3ce/src/core/src/club/team/tactics/instructions.rs#L18) | 同文件的 for_slot 和 upsert 使用 PlayerPositionType 查找或替换首个匹配项 | 若两个槽位复用同一种位置类型，这个键无法区分它们。我们的稳定槽位 ID 应保留 |
| [TacticalDuty](https://github.com/ZOXEXIVO/open-football/blob/19ba5b4e11b27562664d71722bcf4218d853e3ce/src/core/src/match/squad/selection/role_duty.rs#L13) | 按位置与风格推导防守、支援、进攻倾向，供[选人评估](https://github.com/ZOXEXIVO/open-football/blob/19ba5b4e11b27562664d71722bcf4218d853e3ce/src/core/src/match/squad/selection/scoring.rs#L460)使用 | 评估谁适合任务，与比赛中谁被授权执行该任务应分开核对 |
| [俱乐部 CornerRoutine](https://github.com/ZOXEXIVO/open-football/blob/19ba5b4e11b27562664d71722bcf4218d853e3ce/src/core/src/club/team/tactics/set_pieces.rs#L15) | SetPieceSetup 中可选混合、前点、后点、短开 | 混合表达选择策略，前点等表达具体方案。引擎另有同名枚举，不能假定已自动映射 |
| [比赛 CornerRoutine](https://github.com/ZOXEXIVO/open-football/blob/19ba5b4e11b27562664d71722bcf4218d853e3ce/src/core/src/match/engine/officiating/set_pieces.rs#L383) | [角球判给时](https://github.com/ZOXEXIVO/open-football/blob/19ba5b4e11b27562664d71722bcf4218d853e3ce/src/core/src/match/engine/ball/ball/boundary/goal.rs#L863) 根据主罚者、制空优势、对方门将、比分和时间等选择，结果存到球上。[执行传球](https://github.com/ZOXEXIVO/open-football/blob/19ba5b4e11b27562664d71722bcf4218d853e3ce/src/core/src/match/engine/player/strategies/shared/states/overrides/set_piece_kick.rs#L70) 时读取，尝试生成传球目标 | 此处是前点、点球点、后点、短开和禁区边缘回做五个具体方案。自动选择与明确指定须约定优先关系 |
| [CornerStation](https://github.com/ZOXEXIVO/open-football/blob/19ba5b4e11b27562664d71722bcf4218d853e3ce/src/core/src/match/engine/officiating/corner_shape.rs#L98) | 把球员、位置和角球职责放在一起。[选人](https://github.com/ZOXEXIVO/open-football/blob/19ba5b4e11b27562664d71722bcf4218d853e3ce/src/core/src/match/engine/officiating/corner_shape.rs#L492) 后从候选池移除 | 同一个坐标可能是等二点球，也可能是防反击。坐标不能还原职责。逐个移除可避免重复，选择顺序仍影响后续人选 |

在该版本跟踪的 Rust 源码中检索 IndividualInstructions、SlotInstructions 和 SetPieceSetup，未找到各自定义文件以外直接使用这些名字的地方。这个结论只针对上述类型，不否认引擎有其他个人策略或定位球行为。复核时可在 open-football 目录执行以下命令。

```bash
git grep -nE 'IndividualInstructions|SlotInstructions|SetPieceSetup|enum CornerRoutine|pending_corner_routine' -- 'src/**/*.rs'
```

对本项目的取舍见[Scala 战术类型设计审查](tactics-type-design.md)。不建议将三个项目中名为 Role 的对象合并为一种类型。
