# GRF 比赛阶段、完整名单与通用换人设计

**建议把换人放在裁判已经决定怎样重启、还没有摆放球员的时刻。** 中场必定停在这个位置。比赛中的任意球、角球、界外球等也能停在这里。两者执行同一份阵容变更，随后由 GRF 原有的定位球逻辑安排站位、选主罚人、恢复比赛。

每名报名球员从赛前起就有独立的 `PlayerData` 和 `Player`。替补上场时才创建身体和控制器。外部教练提交“让谁上、让谁下、接下来怎么站”，只传名单编号和战术参数。对象的创建、引用和销毁都留在 C++。这样既能真正换一个人，也能让下场者保留自己的进球、黄牌和出场时间。

本文是设计稿，依据本地 GRF `3d9e754720a95621bba6475c4d3b0d56fe919014` 与项目的 [grf_facts.patch](https://github.com/mengguangxuan/Football_club/blob/3e5513e54c7f8ad19e8e4fa5833186b6144226ce/backend/tools/grf_facts.patch) 静态审计。以下新接口均待实现。沿用[球员能力方案](grf-player-attributes.md)的 22 项能力和[单场统计方案](../statistics/grf-cpp-statistics.md)讨论后的方案 A。涉及按固定步号换半场、用最新名单解释旧槽位、场上与名单共用下标的部分，以本文为准。

## 1. 先看一场比赛

假设主队 9 号首发，上半场进一球。中场教练换上 19 号，随后又在第 63 分钟要求换下 19 号。下面的号码仅供阅读，程序靠报名身份匹配。

| 时刻 | GRF 的实际状态 | 教练与统计看见什么 |
| --- | --- | --- |
| 赛前 | 11 名首发激活，另有 12 个未激活的 `Player` | 23 人都能查到自己的能力。首发在开场时开始计时 |
| 上半场进球 | 槽 8 指向 9 号，原生判球有效 | 9 号的 `goals` 加一 |
| 45:00 | 最后一个物理步完成，`HalfTime`，下半场尚未摆位 | 可以保存、退出、重进、反复修改草稿。时间与体能不动 |
| 确认中场调整 | 槽 8 改指向 19 号，9 号结束出场，进入 `2ndHalf` | 9 号仍有一球。19 号从本人初始体能、零进球开始 |
| 63:00 | 运动战，教练请求 21 号换 19 号 | 只登记意图。19 号继续踢，仍能传球、进球或被罚下 |
| 63:17 | 裁判已判界外球，尚未选掷球者，换人通过复核 | 19 号本场踢了 18 分 17 秒。21 号有资格成为掷球者。共用掉两次换人名额 |
| 90:00 | `FullTime` | 从三人的对象分别导出统计。槽 8 从未拥有进球数 |

同一时刻也可以只调整两名在场球员的位置，或者只改阵型深度、宽度等已有战术参数。没有新人入场就不消耗换人名额。具体可调参数以引擎实际读取为准。

## 2. 哪些机制已经存在

| 源码入口 | 现有行为 | 对设计的约束 |
| --- | --- | --- |
| [e_MatchPhase][phase]、[Referee::Process][half] | 只有赛前、上半场、下半场。达到 `1800 * second_half` 后直接停球、安排开球并切下半场，仍可能继续执行本次出界判定 | 增加中场与终场，阶段边界只处理一次，避免开球被覆盖 |
| [RefereeBuffer][buffer]、[重启准备][prepare] | 已有球权相关字段、位置、停止、准备、开球时间、主罚人和 `endPhase`。准备时重置场景，两队各自安排定位球 | 保留一份裁判决定。暂停只延后执行 |
| [Match::Process][tick]、[进球结算][goal] | 裁判在临时镜像中执行。球员与球处理后才推进时钟、判进球及乌龙 | 只在完整物理步之间向外返回，先确认压哨进球 |
| [TeamData][teamdata]、[Team::InitPlayers][init] | 先硬编码 11 份数据，再按阵型人数 resize。建队循环已有“只激活前 11 人”的意图 | 直接扩到 23 会有空数据指针。必须拆开名单长度和阵型长度 |
| [Activate / Deactivate][activate]、[PlayerBase][base] | 激活创建 `Humanoid` 和 `ElizaController`，停用隐藏身体并脱离控制。镜像会直接访问身体 | 可以复用对象生命周期。未上场的人不能进入场上循环 |
| [GetTeamState][observe]、[开球摆位][kick] | 观察遍历所有带身体的球员，包括已隐藏者。开球代码按两队槽位索引取位置，有时借用对方的开球站位 | 不能把完整名单直接塞进 `GetAllPlayers()`，也不能在红牌后压缩槽位 |
| [Match::ProcessState][snapshot]、[EnvState][pointer] | 以注册表下标保存 `Player*`，找不到对象会触发致命错误。先读心理图像和球队引用，再读球员 | 快照必须先恢复对象身份，再恢复场上关系与动态状态 |

## 3. 阶段与暂停怎样落到 C++

### 3.1 只扩展一个比赛阶段枚举

在 `src/gamedefines.hpp` 的 `e_MatchPhase` 中增加 `e_MatchPhase_HalfTime`、`e_MatchPhase_FullTime`。保留 `Match::matchPhase`，所有转移都由 `Match` 校验。`e_GameMode` 继续表达重启种类，`inPlay` 和 `inSetPiece` 继续控制物理与裁判流程。

```text
PreMatch ──首次准备开球──▶ 1stHalf ──上半场结束──▶ HalfTime
                                                     │
                                          确认调整或原阵继续
                                                     ▼
FullTime ◀───────────────下半场结束────────────── 2ndHalf
```

普通死球窗口保留当前半场。给 `RefereeBuffer` 增加递增的 `restartId` 和 `prepared`，排定一次新重启才递增，裁判延迟准备时间不换编号。`Match` 持有当前开放的 `windowId`，沿用该次 `restartId`，0 表示关闭。`HalfTime` 必有窗口，`FullTime` 永远没有。到达教练指定查看时间只会返回当前状态，不能凭此换人。

同一场比赛只有一条推进路径。首版针对项目实际使用的内置 AI、无外部操控、无实时渲染场景启用经理模式。通用 GRF 环境仍按自己的训练规则运行。经理模式拒绝混用普通 `step()` 和经理推进，以免绕过窗口。

### 3.2 以哪个钟为准

- **比赛时间**用 [`Match::BumpActualTime_ms`][clock] 内的 `matchTime_ms`。它仅在 `IsInPlay()` 时递增，含已经鸣哨的定位球等待。经理模式配置 `halfEndMs = 2_700_000`、`fullEndMs = 5_400_000`，与项目 `second_half = 1500`、`game_duration = 3000` 的原有标度一致。绑定时一次换算并校验，避免两份独立配置。
- **裁判时间**沿用 `actualTime_ms`。它在死球时也会走，关闭动画时还会[一次跳过等待][foul]。只能用它安排重启和判罚延迟。暂停后两个钟都冻结。
- **环境步号**只作诊断。[GameEnv::step][step] 默认一帧做 10 个物理步，帧末仍在比赛中才增加 `context->step`。第 1500 步不能保证停在下半场第一次触球之前。新增单调 `physicsTick`，每次真正执行一次 `GameTask::ProcessPhase` 加一，作为同一比赛时刻的排序依据。

首版建议固定 45/90 分钟，按跨过阈值的第一个完整物理步封段，展示和计时区间在边界封顶。`matchTime_ms` 的递增也在该步限到当前半场上限，防止余量挤占下一半场。先结算该步已发生的进球和已确定的判罚，再结束半场。未执行的普通重启取消，未裁定的犯规候选不自行变成红黄牌。**这个简化版本不延长比赛等待点球罚完，也不含补时、加时和点球大战。** 若以后需要延长，改裁判结束条件即可，换人逻辑无需调整。

### 3.3 精确停止点

1. 将[原换半场分支][half]中安排开球的语句提成 `Referee::ScheduleKickOff`。经理模式关闭原来直接切至下半场的分支。首次开球沿用原有 `PreMatch` 路径。只在首次准备开球时进入上半场，移除经理模式下定位球结束处的重复检查。
2. 在 [`GameTask::ProcessPhase`][task] 完成后、下一次 `Match::Process` 镜像前检查阶段。此时判球、镜像还原、相机和本步缓冲工作都已结束。不要在 `BallTouched`、`CheckFoul` 或 `Player::Process` 的调用栈中途暂停。
3. 到中场时先执行已判定的罚下，封存比分与上半场统计，停止比赛和未完的定位球，清理失效的重启与犯规引用。保留原来 `LeftTeamOwnsBall() ? 1 : 0` 的下半场选择，使用初始场景判断开球方。令 `endPhase = true`、`taker = nullptr`，预定开球，进入 `HalfTime` 并立即返回。经理模式将这次 `prepareTime` 设为当前裁判时间，`startTime` 保留准备后 200 ms，省掉原来准备前的 100 ms 过渡。此时未执行 `ResetSituation`，也未重设随机种子或开球。
4. 到终场时先执行已判定的罚下，再停止比赛和定位球、关闭重启与窗口，封存统计并返回 `FullTime`。优先级为半场结束或终场、普通重启、指定查看时间。撞在同一步只返回最高优先级结果。
5. 中场确认后，在同一窗口执行第 5 节的变更，切到 `2ndHalf`。下一步重用 [`Referee::Process → PrepareSetPiece`][prepare] 的镜像、随机种子、场景重置、定位与鸣哨顺序。恢复操作本身不调用另一遍 `PrepareSetPiece`。不借用 `reverse_team_processing` 做中场换边，该配置控制运算顺序。场地朝向沿用 GRF 的表现方式。

### 3.4 普通重启怎样共用这个窗口

把出界、进球、[越位][offside]、[犯规][foul]等写入缓冲的分支收口到一次排定操作。保留源码各自的球权和时间计算。`buffer.teamID` 与 `setpiece_team` 在[进球后的开球][out]中可能不同，必须逐字段保存。教练不能改判球权、球的位置和重启种类。

```cpp
// 拟加在 Referee，窗口检测与真正摆位共用此条件。
bool Referee::ReadyToPrepare() const {
  return buffer.active && !buffer.prepared &&
         !match->IsInPlay() && !match->IsInSetPiece() &&
         match->GetActualTime_ms() >= buffer.prepareTime;
}
```

经理模式在真正准备时置 `prepared = true`，开始时要求已准备且 `now >= startTime`，仍在等待的延迟调用 [`AlterSetPiecePrepareTime`][delay]。原有两个等号改成带一次性标记的判断，以涵盖快进跨过目标时间。不要只改成 `>=`，否则每一步都会把球员送回原位。

首版普通窗口允许界外球、角球、球门球、任意球、点球准备前和进球后的中圈开球。赛前开球走报名修正，中场开球由阶段接管。运动战、裁判掌握有利、已经摆好定位球、门将持球本身均不开窗。只有调用者要求“下次死球停下”才停，未请求时正常推进。恢复后用已消费的 `restartId` 防止同一准备点再次开窗。

## 4. 一份报名名单，两个访问入口

### 4.1 谁拥有什么

| 位置 | 建议存放 | 生命周期 |
| --- | --- | --- |
| Scala `MatchPlan`、`participants` | 原有 `AthleteId`、赛前名单与能力冻结值。每队首发按初始槽位顺序，随后按报名顺序列替补 | 首次推进前允许修正。开赛后名单顺序不可变 |
| [`ScenarioConfig`][config] | `left_team/right_team` 各 11 个 `FormationEntry`。另加两队完整球员输入，扩展能力方案的批量入口 | 构造与续跑共用同一份原始输入 |
| [`TeamData`][datah] | `formation` 长度 11，`playerData` 长度 11 至 23。`GetPlayerData(i)` 的 i 明确表示报名下标 | 持有所有 `PlayerData`，每人一份，赛后统一释放 |
| `Team::squad`，新增 | `std::vector<std::unique_ptr<Player>>`，报名顺序固定 | 唯一拥有者。下场和罚下都不销毁对象 |
| `Team::players`，保留 | 原有 `std::vector<Player*>`，经理模式始终 11 个非空槽。`GetAllPlayers` 仍只返回这些槽 | 换人或调位时一次替换整组指针。被罚下者留在原槽但处于 inactive |
| `Player` | 对应一个报名人，保存报名下标、个人统计、在场区间、牌和体能 | 用 `IsActive()`、是否有过入场记录、是否被罚下推导当前资格 |

身份映射只有一条路径。`(side, squadIndex) → AthleteId` 由 Scala 冻结保存，`players[slot] → Player → squadIndex` 由 GRF 提供。`slot` 是当前阵型位置，`squadIndex` 是队内报名编号，二者都从 0 开始。`stable_id` 仍用于引擎调度，球衣号仍用于展示。它们都不承担跨进程业务身份。两队报名时校验同一人不能重复或跨队出现。

```text
TeamData.playerData    [ A的能力, B的能力, ... , L的能力, M的能力 ]
Team.squad             [ A本人,   B本人,   ... , L本人,   M本人   ]
                          ↑                       ↑
Team.players[0]           └── 换人前               └── 换人后
TeamData.formation[0]  [ 该槽位当前的角色、基本位置、开球位置 ]
```

[`PlayerBase::playerData`][baseh] 已经是 `const PlayerData* const`。按这个设计无需解除 const，也无需复制旧球员的内部状态。给 `Team` 增加 `GetSquad()`、`GetSquadPlayer(i)`，只供名单、换人、快照和统计导出使用。无需再建首发、替补、退场者三套比赛对象。

### 4.2 建队顺序

1. [`ScenarioBuilder.AddPlayer`][add] 每队仍调用 11 次。新增 `settings.set_squad(side, rows)` 承接原能力输入，每行含稳定身份、22 项 `PlayerStat` 和可选初始体能。绑定层校验完整性、值域和首发顺序。默认首发占报名下标 0 至 10。替补不需要虚构的场上坐标。
2. [`MatchData`][mdata] 构造两队 `TeamData` 时传入对应名单。经理模式跳过内置 11 人模板，按名单构造 `PlayerData`。沿用合法外观默认值、`PlayerProperties` 和 [`UpdateValues()`][values]，确保速度缓存同步。[两个原构造路径][rng]都会取随机肤色，新增经理输入构造函数应显式给定外观，避免多报几个替补改变比赛随机序列。
3. 将 `InitPlayers` 中选球衣、取节点、调用 `Activate` 的部分提成 `Team::ActivateSlot(slot)`。先把首发对象放入 `squad` 和 `players`，再激活。沿用 `playerNode`、`GetContext().fullbodyNode`、`colorCoords`、`GetAnimCollection()` 和该槽的门将或普通球衣。
4. 按[原顺序][create]建完双方首发和裁判，再按固定顺序为两队追加替补 `Player`，创建后隐藏姓名标签，不调用 `Activate`。因为[构造时分配 stable_id][base]，且[战术计算按编号错峰][schedule]，提前创建主队替补会改变客队首发的执行时点。未上场替补不参与镜像、碰撞、心理图像、AI、观察或渲染。
5. [`Team::Exit`][init] 删除原先逐个 `delete players[i]` 的循环。先断开控制和引用，清空槽位，再清空 `squad`，随后释放球队节点。保留 [`Match::Exit`][exit] 先球队后 `MatchData` 的顺序。已换下球员保留隐藏身体直至清场，首版每队至多比首发多激活五套，量测内存后再决定是否提前释放。

通用场景若继续走同一套所有权代码，用实际场景人数构建槽位和名单。不要把项目的 11 人约束施加到 GRF 的小场训练场景。

## 5. 通用换人操作

### 5.1 传目标阵容，按人求差集

沿用 [`LineupRules`](../../backend/src/main/scala/services/matches/utils/LineupRules.scala) 的 11 名首发、最多 12 名替补、最多换 5 人、退场不能再上。当前没有规定三次换人窗口，首版也不额外添加。赛前、比赛中、罚下后的校验要分别处理。

```cpp
// 接口草图。一个窗口一次提交双方的最终方案，无变更的一方可省略。
struct TeamChange {
  int teamId;
  std::array<int, playerNum> squadAtSlot;  // -1 仅表示已被罚下的锁定槽
  std::vector<FormationEntry> formation;   // 空则保留，非空为 11 个
  TeamTactics tactics;
  bool changeTactics = false;
};

// 只接受当前开放的窗口，校验失败时该窗口仍可编辑。
Match::Resume(windowId, changes);
```

`TeamChange` 是一次调用所需的参数。沿用原生 [`FormationEntry`][formation]、`e_PlayerRole` 和 `TeamTactics`，没有额外的足球运动模型。给 Scala 的回执包含窗口编号、生效比赛毫秒、物理步序、每队实际离场和上场的报名下标、最终槽位映射、罚下锁定槽与剩余名额。复用原有 `Substitution` 的进出名单，允许同批多人与调位，不按数组顺序猜测一对一替换。

令 `old` 为当前活跃球员集合，`next` 为目标槽位去掉锁定槽后的集合。先检查所有非负编号唯一且属于本队，再计算如下结果。

| 集合 | 规则 | 操作 |
| --- | --- | --- |
| `old − next` | 必须仍在场且没有待执行的罚下 | 结束本次出场，停用，保留个人累计 |
| `next − old` | 必须已报名、从未上场、没有退场记录 | 激活本人的对象，开始出场，消耗一个名额 |
| `old ∩ next` | 允许调位、改角色 | 保留对象、体能、牌、进球和连续出场时间 |
| 两边均不在 | 未上场、已经换下或被罚下 | 不触碰现有个人记录 |

进出人数必须相等，所有锁定槽原样保留，活跃槽恰有一个门将。即使上一次出场不足一秒，也靠入场记录禁止回场。`playedSeconds == 0` 单独使用会漏掉这种情况。双方全部校验通过后才能开始修改。窗口内反复编辑只保留最终提交，避免中间草稿浪费名额。

### 5.2 按这个顺序应用

1. **先处理判罚。** [`GiveRedCard`][cards] 先加牌，[`SendOff` 的调用][schedule]还要等生效时间。无动画时裁判会先快进再设置延迟，准备点可能早于实际退场。经理模式将 `cards > 1` 且尚在场的已判罚球员，在每次重启准备前、阶段结束前统一调用一次[原 `SendOff`][sendoff]，即使没有教练请求也执行。保留原来最后一人的保护，无法维持有效阵容时返回明确错误。在 `SendOff()` 内统一登记罚下与结束出场，覆盖原定时触发和准备前提前执行两条路径。已退场者不重复结算。先更新锁定槽、出场区间和门将，再向教练开放窗口。
2. **校验并暂存。** 核对场次、快照版本、窗口、双方集合、名额、最终阵型与战术值。以旧槽位数组生成两份临时目标数组。锁定处的 `-1` 还原为原被罚下者指针，永远不把空指针传给 GRF。对外部可预见错误返回原因，保留窗口和已判罚事实。
3. **让旧人离场。** 按固定球队和原槽位顺序，关闭离场者计时与未结统计，再在原映射仍有效时调用 `Player::Deactivate()`。只换人时不调用 `SendOff()`。旧人从 `players` 移出，仍留在 `squad`。
4. **一次安装两队位置。** 先写 `TeamData::formation` 和完整槽位指针，再对新人调用 `ActivateSlot`。[`GetFormationEntry(Player*)`][init] 会反查槽位，顺序颠倒会断言失败。留场者只更新 `dynamicFormationEntry`，不重新激活。新增人使用本人的 `PlayerData`、赛前体能和全新控制器。批处理期间不运行物理步、不导出半成品。
5. **中场才恢复体能。** [原 `SetMatchPhase`][reset] 每次都会调用两队 `RelaxFatigue(1.0f)`，[实现][relax]是加值后封顶。经理模式把这个副作用移到 `HalfTime → 2ndHalf` 的单次确认，只给两半场连续在场的人调用 `RelaxFatigue(delta)`。首轮可用 `delta = 0.10` 做测试，即 0.72 变 0.82，0.96 变 1.00。该值是待调的游戏参数。替补用本人初值，普通换人、读档、打开界面不恢复。赛后生涯体能由 Scala 单独结算。
6. **恢复引用并重启。** 关闭窗口、记下已消费编号。紧接着进入原生准备步骤，先后完成 `ResetSituation`、两队 `PrepareSetPiece` 和选择主罚人。首个准备步结束后才允许再导出可续跑状态。失败时丢弃此 worker 的修改，从上一份持久快照重试，禁止把一半成功的调整写入存档。

### 5.3 必须核对的引用

| 引用 | 复用和补齐方式 |
| --- | --- |
| `ballRetainer`、`mentalImages`、最后触球、进球者、越位名单 | 先把已发生事实按报名人入账。[`Match::ResetSituation`][reset] 和 [`Referee::PrepareSetPiece`][prepare] 已清理大部分引用。历史判罚始终指原本人，不能自动改指接班者 |
| 球队和比赛的 `designatedPossessionPlayer`、`mainSelectedPlayer` | [`Team::ResetSituation`][teamreset] 会选 `players.at(0)`，可能已被罚下。改选首个有效球员并同步比赛级指针。主控人已离场则清除并按原规则重选，不能只依赖有外部控制器时才执行的 `DeselectPlayer` |
| 主罚人、盯防、前插、施压、支援、对手信息 | [`Player::ResetSituation`][playerreset] 与 [`TeamAIController::Reset`][aireset] 已清盯防、前插、施压等。补清双方 `forwardSupportPlayer` 与 `tacticalOpponentInfo`，在首次读取前重建对手信息。新的主罚人从有效阵容选择 |
| 门将 | 沿用 `SendOff` 让一名在场者临时担任门将，原门将槽锁定。若换上替补门将，必须另下一名在场者，并在剩余位置上明确唯一门将。`GetGoalie()` 按活跃角色查询。门将球衣或角色专用控制缓存需同步刷新 |

### 5.4 换阵与战术

[`TeamData` 构造][positions] 从内置位置和角色计算 `position`，场景覆盖的是 `start_position`、角色等。只传入新的开球坐标，比赛中的基本站位可能仍是旧值。经理模式在首次建队和重排时共用相同的坐标转换，明确填入两个位置。首版用经理指定的基本位置作为 `position`，另给符合开球要求的 `start_position`。不对已经换算过的坐标再次缩放。

[原开球逻辑][kick] 有时从另一队同下标取得 `start_position`。经理模式按己方当前阵型生成开球队和非开球队两种站位，结合实际开球方、`GetDynamicSide()` 和球位置安排中圈接球人，验证开球方触球者与预期一致。保留原来的重启控制器和定位流程，防止一队换阵改变另一队站位。

战术写入 `TeamData::tactics.userProperties`，复用 [`UpdateTactics()`][tactics]。优先接入[确有修正系数][mods]的 `position_defense_width_factor`、`position_offense_depth_factor` 等，按原生范围校验并重算 `liveTeamTactics`。`lazy` 和 `controllable` 首版固定，避免留场者控制器与新配置不一致。对还没有消费路径的经理指令明确返回不支持。完成真实参数和站位验证后再放开 Scala 现有的赛中战术限制。

## 6. 如何让经理真正接管比赛

### 6.1 以 C++ 的返回原因为准

只在 `Match::Process` 加一个 `return false` 不够。[`GameTask`][task] 仍更新相机，[`GameEnv::do_step`][dostep] 还会继续循环。外面 [`FootballEnvCore.step`][pystep] 又会自动跳到能返回 `is_in_play` 的时刻。当前原生 [`GetState`][observe] 还会在 `actualTime_ms == 1900` 时提前报告比赛进行中，此时距首次开球还有 100 ms。不要用这些条件表示经理暂停。

建议在 `GameEnv` 增加经理推进入口，复用原有的 `GameTask::ProcessPhase()`。将原 `do_step` 的单物理步调用提取出来，供两个入口共用。项目 worker 设置 [`players = []`](../../backend/tools/grf_match.py#L130)，首版可以省去实时渲染和外部动作采集。

```text
advance_manager(targetMatchMs, stopAtNextRestart)
  已终场或已有开放窗口        → 原样返回，执行零个物理步
  循环
    检查半场结束或终场        → 封段，返回 HalfTime 或 FullTime
    若裁判准备重启            → 先执行已判定的罚下，仅普通重启按请求返回 Restart
    达到指定比赛时间          → 返回 TargetReached，无换人权限
    原生 ProcessPhase 一次    → 更新物理步序、统计和到期的回放采样

resume_manager(windowId, changes)
  一次校验和应用双方调整，允许空数组
  消费窗口，运行一次正常准备步，返回实际生效回执和新状态
```

`TargetReached` 如果恰好落在普通重启准备点，下一次申请死球窗口时先检查当前缓冲，允许零步返回 `Restart`。首次开球不能触发这个分支。

经理推进和确认共用单步函数，包括边界检测、计数、采样与错误处理。恢复前不允许单独执行这个函数。每完成 `physics_steps_per_frame` 个物理步，沿用 `GameEnv::step` 帧末的计步和控制器清理，保存帧内余数。暂停不补齐这一帧，不重复发动作。每次调用有物理步上限，若裁判无法恢复比赛则携带阶段、两种时钟和重启编号返回错误，不能靠无限循环等到 90 分钟。

[`ai.cpp`][binding] 只负责校验和转换参数，复用 `ContextHolder`，在无 Python 回调的推进期间释放 GIL。返回值至少有 `reason, phase, matchTimeMs, actualTimeMs, physicsTick, windowId, restart, score, squads`。只有 `FullTime` 对应 `game_done`。每次 `resume_manager` 的回执以执行前的换人时刻为准。

[`FootballEnvCore.reset`][pyreset] 经理模式在原生重建完成后直接读赛前状态，省去等待开球的循环。经理调用绕过普通 `step` 的奖励、`game_duration` 终止和自动跳过死球逻辑。[`set_state`][pyrestore] 中的 `assert self._retrieve_observation()` 改为先读取再按阶段校验，允许中场、死球和合法查看点。普通环境保持原行为。Python 只搬运输入、输出和快照。

### 6.2 交互与自动推进

| 操作 | 调用与结果 |
| --- | --- |
| 推进到中场或终场 | 以阶段终点为目标，关闭普通死球暂停。到中场一定交还控制权 |
| 想在第 63 分钟看情况 | 推进至 `3_780_000` ms，保存此刻状态。可查看和拟定换人，不能把运动战改成死球 |
| 已决定要换人 | Scala 保存待执行计划，推进到下一个合法窗口。若计划仍有效，可在同一 worker 内调用确认，再返回实际生效时刻。也可以只停下来让教练确认 |
| 请求后先到中场 | 将未执行草稿带到中场复核，合并为一次提交。教练可以取消或修改 |
| 请求后目标被罚下 | 保留已经发生的比赛与红牌，返回窗口和失败原因。草稿失效，名额不扣，重新选择 |
| 终场前没有合法机会 | 待执行计划过期，未换上的球员没有出场时间和换人记录 |

当前 [GrfMatchEngine](https://github.com/mengguangxuan/Football_club/blob/dfac800ea3a4a5e07135cdcf97ffed66895b39c4/backend/src/main/scala/services/matches/utils/GrfMatchEngine.scala#L49) 一次请求固定跑到 45 或 90 分钟，且同步等待子进程。首版增加“推进到指定时间”和“推进到下次死球”，让玩家在请求之间操作。暂停时保存快照并结束 worker，不占着数据库事务等人。已经在运行的半场请求不会接收第二条实时指令。若要边看边临场叫停，后续可按小段推进，仍用同一窗口协议。

## 7. 读档后怎样保证还是那个人

### 7.1 三类数据分开保存

| 数据 | 保存位置和时机 |
| --- | --- |
| 不可变的开赛输入 | Scala 随比赛保存名单顺序、身份、首发阵型、能力、初始体能、规则、随机种子和构建版本。每次重建使用同一份 |
| 会改变比赛结果的状态 | 原生 `EnvState`。扩展阶段关联的窗口信息、当前阵型和战术、槽位上是哪名球员、罚下锁定、换人用量、帧内余数、统计及尚未结束的动作。原有时钟、阶段、球、裁判和随机数仍走原序列化 |
| 尚未生效的教练意图 | Scala 按比赛、操作编号、预期版本存储。与已生效计划分开。快照指向的实际阵容不能被草稿覆盖 |

### 7.2 改造 `ProcessState` 的顺序

[`GameEnv::get_state/set_state`][nativeio] 先写入或取出 Python 字节块，再执行原生恢复。Python 要等 C++ 返回才拿到字节块，所以不能靠 Python 在恢复后补建替补。建议在原生状态前部加入版本和名单指纹，在 Scala 外层同步校验构建、版本、场次和名单。拒绝旧格式，不做历史迁移。

1. 用赛前输入建立与开赛一致的 `Match`、两队全部 `Player` 和裁判。读入原生头部和两队的 11 个槽位下标、锁定标记、当前 `FormationEntry` 和战术。检查范围、唯一性、队别与名单指纹后才解引用。此段不包含任何 `Player*`。
2. 在正常坐标系一次安装目标槽位。将已离开的原首发隐藏并脱离控制，为当前槽位上缺少身体的替补调用构造用的激活逻辑。罚下者占槽也要有隐藏身体。恢复构造不记入场、不扣名额、不调用换人或体能恢复。把这些可能消耗随机数的操作放在 [`GameContext::ProcessState`][context] 读回 RNG 之前，仍遵守其场景常量检查。头部的读取和写入位置完全对称。
3. 进入 [`Match::ProcessState`][snapshot] 时沿用镜像规范化。`state->SetPlayers(...)` 按 `first_team` 后 `second_team`、队内固定报名顺序注册**所有人**。镜像和场上处理仍只遍历槽位。此后心理图像、控制器、球队、持球者、裁判和判罚引用均能指回本人。即使 19 号已经下场，旧引用也不会变成 21 号。
4. 把 `Player` 状态分为两段。全员逐人保存个人统计、出场区间、纪律状态、体能；仅槽位上的人按槽序执行身体、控制器和运动状态序列化。将共有字段从[原 `Player::ProcessState`][playerreset] 与 [`ProcessStateBase`][baseio] 移出，避免重复覆盖。原来无条件调用的 `humanoid->ProcessState` 只对有身体的槽位执行。离场者即使在原进程还留有隐藏身体，也不影响序列化布局。
5. [`MatchData::ProcessState`][mdata] 原本只保存比分和近期控球数据，不能还原 `TeamData` 的当前阵型和战术。头部保存的阵型调用 `FormationEntry::ProcessState`，包含 `start_position`。不能只比较 `operator==`，它没有比较开球位置。另存 `userProperties`，保留控制器原有的基础和实时战术快照。
6. 最后恢复[裁判缓冲与犯规信息][refio]、窗口、阶段和计数，核对槽位、活跃人数、比分、出场区间及指针。停在窗口时，读档后第一次查询必须仍返回同一窗口。读档不得自动摆位、重新结算进球或重放换人。

### 7.3 与经理后端、统计、回放的边界

| 项目位置 | 需要调整的行为 |
| --- | --- |
| [StartMatchMessage](../../backend/src/main/scala/services/matches/api/StartMatchMessage.scala#L31) | 现有 `participants` 已收集双方首发和替补。用两队初始 `MatchPlan` 确定顺序，避免直接依赖 `state.athletes.filter` 的排列。只在尚未推进的 `PreMatch` 允许重新报名 |
| [ChangeMatchPlanMessage](../../backend/src/main/scala/services/matches/api/ChangeMatchPlanMessage.scala#L32) | 现在会立即追加方案和增加换人用量。赛中先保存草稿，回执确认后才写 `PlanApplied`、`Substitution` 和名额。一场比赛按版本和操作 ID 去重，旧窗口冲突时重新读取 |
| [LineupRules](../../backend/src/main/scala/services/matches/utils/LineupRules.scala#L15)、[MatchParticipation](https://github.com/mengguangxuan/Football_club/blob/dfac800ea3a4a5e07135cdcf97ffed66895b39c4/backend/src/main/scala/services/matches/utils/MatchParticipation.scala#L8) | 赛前仍填满 11 槽。赛中允许罚下锁定槽，活跃阵容可以少于 11 人。用 GRF 实际入场、离场和罚下的半开区间 `[inMs, outMs)` 汇总，最后转秒。避免从最近方案推算被罚下者踢满比赛 |
| [grf_match.py](../../backend/tools/grf_match.py#L139)、[GrfMatchEngine](https://github.com/mengguangxuan/Football_club/blob/dfac800ea3a4a5e07135cdcf97ffed66895b39c4/backend/src/main/scala/services/matches/utils/GrfMatchEngine.scala#L51) | 移除固定步数、整分钟起点、每段必到 45/90 及固定帧数校验。验证实际比赛时间、阶段、帧序、身份和快照连续性。使用返回的原生时钟，不能从最后一帧重建比赛时间 |
| [AdvanceMatchMessage](../../backend/src/main/scala/services/matches/api/AdvanceMatchMessage.scala#L35)、[MatchEngineStateTable](../../backend/src/main/scala/services/matches/tables/MatchEngineStateTable/MatchEngineStateTable.scala) | 仅 `FullTime` 结算，替换 `minute >= 90`。同事务保存实际变更、比赛状态、快照和本段输出。失败保留旧版本，重试同一操作返回既有结果。终场先落报告，再移除续跑快照 |

**统计跟人走。** 原生进球确认时累加进球者自己的记录，按整队 `squad` 导出，包括已换下和罚下者。射门、传球等跨时刻动作绑定发生时的报名编号，遇到重启按统计规则收尾。若过渡期保留 [`ObservationSlot`](https://github.com/mengguangxuan/Football_club/blob/3e5513e54c7f8ad19e8e4fa5833186b6144226ce/backend/tools/grf_facts.patch#L92)，事实产生时同时记录双方报名编号，避免一段里换人后用最终名单解释旧事件。

**回放只负责画面。** 每帧只保留球与可见球员的位置、方向、必要的显示身份和时间。可以按段保存槽位到显示身份的映射，映射变化时另起一段，罚下者隐藏。同一时刻的前后画面以序号排序，换人和重启处禁止跨人或跨重置插值。若继续每 5 秒采样，采样格点跨段连续，必要时加边界帧。回放无需解析换人、进球、战术或裁判决定。关掉回放后仍能完整推进、续跑、统计和结算。

## 8. 实施顺序与验收

项目的 [Linux 构建脚本](../../backend/tools/build_grf_linux.sh#L8) 从 `backend/football` 的 HEAD 导出源码并应用补丁。建议将 C++、绑定和 `football_env_core.py` 改动保存到受版本控制的 `backend/tools/grf_match_lifecycle.patch`，在现有事实补丁之后应用。只改本机嵌套仓库的工作区不会进入这条构建链。

| 顺序 | 最小改动 | 必须通过的测试 |
| --- | --- | --- |
| 1 | 阶段、重启编号、经理推进，暂时不换人 | 45:00 返回时下半场零触球。连续查询、读档和空确认只执行一次恢复。压哨进球只计一次。90:00 后再推进无变化 |
| 2 | 完整报名和双入口 | 11+0、11+12、两队替补数不同。首发相同、只追加未用替补时，双方首发编号、随机序列、轨迹和比分一致。重复重建和退出无泄漏或重复释放 |
| 3 | 中场换一人并保存恢复 | 同槽两人各进一球，各自一球。旧人已有黄牌和低体能，新人均不继承。留场者仅恢复一次。首发换替补、替补再换替补后均能跨进程续跑 |
| 4 | 打开普通重启和战术调整 | 六类重启逐一测试，含换下原主罚人、双方同时多人换人、纯调位、换门将。分别测试有无动画、反向处理和两队不同开球站位。无调整时停再继续与直接推进结果一致 |
| 5 | 纪律和失败场景 | 两黄、直接红牌、门将罚下、目标在等待期间被罚下。重复编号、错队、已离场回场、第六人、旧窗口、非法战术整批拒绝。不能只换成其中一人 |
| 6 | Scala、worker、存档和前端闭环 | 使用相同输入比较连续推进与多个窗口重启进程，逐项核对时钟、球和人、原生判罚、换人、统计、最终比分。模拟写入失败后重试，零重复。关闭回放重复全套测试 |

**建议第一件事就验证一条完整路径。** 让一场比赛停在原生 `HalfTime`，保存后关闭进程，重建后确认 9 号换 19 号，再由原裁判开球。核对两人的指针归属、进球、体能与出场时长，再把同一个确认入口接到界外球。两条路径都通过，才说明通用机制成立。

[phase]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/gamedefines.hpp#L121-L125
[half]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/referee.cpp#L93-L124
[buffer]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/referee.hpp#L32-L56
[prepare]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/referee.cpp#L221-L298
[tick]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/match.cpp#L847-L900
[goal]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/match.cpp#L924-L981
[teamdata]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/data/teamdata.cpp#L249-L297
[init]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/team.cpp#L50-L143
[activate]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/player/player.cpp#L88-L131
[base]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/player/playerbase.cpp#L30-L56
[observe]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/match.cpp#L759-L829
[kick]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/teamAIcontroller.cpp#L1104-L1140
[snapshot]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/match.cpp#L643-L757
[pointer]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/defines.cpp#L43-L90
[clock]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/match.cpp#L1842-L1854
[foul]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/referee.cpp#L499-L551
[step]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/game_env.cpp#L304-L349
[task]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/gametask.cpp#L55-L63
[offside]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/referee.cpp#L309-L350
[out]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/referee.cpp#L126-L188
[delay]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/referee.cpp#L300-L307
[config]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/main.hpp#L133-L174
[datah]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/data/teamdata.hpp#L27-L64
[baseh]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/player/playerbase.hpp#L109-L126
[add]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/gfootball/env/scenario_builder.py#L99-L113
[mdata]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/data/matchdata.cpp#L23-L50
[values]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/data/playerdata.cpp#L509-L545
[rng]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/data/playerdata.cpp#L55-L66
[create]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/match.cpp#L117-L144
[schedule]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/player/player.cpp#L296-L339
[exit]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/match.cpp#L287-L297
[formation]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/gamedefines.hpp#L256-L292
[cards]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/player/player.hpp#L107-L117
[sendoff]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/player/player.cpp#L419-L446
[reset]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/match.cpp#L462-L492
[relax]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/player/playerbase.hpp#L101-L105
[teamreset]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/team.cpp#L268-L347
[playerreset]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/player/player.cpp#L459-L500
[aireset]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/teamAIcontroller.cpp#L1282-L1339
[positions]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/data/teamdata.cpp#L165-L260
[tactics]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/teamAIcontroller.cpp#L1221-L1280
[mods]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/teamAIcontroller.cpp#L56-L85
[dostep]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/game_env.cpp#L32-L41
[pystep]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/gfootball/env/football_env_core.py#L191-L240
[binding]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/ai.cpp#L32-L76
[pyreset]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/gfootball/env/football_env_core.py#L109-L120
[pyrestore]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/gfootball/env/football_env_core.py#L386-L404
[nativeio]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/game_env.cpp#L283-L302
[context]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/main.cpp#L216-L235
[baseio]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/player/playerbase.cpp#L155-L167
[refio]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/referee.cpp#L446-L458
