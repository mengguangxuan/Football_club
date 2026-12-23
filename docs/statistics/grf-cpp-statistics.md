# 在 GRF 内用 C++ 完成单场统计

**2026-12-22 进度**　基础统计和原生快照已经落地。[跑动、站位、带球与传球环境](../grf/grf-manager-status.md#2026-12-22-跑动站位带球与传球环境)已接入规则 8。[规则 11](../grf/grf-manager-status.md#2026-12-22-射门明细传中球权回合与反击)已接入射门明细、传中、回合和失权后果。规则 10 将过人识别移至连续控球采样，见[漏检复核](../grf/grf-manager-status.md#2026-12-22-规则-10-过人漏检复核)。规则 9 新增高球争抢、过人和被过、禁区内起脚、多人干预与门线封堵，详见下列对抗与射门记录。[地面对抗、抢断、拦截和解围](../grf/grf-manager-status.md#2026-12-22-抢断拦截对抗与解围)已接入。射正、中框、封堵与门将接住和拨出按部分覆盖提供，见[已实现口径与测试](../grf/grf-manager-status.md#2026-12-22-射门与防守)。后续统计复用经理模式的报名身份、出场记录和终场报告。本文第 4.1 节的分段映射与第 6.1 节的旧接口已被取代。开发请从[联合实施计划 P8](../grf/grf-refactor-implementation-plan.md#2026-12-22-增量审计与下一批开发)开始。

**初版设计评审稿**　项目基线 `5f0cc43`，GRF [`3d9e754`](https://github.com/google-research/football/tree/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine)。需求来自本地 `docs/statics.md`。下文的源码行号指未打补丁的上游版本，项目已有扩展另见 [grf_facts.patch](https://github.com/mengguangxuan/Football_club/blob/3e5513e54c7f8ad19e8e4fa5833186b6144226ce/backend/tools/grf_facts.patch)。

**建议让每个 GRF `Match` 持有一个可关闭的 `MatchStatistics`。** 比赛执行动作、确认判罚和更新位置时，直接用已有球员、球队、球和裁判对象更新计数。中场随引擎保存累计量，终场一次导出。第一批只证明一场含换人的比赛能在关闭回放后产出可信的比分、个人进球和射门。

本文更新[原重构草案](grf-statistics-refactor.md)的职责分配。Python 只传输，Scala 负责经理业务、校验与事务。沿用[原生事实调查](../grf/grf-domain-and-facts.md)的证据分析和[现有统计口径](match-statistics.md)的可比较项。历史统计迁移不占首轮工期，现有存档不做批量改写。

## 1. 统计与坐标回放各自独立

```text
Scala 传入开场配置、本段阵容对应表和可选续跑快照
                     │
              Python 驱动 GRF
                     │
                 C++ Match
       ┌─────────────┼─────────────────┐
       │             │                 │
  模拟状态与比分    MatchStatistics      可选的坐标采样
       │             │                 │
   中场续跑快照    终场累计统计         时间、球 xyz、场上人 xy
       │             │                 │
       └────── Scala 校验并在同一事务保存 ─┘
                     │
           统计页只读已保存的报告
```

| 数据 | 使用者和寿命 | 明确边界 |
| --- | --- | --- |
| 模拟状态 | GRF 下一段恢复，终场清理 | 保留引擎原有快照。存档中的正式比分来自 `Match::GetScore` |
| 统计 | 教练复盘、赛季汇总、导出，终场后长期保存 | 含关键事件时间、球员归属、图表数据与覆盖范围。统计可引用时间，不引用帧号 |
| 回放 | 前端球场渲染，可单独关闭或删减 | 段头映射槽位到参赛人，帧内只存时间、球和可见球员坐标。朝向、速度仅按渲染需求添加，离场用可见性或帧内名单表达 |
| 经理事实 | Scala 掌握的名单、战术调整、换人、正式体能、伤病与赛季记录 | 写报告时按生效时间合并。进球字幕、比分条、关键时刻跳转由界面按时间叠加，回放无需判读动作 |

**独立性测试**要求在同一模拟轨迹下，关闭回放或改变采样频率后统计正文保持一致。关闭统计仍可推进并画出比赛。这个开关用于引擎测试，新协议正式结算仍要求报告存在。两路都可读取当前模拟对象，任何一路都不读取另一路的产物。

## 2. 复用清单与改动规模

### 2.1 哪些信息已经存在

| 原生入口 | 直接复用 | 容易误用的地方 |
| --- | --- | --- |
| [MatchData][data]、[Match][mh] | 双方进球数、比赛阶段、时钟、最后触球队、持球门将、是否进行中与定位球状态 | `AddPossessionTime` 把两队时间相减并限幅到 ±60 秒，输入还是引擎指定的控球人。不能还原双方全场控球时长 |
| [Team][team]、[Player][player] | 队号、出场状态、当前角色、位置、控球、疲劳、原生球员引用 | `GetStableID()` 是引擎实例内的编号。经理中场更换同槽球员时，原生对象可能不变 |
| [PlayerCommand、TouchInfo、e_FunctionType、e_TouchType][types] | 指令、修饰位、方向、目标人、动画动作和原生触球分类 | 目标人可在出脚时修正。动作可取消，`Accidental` 也用于主动滑铲、扑挡，不能据此分配失误责任 |
| [Ball][ball]、`Vector3`、`BallSpatialInfo` | 位置、三维运动、预测轨迹及下一物理步的计算结果 | 预测可能被下一次接触打断。重复预测不能重复记门框或扑救 |
| [RefereeBuffer、Foul][refh]、`e_GameMode`、`e_MatchPhase` | 裁判当前决定、获益方、重启、犯规双方、比赛阶段 | 缓冲会被覆盖。犯规候选、判罚、实际罚出球需要分别处理 |
| [PlayerInfo、SharedInfo][shared] | 可供现有回放采样及测试对照 | 是一次观测。查询次数不应改变统计，两个观测之间可能发生多次接触 |

**新增类型控制在结果和必要的短期状态。** 首版一个 `MatchStatistics` 类和一份可复用的 `Counters` 计数结构即可。用两队固定数组和按本场参赛编号排列的球员行。后续确有多个字段必须一起开始、一起结束时，再在类内加入待决传球、射门等小记录。无需为每个动作创建持久对象、通用事件总线或三种语言的同构类型。只输出有消费场景的明细，例如进球、危险失权和射门点。

### 2.2 文件级改动

当前源码在 GRF 子模块的 `backend/football/third_party/gfootball_engine/`。[构建脚本](../../backend/tools/build_grf_linux.sh) 导出主项目锁定的提交。实际实现和验收步骤见[引擎版本管理](../grf/grf-manager-status.md#引擎版本管理)。下表中分段和旧绑定描述仅保留作设计记录。

| 位置 | 建议改动 |
| --- | --- |
| `src/manager_*.hpp` 和 `src/manager.cpp` | 直接在 GRF Fork 内维护原生规则、快照与采集。规则测试见 `src/tests/rules.cpp` |
| `sources.cmake` 和 `ai.cpp` | 在 Fork 注册 C++14 源文件，Python 绑定留在 `ai.cpp` 一侧 |
| `src/onthepitch/match.hpp/.cpp` | 由 `Match` 持有统计器，随新比赛初始化，访问双方和比分。复用场上对象生命周期，避免进程全局单例 |
| `src/onthepitch/` 下的 `player/humanoid/humanoid.cpp`、`referee.cpp` | 在真实动作与裁判决定处调用统计器，具体位置见第 3 节。首批仅接射门、进球与阶段诊断 |
| [ai.cpp][ai]、[grf_match.py](../../backend/tools/grf_match.py) | 按现有 `ContextHolder` 与 Boost.Python 方式暴露段开始、段结束接口。只在段边界转换统计字典，物理步内不调用 Python |
| [GrfMatchEngine.scala](https://github.com/mengguangxuan/Football_club/blob/605e89e20ae484e2a8f98565ecf562aa2a6f1ea0/backend/src/main/scala/services/matches/utils/GrfMatchEngine.scala#L49) | 传本段名单、校验响应，把球员编号映射回生涯身份。后续用独立报告查询替换旧的回放推导 |

保留现有 `take_facts()` 作为并行对照。新统计器直接接收原生调用，绝不消费这个会清空队列的接口。旧链路退出后关掉 `RecordFact` 写入和队列分配，保留必要的射门指令标记。构建脚本最终应能从干净导出目录一次重建，产物标识覆盖上游提交、补丁和新增源码。

## 3. C++ 接入点与调用顺序

### 3.1 在物理模拟过程中更新

[GameEnv::step][step] 默认一次运行 10 个物理步，[GameTask::ProcessPhase][task] 每步调用 [Match::Process][process]。每个物理步通常推进 10 ms。Python 的 [FootballEnvCore.step][pyloop] 会在比赛中断时继续调用底层直到拿到可用观测。**统计更新放在物理模拟路径，导出函数只读。** 禁止在 `GetState`、`get_info`、渲染、快照保存或读取报告时累加。

| 顺序 | 源码位置 | 更新内容 |
| --- | --- | --- |
| 1 | `match.cpp:847–867` | 入口递增本场物理步序号，记录步前阶段。先处理身体碰球，再处理裁判。暂停时会提前返回，不能从返回后的时间差推断运动量 |
| 2 | `match.cpp:868–890` | 球推进、两队依次执行动作。每个真实触球分支同步更新，保留步内顺序。两队处理有镜像切换 |
| 3 | `match.cpp:896–902` | 双方 `UpdatePossessionStats` 完成并恢复坐标后读取直接控制。先暂存，等本步判罚及进球明确再结算区间 |
| 4 | `match.cpp:924–980` | 人体对抗、时钟、过线和记分。进球确认后先结算射门和失权后果，再关闭回合。每球只经过一个统计入口 |
| 5 | `match.cpp:982–1020` | 按有效运动战区间累计时长、站位和移动。处理失去控制、停表、重置、离场。提前返回分支也必须结束当前步，计时为零 |

建议用直接方法调用。以下为接口草图，已有 GRF 参数按引用或指针传入，统计器立即提取所需值，不复制整个 `Match`。头文件前置声明 `Match`、`Player`、`Team` 和 `Foul`，在实现文件引入具体定义，避免循环包含。

```cpp
struct Counters {
    int goals = 0;     // 球员正常进球。球队正式比分始终从 Match 取。
    int shots = 0;
};

// 以下为 MatchStatistics 的成员。person 是本场连续编号。
std::vector<Counters> byPerson;
std::array<int, 2> ownGoalsFor{};
std::array<int, 2> uncreditedGoals{};

// 第一批。通过 Match 的成员访问，只读模拟对象。
void BeginSegment(Match& match, const std::array<std::vector<int>, 2>& roster);
void OnShot(Player& actor, const Vector3& point);
void OnGoal(Team& beneficiary, Player* credited, bool ownGoal);
void OnPhaseChange(e_MatchPhase phase);
void EndSegment(Match& match, int observedStep, bool finalSegment);

// 有对应指标再加。动作分支调用，不要求创建事件对象。
void OnPass(Player& actor, e_FunctionType method, Player* target,
            const Vector3& point);
void OnFoul(const Foul& foul);
void EndTick(Match& match);
```

统计器保持被动。禁止再次执行 `AI_GetPass`、`Ball::Touch`、`CalculatePrediction`、随机数生成或任何改变模拟状态的操作。热路径只操作已有对象和预分配计数。关闭统计时不分配明细、不改变模拟分支。

首版将普通进球和射门记到个人行，按参赛编号所属队求和，乌龙送分与归属缺失另存两队数组。只在临界点保存半场比分和关键事件，终场做一次小规模汇总。后续控球时长、失权等不能由个人相加的项目再增加球队独有字段。

### 3.2 动作、判罚与碰撞

以下路径相对 `src/onthepitch/`。行动发生前只取必要的球位、球速和附近人位置，确认执行后再提交。不要把 `Ball::Touch`、`Team::SetLastTouchPlayer` 和动画分支各计一次。

| 入口 | 复用信息及统计规则 |
| --- | --- |
| [humanoid.cpp:333–355、388–427][touch] | 分开受控碰球、停球和持球调整。实际走入停球分支的 `BallControl` 也按接球尝试处理。保留 `KnockOn` 主动趟球标记，避免把球弹远一律判作停球失误 |
| [humanoid.cpp:429–509][pass] | 短、长、高传成功执行后，使用本地最终的 `targetPlayer` 作为意向目标。实际接球队友由后续处理确定。一个出脚计一次触球、一次传球 |
| [humanoid.cpp:512–542][shot] | 确认 `Ball::Touch` 已执行且现有补丁的 `e_PlayerCommandModifier_RecordShot` 置位，再计射门。点球、普通 AI 射门、人工射门分别核查来源。动画落空不计 |
| [elizacontroller.cpp:1058–1092][panic] | `_AddPanicPass` 会依次压入高传、射门、长传候选。首批沿用已有射门标记排除该射门分支。后续给三种候选加同一个独立的紧急处理意图位，只在实际执行时记一次“紧急处理”，再按结果判断解围，防止将高传、长传重复记为普通传球 |
| [humanoid.cpp:544–645][deflect] | `Interfere`、`Sliding` 是争抢证据。`Deflect` 可能接住或拨出。成功接住可直接走 `SetBallRetainer`，持续抱球每步又会写 `Touch(0)`，只在首次接住时计一次 |
| [match.cpp:1597–1724][body] | 同一次身体碰球可命中多个身体包围盒并多次写最后触球人，最终只合成一次反弹。按本次物理碰撞去重，多个可能参与者无法区分时只记球队或未知 |
| [match.cpp:1231–1596][duel] | 仅在实际接触成立时保留双方、争抢动作和球的位置。函数遍历候选球员对，不能每次调用都记对抗。持续相撞合并为一次争抢 |
| [referee.cpp:377–444、460–555][foul] | `TripNotice` 只产生候选。`CheckFoul` 最终确认时，使用 `foulPlayer/foulVictim/foulTime/foulPosition/foulType` 一次记犯规和牌。有利后撤销的不计正式犯规 |
| [referee.cpp:309–350][offside] | 只有接球触发正式越位判罚才计，记录被判者和获益队。处于越位位置、普通任意球都不够。场景关闭越位时显示规则未启用 |
| [referee.cpp:126–269][restart] | 从本次最终生效的 `buffer` 读取角球等判给结果，每次中断只记一次。实际开出另看执行者与真实接触。开球可直接结束定位球模式，不能依赖每帧 `game_mode` 变化计数 |
| [match.cpp:943–980][goal] | 在进球分支内，归属判定后调用 `OnGoal(*lastGoalTeam, lastGoalScorer, ownGoal)`。受益球队独立于进球人。指针为空仍记球队得分，避免现有 `RecordFact` 遇空直接返回而漏掉摘要 |
| [player.cpp:332–337、419–445][sendoff] | 发牌和实际离场可能相隔数秒。区分直接红牌、两黄离场和真正的 `SendOff`。以 `IsActive` 管理出场区间，门将离场后重新读取实际门将角色 |

**同一触球引发越位的顺序尤其重要。** [Team::SetLastTouchPlayer][last] 会同步调用 `Match::SetLastTouchTeamID`，再进入 `Referee::BallTouched`。应在写最后触球人之前保留动作上下文，返回后先处理关联判罚，再确认传球成功、关键传球和射门。越位接应不能一边计成功传球，一边计越位失权。第一批用现有射门口径并行对照，正式排除被吹停的动作时升规则版本。

## 4. 身份、时间和坐标先统一

### 4.1 换人只切换统计归属

[现有适配器](https://github.com/mengguangxuan/Football_club/blob/605e89e20ae484e2a8f98565ecf562aa2a6f1ea0/backend/src/main/scala/services/matches/utils/GrfMatchEngine.scala#L55)已按初始阵型顺序查找本段实际首发，但发给 GRF 的只有位置与角色。建议沿用该顺序，为参赛人分配本场唯一的整数编号 `person`。Scala 保存与 `AthleteId` 的对应表，传给 C++ 的是 `roster[side][slot] = person`。编号在开赛名单中固定，不依赖本段首发顺序。换人次序、同场调位和 0 分钟调整沿用 [ChangeMatchPlanMessage](../../backend/src/main/scala/services/matches/api/ChangeMatchPlanMessage.scala#L32)。

1. `side` 用 `Team::GetID()`，0 对应主队、1 对应客队。[场景构建器][scenario]可能按种子奇偶反转处理次序，`FirstTeam()` 不能表示主队。
2. 开段时按 [GetTeamState][getteam] 的 `GetAllPlayers()` 顺序，跳过没有 `CastHumanoid()` 的球员，建立本段原生对象到参赛编号的查找表。场上状态另读 `IsActive()`，不能靠删除红牌球员重排槽位。
3. 动作发生即把原生引用解析为参赛编号。跨步记录只留编号、时间与所需数值，不能将地址写入快照。确认延迟判罚时沿用候选发生时绑定的双方，防止换人后把牌记给替补。
4. 中场先封存旧段再重建查找表。两段同一个人交换位置仍合并为一行，换人产生两行。0 分钟修正首发只使用实际开场名单，未上场替补不产生统计。拒绝重复编号、越界槽位、跨队身份和用换人填回罚下名额。
5. `Player` 自身的牌、疲劳、动作和位置仍随 GRF 快照恢复。**切换统计编号不会将引擎里的旧球员物理替换为新人。** 若某槽已有延迟罚下或原生个人状态可能污染替补，标记冲突并禁止静默转嫁。真实换人对能力、疲劳和纪律的影响单独立项，不在统计补丁中重置 `Player`。

假设主队槽 10 上半场是 7 号参赛人，下半场是 23 号。前者射门 2 次进 1 球，后者射门 1 次未进。终场两行分别为 `7 → (2,1)`、`23 → (1,0)`。若其他人无人射门，球队为 `(3,1)`。不能在终场拿当前槽 10 重新解释三脚射门。

### 4.2 区分原生半场与经理操作时点

| 标尺 | 用途 | 注意事项 |
| --- | --- | --- |
| 本场物理步序号、步内序号 | 接触和判罚的先后顺序 | 暂停也会执行 `Process`，序号只排序。运动计时按有效物理区间累计 |
| GRF 的 `GetActualTime_ms()`、`GetMatchTime_ms()` 和阶段 | 原生犯规时间、比赛阶段诊断 | [BumpActualTime_ms][clock] 只在比赛进行时推进比赛时钟。裁判可以一次跳过数秒等待，不能拿实际时间差累计跑动 |
| 环境步 `info.step` | 适配器暂停和续跑、关键事件定位 | 当前配置 1500 步中场、3000 步终场。正式显示秒数按 `step × 5400 / 3000` 换算，开场负值归零。多件事可共用一秒，仍按物理顺序排列 |

如何给关键事件定位？在 [GameEnv::step][step] 更新 `context->step` 后，把自上次进度变化以来尚未定位的摘要绑定到当前可见步，保留各自的物理序号。暂停期间即已判定的事件另保留判罚发生时的原生时钟，不能用恢复比赛时刻覆盖。无需保留每步坐标。

**本机观测**采用现有 WSL 环境、项目 `build_scenario`、双方相同的测试阵容（GK、LB、CB、CB、RB、DM、CM、CM、LM、RM、CF）、无外部控制器，分别推进到 1540 步。下表是本次运行的观测值，未安装新统计补丁。坐标为 GRF 环境单位，第三列是第 1499 步到 1500 步左队单名球员的最大平面位移。

| 种子 / 反序 | 球的 xy（1499 → 1500） | 最大位移 | 1500 步返回的原生记录 |
| --- | --- | ---: | --- |
| 42 / 否 | (-0.289, -0.046) → (0, 0) | 0.415 | 1 次 `Touch` |
| 43 / 是 | (0.813, -0.215) → (0, 0) | 1.145 | 空 |

两次初始步均为 -1，1500 步的 `game_mode` 均为 Normal。只看环境观测会把重置误当成球员移动，也无法知道这次触球位于原生换半场之前还是之后。[裁判源码][half]还要求处于比赛进行中且不在定位球阶段。不能由两个样本推出原生阶段总在第 1500 步同步切换。

**建议保持教练操作时点不变。** 第一段请求返回前发生的动作属于原段名单，换人在恢复后的第一次推进之前生效。半场比分取第一段返回的正式比分。同时在 `SetMatchPhase`、`StopPlay`、`ResetSituation` 和经理分段处截断不能跨越的跑动、传球与控球连续性。相同边界重复通知只能关闭一次。切换阶段会 [RelaxFatigue][reset]，半场疲劳要在重置之前读取。

首批诊断记录原生阶段切换时的比赛时钟、步内顺序、比分和段末阶段。若发现原生下半场的有效射门、进球先于教练换人窗口，或下半段仍有上半场有效动作，保留证据，阻止把两种半场口径标成一致。先决定是否改变推进边界，再调整模拟。不要用坐标跳变推断中场或偷偷移动换人时刻。

### 4.3 统一场地

- 内部使用 GRF 原生米制坐标。球员用 [Player::GetPitchPosition][pitch]，球位和球速在临时镜像中读取时，对副本按 `isBallMirrored()` 还原。裁判已经保存为场地坐标的犯规点不能再次翻转。
- [场地常量][size]给出半长 55 m、半宽 36 m。取 `d = -team.GetStaticSide()`，进攻向坐标为 `u = (55 + d*x)/110`、`v = (36 - d*y)/72`，己方球门在 `u=0`，左路靠 `v=0`。判定分区时按三等分，边界归后一个区间，最外沿包含在末格。图表标明朝向，输出实际位置和队号即可复原。
- 当前 [Position 换算][scale] 用 54.4 和 -83.6 缩放。不要把回放的 0–100 显示坐标当米。新旧分区临界样本差异要记录。比赛暂停、重置、换人或瞬移期间不连接轨迹。

## 5. 按 `statics.md` 定义统计口径

下列为建议的第一版产品口径。**直接**表示已有明确执行或判罚位置，**组合**需要多次动作及上下文，**待验证**表示原生证据或定义还不足，**外部**由经理系统、分析模型或页面完成。阈值来自现有项目或下文提案，均随规则版本记录。完整覆盖的计数允许为 0。缺采、部分可见和分母为 0 必须能区分。

### 5.1 从控球到失权

只维护当前回合、最近一次有效传球、待决射门和对手接下来的一个回合。接球、失权、抢断和拦截共用一次易主判断，避免各算一遍。

1. **直接控制。** 按 `GetTeamState` 读取有效最后触球者且 `HasPossession()` 成立的球员，另观察 `GetBallRetainer()` 的建立和释放。[AI_HasPossession][control] 本身只判断高度、位置和相对速度，不能用任何一个满足者替代实际持球人。`GetBestPossessionTeam` 是到球时间比较。
2. **连续控球。** 活球时以有效控制或明确主动传射建立回合。球飞行中可暂时无人控制。两次同队控制之间的未决时长归原队，若下一次由对方控制或被中断，未决时长计入争议时间。控球率为本队归属时间除以双方归属时间之和，另报争议时间和有效覆盖。死球、定位球准备和重置不计。每个物理区间只入一个桶。
3. **传球结算。** 队友直接控制或一脚传射可确认接应。先结算上一脚，再打开新动作。传球人刚出脚时的残留控制不可算回传给自己。对手直接控制、出界、重新回到出球人分别记失败原因。判罚中断或段末缺证据时未判定。仅擦碰、意向目标和接球动画均不足以确认传球成功。
4. **失权结算。** 一次回合终止最多生成一次记录。分开运动战易主、判给对方的重启和正常射门结束。比分、半场结束、本队获得重启都不记技术失误。运动战夺回只在对方实际接管时产生。失权位置取原队最后可确认丢失控制或出球的位置，夺回位置取新队建立控制的位置，缺位置保留未知。
5. **观察后果。** 只跟踪对方紧接的一次运动战进攻。进球所在的最后一步先计后果，再关回合。对手连续补射只增加一次“失权后被射门”，保留射门数。死球、再次易主或半场结束即关闭，禁止跨到后续角球。没有个人责任证据时只展示“失权后被射门”，不贴“个人失误导致射门”标签。

| 情形 | 球队和个人如何记 | 排除项 |
| --- | --- | --- |
| 传给 B，C 直接截获 | 原队失权一次，A 传球失败，C 有可确认的截传才记拦截 | B 未接触，不记 B 失误。对方捡到折射球不自动算拦截 |
| B 尝试停球，未控制，C 接管 | “接球未控住”候选，保留出球者和接球者。只有排除不可接来球、干扰、主动趟球后才考虑技术失误 | 责任不明时两人都不扣。传球结果与个人责任分开 |
| B 已接住并带球，C 铲到球后其队接管 | 前一传成功，记录带球被断。排除犯规后给 C 一次成功抢断 | 带球被断和对抗失败可以共用证据，主因只取一个 |
| 明确争抢后落败 | 归为对抗失败，记录双方和结果 | 只有接近、没有明确参与者时用未知 |
| 越位后判对方任意球 | 一次越位终止，责任依据裁判被判者，单列死球失权 | 不再加传球失误或对方运动战夺回 |
| 射门后门将接住 | 结束射门回合，建立门将控制 | 不记射手传球失误或带球被断 |

失权主因按已确认的越位、带球被断、明确接球失败、直接传球失败、其他对抗失败、其他或未知择一。原因、责任人、后果分别保存。球队总数按主因分桶后可对账，个人技术失误之和不要求等于全队失权数。

**反击口径待验证。** 保留旧版“6 个环境步内被射门”作快速受威胁对照。建议另计“快速推进”。运动战夺回后 6 个环境步内，同一回合纵向净推进至少 10 m，且进入进攻三区或形成射门，才记一次。用包含阵地战、前场就地反抢和长传反击的固定样例校准，在确认规则前不将此代理值显示成正式反击次数。

### 5.2 传球、进攻和战术执行

| 指标 | 方式 | 计算与输出 |
| --- | --- | --- |
| 触球、传球成功率、传球网络 | 直接＋组合 | 每次真实接触只计一次。尝试 = 成功 + 失败 + 未判定。成功率分母为已判定。网络按实际传出人、接球人累计成功次数，保留两人本场编号 |
| 分区、近身压力、进攻三区传球占比 | 组合 | 按出脚点分区。对手在出球时距球 2 m 内记近身样本，近身不等于主动逼抢。三区出脚次数除以全部可定位出脚次数。各组保留尝试、成功、未判定 |
| 向前、渐进传球与带球 | 组合 | 对可定位成功传球，进攻向纵向增量大于 0 为向前，至少 10 m 为渐进。连续直接控球净推进至少 10 m 记一次渐进带球，释放、易主或中断后重置 |
| 关键传球、助攻、机会创造 | 组合 | 最后一脚成功传球的接球人直接形成射门，中间无其他球员主动处理或中断，记一次关键传球。射门被确认产生该人进球再记助攻。补射、乌龙、归属不明不自动继承。机会创造首版展示关键传球及对应射门，不与助攻重复相加 |
| 场势、左右路与中路 | 组合 | 场势为本队进攻三区触球数除以双方各自进攻三区触球总数。进攻通道按每回合首次进入进攻三区的位置分左、中、右，已在前场起始的回合单列 |
| 传中、中路渗透 | 组合／待验证 | 先报从禁区外传入禁区的成功次数，按出球点是否位于禁区宽度外分边路、中路。边路传入、传中尝试、高传分开。传中尝试需侧翼出脚和可确认的禁区目标或球路，不能以成功落点代替所有尝试 |
| 对方半场夺回、位置图 | 组合 | 新队建立控制时按新队方向判 `u > 0.5`，保存夺回点、时间、球员。定位球重启单列 |
| PPDA | 组合／待验证 | 以防守方方向 `u ≥ 0.4` 的同一区域，计算对手运动战传球尝试数 ÷ 本方有效防守动作数。分母拟含抢断尝试、拦截、其他有证据的争抢和犯规，同一争抢只记一次。覆盖不足时只展示已采动作及原“压迫参考比率”，不冒充完整 PPDA |
| 平均防线、越位陷阱 | 组合／待验证 | 每个有效样本求在场 CB、LB、RB 距本方门线的平均高度，再按时间加权。实际越位由裁判确认。[offsideTrapX][trapx] 是 AI 防线定位参数，缺少造越位尝试和失败分母，暂不报成功率 |
| 角球、越位、犯规、黄红牌 | 直接 | 统计正式判罚。区分判得角球与实际开出。出牌按决定记，二黄导致的离场可在时间线标注，不合成一次直接红牌 |

### 5.3 射门、防守和门将

| 指标 | 方式 | 计算与输出 |
| --- | --- | --- |
| 射门、进球、禁区内射门占比 | 直接 | 以实际触球点为准，禁区深 16.5 m、半宽 20.15 m，边线上算区内。分母为位置已知的射门数，另报位置缺失数。球队比分以受益队为准，不能反推每球都来自一次已识别射门 |
| 射正、门框 | 组合／待验证 | 已关联的正常进球确认射正。未受干预直接偏出或仅中框弹出记未射正。干预时用干预前已有球路判断是否有足够证据，保留预测与实际结果的区别。仅报告已判定数及未知数 |
| 门将扑救、关键扑救 | 组合／待验证 | 关联对手同一次射门、干预前具备射正证据、当时门将实际干预且阻止该球直接入网。接住、拨出分列。接回传、没收传中、打到身体后仍进球不算。扑出后补射另开射门。关键程度待有扑救难度依据再定 |
| 封堵、解围 | 组合／待验证 | 非门将干预改变对手射门球路才计有证据的封堵。明确紧急处理且解除本方威胁才计解围，证据仅覆盖特定 AI 分支时标部分。不得倒推每脚后场长传都是解围 |
| 抢断、拦截 | 组合 | 对手已建立控制时争抢触球并由己方接管、未被判犯规才算成功抢断。主动切断未完成的对手传球并接管算拦截。一次动作不能同时计两者 |
| 对抗成功率、被过 | 待验证 | 以实际参与的双方和争抢区间去重，控制结果明确且没有犯规才判胜负。记录胜、负、未决。持球者突破具体防守者且继续持球才考虑被过。失败尝试要从真实动画开始与结束取证，[候选命令][tackle]不能作分母 |
| 门将出击、高空球、出球策动 | 组合／待验证 | 门将传球复用传球统计，成功出球后同一回合形成射门计一次策动。出击需确认离位追球行为，高空球需来球高度、门将参与和结果，先报可证实的高球接住样本，不把全部离开门线的移动计为出击 |
| 阻止进球 | 外部 | 若指预期阻止进球数，需要射正后质量模型及实际失球口径。扑救数不能替代该模型 |

**球路采集的限制。** [Ball::CalculatePrediction][predict] 会在触球、调整旋转等路径中重复执行。门框碰撞应把首个物理步是否发生碰撞附在已有 `BallSpatialInfo` 上，只在 [Ball::Process][commitball] 提交该步时使用。不能在预测循环里计数。需要预测时，在干预改变球速**之前**读既有 `Predict(t)`，按 10 ms 间隔检查有效预测范围，超出范围保留未知。对照 [Match::CheckForGoal][goalcheck] 的过线平面与门框几何，不要用“向球门方向踢”代替射正。受干预、折射、扑出入网、中柱后入网和门线解围必须有独立样例，验证前整项只显示已确认部分。

### 5.4 球员表现、分析与展示

| 需求 | 归属和交付内容 |
| --- | --- |
| 分钟、首发、换人、体能 | Scala 使用有效阵容区间和 GRF 实际离场时间核对分钟。当前 [MatchParticipation](https://github.com/mengguangxuan/Football_club/blob/605e89e20ae484e2a8f98565ecf562aa2a6f1ea0/backend/src/main/scala/services/matches/utils/MatchParticipation.scala) 按计划区间统计，须补离场截断。正式体能取生涯结算。GRF 的 `1 - GetFatigueFactorInv()` 单独标为模拟疲劳，受原生半场恢复与槽位复用影响 |
| 跑动、高强度跑、冲刺、加减速 | C++ 对相邻有效运动战物理步累计平面米数。首版另用连续 100 ms 窗口平均速度算阈值跨越，5.5、7 m/s 和 ±3 m/s² 沿用旧口径起点。超过 15 m/s 的跳变剔除并记诊断数。区间中断后重新建立速度基准，按半场分列。不能按 90 分钟展示时钟放大米数 |
| 平均站位、热区、个人基线 | C++ 按相同有效样本累计 xy 和、样本数、[现有 10×6 网格](https://github.com/mengguangxuan/Football_club/blob/605e89e20ae484e2a8f98565ecf562aa2a6f1ea0/backend/src/main/scala/services/matches/utils/PlayerHeatmaps.scala)。按固定物理采样间隔取点，网格总和必须等于样本数。跨场个人基线由 Scala 从同规则、同模拟配置的历史报告建立 |
| xG、xGA、定位球 xG、xA、重大机会、射门质量 | C++ 按每次射门保留出脚位置、可用身体部位、来球类别、最近防守距离、门将位置、定位球来源、关联传球人和结果。定位球来源限定实际罚出后同一回合。模型与阈值未确定前不填数值。出脚时的特征和射后结果分列，未来 xG 只用出脚时可知信息，对方 xG 对应本队 xGA |
| 伤病、伤险、恢复、CMJ、士气与情绪 | 生涯系统补入已有事实。源码中的摔倒和体力下降不足以确认伤病或测量神经肌肉疲劳。医疗、训练、谈话、更衣室、球迷与媒体不进入 C++ |
| 对手威胁、战术效果、位置评分、三条洞察 | 两队对称输出，按半场、换人和战术生效时间保留必要分段计数。分析层可比较前后机会，引用具体球员、样本量及时间。没有战术执行证据不认定因果。位置评分须注明依据，洞察不足三条时不补造 |
| 速览、球队、球员及导出 | 速览用比分、半场、关键事件、覆盖和洞察。球队页用进攻、防守、失权分布和图表。球员页用本场身份、基础计数与进阶分项。三页和 JSON 同源。页面负责单位、分母、规则提示、低样本警告及训练或轮换建议。数据采全不等于结论置信度高 |

## 6. 让中场快照和报告保持简单

### 6.1 只在段边界跨语言

建议给 `GameEnv_Python` 增加两个方法，采用 Boost.Python 的基础值、列表和字典。以下为拟议调用顺序。所有统计判断、状态导入导出和段末校验都在 C++，Python 只搬运。

```python
# engine 创建后，复用现有 FootballEnvCore.get_state / set_state
saved = engine.set_state(snapshot) if snapshot else {}
native = engine._env
native.begin_statistics(segment, roster, saved.get("statistics"))

# 原有推进循环只调用 engine.step，另按需采样坐标
# 双轨验证期间可继续读取 take_facts 给旧链路
result = native.end_statistics(final_segment)
if final_segment:
    response["statistics"] = result["report"]
else:
    response["snapshot"] = encode(engine.get_state({"statistics": result["resume"]}))
```

- **建议复用已有封装。** [FootballEnvCore.get_state][pysave] 已经把调用方字典和自身状态交给 [GameEnv::get_state][save] 一起保存，项目也在其中放过 `last_owner`。将 C++ 导出的纯值续跑状态放入同一字典，双轨期保留旧字段。先恢复模拟，再将对应续跑值交回 C++ 并绑定本段名单。这样不改 [Match::ProcessState][nativeSave] 的二进制顺序，也无需另建统计中场表。
- **校验在恢复前后各一次。** SQLite 续跑记录外层保存版本、比赛键、段末步、构建标识。先验证外层和开场配置，再调用原生恢复，[GameContext][restore] 对不一致的场景常量可能直接报致命错误。恢复后检查内层比赛键、统计规则、原生进度、比分、名单历史与累计量。只读本服务生成的可信快照，不能接受前端提交的 pickle。
- **续跑值最小集合。** 比赛键、协议和规则版本、已处理至哪一步、步内顺序、上半场比分、所有累计计数和必要摘要、上段编号映射、仍未决的裁判关联。传球、带球、跑动、射门和反击观察窗在段末关闭，缺证据的结果标未判定。禁止保存 `Player*`、原生对象内存、全部触球流或回放帧。
- **允许回读，禁止重复累计。** 段末只封存一次，重复读取返回同一值。终场返回全场累计，Scala 不二次相加。新一场 `GameEnv::reset` 清空全部统计，同场 `Match::ResetSituation` 只清理短期关系。当前每半场启动独立进程，不能依赖进程内单例。
- **开关独立。** 回放关闭时仍调用相同的 `engine.step`，只跳过帧组装与存储。新协议中关闭旧 `take_facts` 写入后，统计仍必须一致。若取消旧回放输出，同步放宽 [GrfMatchEngine 的帧数校验](https://github.com/mengguangxuan/Football_club/blob/605e89e20ae484e2a8f98565ecf562aa2a6f1ea0/backend/src/main/scala/services/matches/utils/GrfMatchEngine.scala#L69)，按段末进度推进时钟，不能再依赖 `playback.last`。

### 6.2 第一份报告

下面是终场报告的**节选**，省略其余球员、时间线及版本元数据的具体构建值。字段名是提案。每个动作只在应展示或校验时保留摘要。

```json
{
  "schemaVersion": 1,
  "rulesVersion": 1,
  "throughStep": 3000,
  "halfTime": [1, 0],
  "score": [1, 0],
  "teams": [
    {"side": 0, "shots": 3, "ownGoalsFor": 0, "uncreditedGoals": 0},
    {"side": 1, "shots": 0, "ownGoalsFor": 0, "uncreditedGoals": 0}
  ],
  "players": [
    {"person": 7, "side": 0, "goals": 1, "shots": 2},
    {"person": 23, "side": 0, "goals": 0, "shots": 1}
  ],
  "coverage": {
    "goals": "complete",
    "shots": "complete",
    "shotsOnTarget": "notCollected"
  }
}
```

完整协议还包括比赛键、构建标识、段范围、场景参数和进球时间线。每名实际出场者都有一行，即使全为 0。计数按已启用口径标 `complete`、`partial` 或 `notCollected`，部分覆盖给已确认数、缺失原因和可知的未判定数。分母为 0 时比率为 `null`。涉及个人归属的缺失要能定位到具体队或指标，不能用全局一个布尔值。进球行保留受益队、进球者或空值、乌龙标记和时间。

Scala 复用现有身份、赛果和 API 能表达的值。只对版本、身份、比分、必要计数及覆盖范围建立明确校验，避免把 C++ 内部每个状态都翻译一次。正式保存前核对以下不变量。

- 每队正式进球 = 本队球员正常进球 + 对方乌龙送分 + 未归属进球。与 GRF 比分、进球时间线逐队一致。不要强制正常射门数大于包含乌龙的比分。
- 完整采集下球队射门等于出场者射门之和。成功传球数等于网络出边总数。已判定射正不超过射门。原生换半场、重启和换人永远不贡献瞬移距离。
- [AdvanceMatchMessage](../../backend/src/main/scala/services/matches/api/AdvanceMatchMessage.scala) 从旧版的播放帧和快照扩展到独立报告。中场只存续跑状态。终场通过 [afterPersist](https://github.com/mengguangxuan/Football_club/blob/958debb5e3c5ca7d2181d8ff853ce4941a1df784/backend/src/main/scala/services/career/tables/WorldFrameTable/WorldFrameWrites.scala) 在同一事务保存赛果、报告和可选回放，清理快照。正式报告按 `(world_id, match_id)` 唯一，写入失败抛出并回滚。已成功请求沿用操作回执。
- 切换后按已鉴权生涯直接查报告，统计请求不得调用 [MatchQuery](https://github.com/mengguangxuan/Football_club/blob/605e89e20ae484e2a8f98565ecf562aa2a6f1ea0/backend/src/main/scala/services/matches/api/analysis/MatchQuery.scala) 的回放读取路径。工作台加载也要避开 [WorldFrameTable.latest](https://github.com/mengguangxuan/Football_club/blob/958debb5e3c5ca7d2181d8ff853ce4941a1df784/backend/src/main/scala/services/career/tables/WorldFrameTable/WorldFrameTable.scala#L33) 的自动回放恢复。旧版逐条关系 API 若无消费者可单独退役，不为其保存全场原始动作。简略赛果与新比赛异常缺报要能区分。

## 7. 分批实施与验收

| 顺序 | 交付内容 | 通过条件 |
| --- | --- | --- |
| 0　确认边界 | 独立构建目录，接入只读阶段诊断、两个采集开关、首尾名单与步号 | 正反处理顺序都能解释 1500 步附近的触球、停表和重置，采集开关不改变模拟 |
| 1　最小比赛 | C++ 射门、进球、半场比分、出场行、快照封装、终场导出。接入 Scala 独立写入和读回，保留旧页 | 真实含换人比赛加固定动作样例通过，无回放仍能独立读取这几项，首轮到此为止 |
| 2　教练最常用的统计 | 实际传球、控制、重启、越位、犯规、牌、关键传球、助攻、失权及后果 | 球队易主与个人责任分开验证，失权发生区和对手夺回区能分别追溯 |
| 3　空间与战术 | 热区、跑动、渐进动作、传球网络、场势、防线和夺回图 | 改变回放频率或关闭回放不改变统计。对比旧口径，说明采样、方向与时间差异 |
| 4　高难度指标 | 射正、扑救、封堵、解围、争抢、被过、传中尝试、PPDA 与反击逐项校准 | 每项有正例、反例和未知例，未通过的指标保持未采或部分覆盖 |
| 5　切换展示 | 三页、导出、纯坐标回放，移除不再使用的旧推导 | 测试库隔离该场全部事件与帧，停 GRF 并重启服务后报告、筛选和导出不变。单独播放坐标仍能渲染 |

### 首轮测试清单

1. **C++ 规则单测。** 固定编号和最少动作序列。普通进球、乌龙、无进球者、点球、无触球的射门尝试、紧急大脚，以及换人前后同槽两人都实际射门。验证重复导出和新场重置。可让内部计数函数只接收解析后的编号，无需模拟假球员对象体系。
2. **绑定和续跑。** 在同一构建中从同一可信起始快照分支，比较连续运行、同进程分段和新进程恢复。连续分支也在同一位置执行逻辑分段与名单变更，仅跳过序列化。测试两次换位、0 分钟修正、红牌后槽位、错误构建、缺统计状态、过期进度和跨比赛串用。错误不得清掉原快照。
3. **真实 GRF 与非干扰。** 沿用 [GrfMatchSmoke](../../backend/src/test/scala/services/system/GrfMatchSmoke.scala) 及 [MatchReportSmoke](../../backend/src/test/scala/services/system/MatchReportSmoke.scala)。同一次推进对照旧 `take_facts` 与新计数。对固定起点和动作做统计开关 × 回放开关四组试验，逐步对照比分、球位、阵容位置、控制与判罚。先量空白重复运行的自然差异，不能只凭相同种子宣称等价。出现差异定位首个偏离步，禁止通过调 AI 修正统计。
4. **性能和事务。** 分别记录两半场耗时、峰值内存、快照和报告字节数、原生跨语言调用次数。对照目前 [45 秒进程超时](https://github.com/mengguangxuan/Football_club/blob/605e89e20ae484e2a8f98565ecf562aa2a6f1ea0/backend/src/main/scala/services/matches/utils/GrfMatchEngine.scala#L154)。统计额外跨语言调用按段计，报告大小由参赛人、格子和有用明细决定。测试库注入终场写入失败、重试及跨生涯同名比赛。
5. **首轮退出标准。** 保存一份可读的同场对照、原生换半场诊断、换人两行统计及无回放读回结果。只要第一轮能解释每一脚射门属于谁、能恢复中场并与比分对账，就可评审下一批。无需先迁移旧档、替换页面或建立完整比赛类型系统。

[data]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/data/matchdata.cpp#L28-L48
[mh]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/match.hpp#L52-L131
[team]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/team.hpp#L31-L69
[player]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/player/player.cpp#L70-L141
[types]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/gamedefines.hpp#L95-L239
[ball]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/ball.hpp#L31-L71
[refh]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/referee.hpp#L31-L92
[shared]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/defines.hpp#L253-L306
[cmake]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/sources.cmake#L306-L338
[cpp]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/CMakeLists.txt#L34
[ai]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/ai.cpp#L32-L79
[step]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/game_env.cpp#L304-L349
[task]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/gametask.cpp#L55-L63
[process]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/match.cpp#L847-L1021
[pyloop]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/gfootball/env/football_env_core.py#L191-L199
[touch]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/player/humanoid/humanoid.cpp#L333-L427
[pass]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/player/humanoid/humanoid.cpp#L429-L509
[shot]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/player/humanoid/humanoid.cpp#L512-L542
[panic]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/player/controller/elizacontroller.cpp#L1058-L1092
[deflect]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/player/humanoid/humanoid.cpp#L544-L645
[body]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/match.cpp#L1597-L1724
[duel]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/match.cpp#L1231-L1596
[foul]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/referee.cpp#L377-L558
[offside]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/referee.cpp#L309-L350
[restart]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/referee.cpp#L126-L269
[goal]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/match.cpp#L943-L980
[sendoff]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/player/player.cpp#L332-L445
[last]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/team.cpp#L260-L266
[scenario]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/gfootball/env/scenario_builder.py#L79-L90
[getteam]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/match.cpp#L759-L808
[clock]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/match.cpp#L1842-L1854
[half]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/referee.cpp#L93-L119
[reset]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/match.cpp#L461-L492
[pitch]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/player/player.cpp#L74-L81
[size]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/gamedefines.hpp#L244-L245
[scale]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/defines.hpp#L55-L57
[control]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/AIsupport/AIfunctions.cpp#L843-L864
[trapx]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/teamAIcontroller.cpp#L110-L151
[tackle]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/player/controller/playercontroller.cpp#L462-L525
[predict]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/ball.cpp#L135-L339
[commitball]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/ball.cpp#L572-L583
[goalcheck]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/match.cpp#L1121-L1157
[pysave]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/gfootball/env/football_env_core.py#L386-L404
[save]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/game_env.cpp#L283-L302
[nativeSave]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/match.cpp#L643-L757
[restore]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/main.cpp#L216-L235
