# GRF 重构实施计划与三份设计的联合审计

**2026-12-22**　第一场验收比赛已跑通，P8 A 已接入判罚和初版传控。当前开发入口见 [P8 增量审计](#2026-12-22-增量审计与下一批开发)，实际进度见[经理模式实施记录](grf-manager-status.md)。下文 P0–P7 保留最初的设计背景。

**建议先交付一场能在中场存档、换上不同能力的替补、在关闭回放时仍能正确结算的比赛。** 在这条路径上一次定下报名身份、时钟、换人和快照，再扩展统计指标。第一项开发任务是固定可重建的引擎和测试输入，第一项引擎改动是让每位报名球员拥有自己的 `PlayerData` 和 `Player`。

项目基线 `dfac800`，本地 [GRF 源码][upstream] `3d9e754720a95621bba6475c4d3b0d56fe919014`。本文记录设计取舍和验收目标。[当前进度和复测方法](grf-manager-status.md)单独列出实际落地范围、已验证场景与待办。若三份设计的接口、先后顺序或验收标准不同，以本文的取舍为准。

| 原稿 | 保留 | 本计划替换 |
| --- | --- | --- |
| [C++ 单场统计](../statistics/grf-cpp-statistics.md) | 第 3 节动作证据、第 4.3 节坐标、第 5 节指标口径、第 6.2 节对账与覆盖范围 | 第 3.1 节个人计数表、第 4.1–4.2 节身份与分段、第 6.1 节独立续跑接口 |
| [球员能力](grf-player-attributes.md) | 第 2–3 节 22 项基础值与读写校验、第 5 节生涯调用点 | 第 4 节仅为首发槽覆盖能力、先构造内置 11 人再改值的过渡实现 |
| [比赛阶段、名单与换人](grf-match-lifecycle.md) | 原生阶段、完整 `squad`、11 个场上槽位、重启前处理换人、原生恢复顺序 | 明确出场记录的归属、暂停时未完成动作的处理、教练请求的提交时点和回放存储方式 |

## 1. 审计结果

### 1.1 必须在写代码前解决的冲突

| 分歧 | 直接后果 | 统一决定 |
| --- | --- | --- |
| 统计稿有 `MatchStatistics::byPerson`，后两稿采用方案 A | 同一进球可能更新两份计数，换人后难以判断哪份有效 | 个人统计只存于 `Player`，`Team` 只持不能按人求和的数据，`Match` 持比赛公共上下文。保留统计函数，不再实现 `byPerson` |
| 统计稿和能力稿用全场 `person` 及每段槽位表，阶段稿用队内 `squadIndex` | 同一人有两套编号，反序处理或同槽多人时会串人 | 跨语言只用 `(side, squadIndex)`。Scala 映射 `AthleteId`，C++ 在动作现场用 `Player&`。去掉每段重绑及 `BeginSegment(roster)` |
| `set_player_attributes(left,right)` 仅覆盖 11 槽，`set_squad` 可传整队 | 首发和替补走不同构造路径，身高、能力、速度缓存可能随槽位变化 | 每次建队只做一次批量名单输入，双方全部校验后构造。`AddPlayer` 仍只描述 11 个位置，能力只出现在报名行 |
| 统计稿允许只改统计归属，阶段稿要求真正换人 | 替补可能继承疲劳、延迟红牌、身体动作，比赛依然由旧人执行 | 只允许真实换人。旧人停用，新人激活。留场者换位只换指针与阵型。没有“只切统计编号”的正式版本 |
| 旧方案用第 1500 / 3000 步分段，阶段稿以比赛时间结束半场 | 下半场可能已触球才允许换人。恢复后按步号换算时间会漂移 | `Match` 控制阶段。首版用 `matchTime_ms` 判断 45 和 90 分钟边界，`info.step` 仅诊断。阶段、比分和生效时间由 GRF 返回 |
| 统计稿在每段结束关闭回合，阶段稿允许运动战中随时查看 | 多按一次“查看”就可能少一次成功传球、助攻或失权后果 | 请求结束仅保存状态。球在飞、未决判罚、运动窗口、回合和观察中的后果都要续存。只在真实比赛边界按指标规则关闭 |
| 统计稿把续跑值放进 Python 字典，能力稿尽量不改原生布局，阶段稿需要重建指针 | 重复保存和加载，且 Python 取到字典时原生指针已恢复 | 全部可变模拟和统计状态进入同一份版本化 `EnvState`。外层只存校验信息和原生字节，原始能力来自冻结输入 |
| Scala 按计划推算出场，GRF 按实际离场截断。统计还可以关闭 | 罚下后仍会多记时间，关闭统计可能阻断换人资格或生涯结算 | 报名、入退场、牌、换人次数和比分是必需比赛状态。统计只能读取。Scala 按回执更新出场记录，移除按计划再算一遍的路径 |
| `SetMatchPhase` 目前每次恢复满体能，阶段稿又新增中场恢复 | 进入和离开中场可能各恢复一次，新人体能随前任变化 | 经理模式阶段赋值无恢复副作用。只在确认下半场时给连续在场者恢复一次。生涯体能仍由 Scala 在终场结算一次 |

### 1.2 当前代码还会阻塞哪些设计

| 证据 | 实施要求 |
| --- | --- |
| 早期构建脚本只导出上游 HEAD 并应用 [事实补丁](https://github.com/mengguangxuan/Football_club/blob/3e5513e54c7f8ad19e8e4fa5833186b6144226ce/backend/tools/grf_facts.patch)。三份稿都准备改 `ai.cpp`、`Match` 或配置入口 | 现已统一到 GRF Fork 的同一套源码和绑定 |
| [grf_match.py](../../backend/tools/grf_match.py#L139) 按 `steps_left` 驱动。[GrfMatchEngine](https://github.com/mengguangxuan/Football_club/blob/dfac800ea3a4a5e07135cdcf97ffed66895b39c4/backend/src/main/scala/services/matches/utils/GrfMatchEngine.scala#L49) 把一整段按固定阵容解释，按回放采样秒组装事件，以 `playback.last.clock` 推进 | 关闭回放、同段换人或非 5 秒时间点返回都会出问题。进度、换人回执和关键事实独立解码，帧为空也能完成请求 |
| [ChangeMatchPlanMessage](../../backend/src/main/scala/services/matches/api/ChangeMatchPlanMessage.scala#L32) 立即写正式计划与名额，[LineupRules](../../backend/src/main/scala/services/matches/utils/LineupRules.scala#L15) 要求填满 11 槽并限制战术 | 赛前、草稿、回执分开。罚下后的锁定槽不再要求填人。允许取消尚未执行的换人。只有正式离场者不得重返 |
| [MatchParticipation](https://github.com/mengguangxuan/Football_club/blob/dfac800ea3a4a5e07135cdcf97ffed66895b39c4/backend/src/main/scala/services/matches/utils/MatchParticipation.scala#L8) 基于计划区间，[AdvanceMatchMessage](../../backend/src/main/scala/services/matches/api/AdvanceMatchMessage.scala#L37) 以正整数秒筛人、按分钟终场 | 不足一秒也可能已经出场。按原生入场记录判资格和出场，最后才换算显示秒数。同步检查更衣室与赛后结算消费者 |
| [回放表主键](../../backend/src/main/scala/services/matches/tables/MatchPlaybackTable/MatchPlaybackTableInitializer.scala#L8)、[读取范围](../../backend/src/main/scala/services/matches/tables/MatchPlaybackTable/MatchPlaybackTable.scala#L27) 和 [前端缓存](https://github.com/mengguangxuan/Football_club/blob/dfac800ea3a4a5e07135cdcf97ffed66895b39c4/frontend/src/pages/coachDesk/hooks/useMatchPlayback.ts) 都按分钟 | 同分钟多段有唯一键冲突，且增量读取会漏帧。启用任意查看点前改成按提交版本读取 |
| [WorldFrameTable](https://github.com/mengguangxuan/Football_club/blob/958debb5e3c5ca7d2181d8ff853ce4941a1df784/backend/src/main/scala/services/career/tables/WorldFrameTable/WorldFrameTable.scala#L33) 自动恢复事件与关键帧。[MatchQuery](https://github.com/mengguangxuan/Football_club/blob/dfac800ea3a4a5e07135cdcf97ffed66895b39c4/backend/src/main/scala/services/matches/api/analysis/MatchQuery.scala#L15) 又读取完整回放。[分析页](https://github.com/mengguangxuan/Football_club/blob/dfac800ea3a4a5e07135cdcf97ffed66895b39c4/frontend/src/pages/coachDesk/components/MatchAnalysis/index.tsx#L23) 仍从事件算乌龙 | 只替换统计计算函数仍会读回放。必须改世界快照读写、报告查询和页面数据来源三处 |

**本次已做的静态核对与小实验。** 从 [`PlayerStat` 枚举][stats] 提取键名，与能力稿第 3.3 节 JSON 样例比较，22 项完全一致，未包含哨兵。另用内存 SQLite 执行现有建表语句，为同一场写入结束分钟同为 63、版本分别为 101 和 102 的两段。第二次写入触发唯一约束。把主键末列换为 `revision` 后，两段均能写入，`revision > 101` 只返回第二段。未修改项目数据库。这两项检查不代表引擎行为已验证。

## 2. 合并后的唯一实现

### 2.1 按生命周期分配数据

| 对象 | 必需状态 | 可选统计 |
| --- | --- | --- |
| Scala `DetailedMatch` | 冻结的 `participants`、双方初始计划和名单顺序、当前阶段和进度、已生效计划、实际出场记录、未执行草稿 | 保存终场报告的版本与存在性，正文单独查 |
| GRF `PlayerData` | 本人 22 项基础能力与确定的身体默认值，`UpdateValues()` 刷新速度缓存 | 无 |
| GRF `Player` | 报名下标、激活状态、牌、体能、入退场时刻与原因 | `goals`、`shots`，后续个人传球、跑动等 |
| GRF `TeamData / Team` | `TeamData` 拥有全队能力与 11 槽阵型。`Team::squad` 持有全部人，`players` 是 11 个非拥有指针。球队维护已用换人名额和锁定槽 | 归属控球时间、失权分布、传球网络等。球队射门导出时由个人求和 |
| GRF `Match / MatchData / Referee` | 正式比分、阶段、时钟、判罚、重启缓冲、当前窗口、物理步序 | 比赛共享的未决动作、回合、半场摘要、归属缺失、覆盖范围及必要时间线 |

**方案 A 的进球路径。** 在 [`Match::Process` 确认进球处][goal]，沿用正式记分。待受益队、乌龙标志和最后触球人都确定后调用一次统计函数。普通进球给进球者的 `goals` 加一。确认乌龙时，给受益队记录乌龙送分并保留责任人。归属缺失的进球单列，三个分项互斥。不能从比分差再生成一次进球。`RecordFact` 会跳过空球员，不能作为这条路径的唯一入口。

射门沿用[已有动作标记](https://github.com/mengguangxuan/Football_club/blob/3e5513e54c7f8ad19e8e4fa5833186b6144226ce/backend/tools/grf_facts.patch#L222)，仅在实际触球且射门标记成立时累计。保留紧急大脚与射门的区别。`MatchStatistics` 若保留，只负责跨人关联、规则函数和只读出报。`PlayerStat` 继续只表示能力。关闭统计时仍能判球、换人、恢复、计出场并画出比赛。

### 2.2 只发布一套经理接口

以下名称是实施目标。继续使用原有 `GameEnv`、`ScenarioConfig`、`get_state/set_state` 和 [`MatchPlan`](../../backend/src/main/scala/services/matches/objects/matchplay/lineup/MatchPlan.scala)。无需为每种动作增加跨语言对象。

| 调用 | 入参及结果 |
| --- | --- |
| `settings.set_squads(left, right)` | 赛前一次传齐两队，每队 11–23 行。前 11 行按初始阵型槽序，余下按替补报名顺序。下标由数组位置给出。两队各调用 11 次 `AddPlayer` 指定场上位置和角色 |
| `advance_manager(targetMatchMs, stopAtNextRestart)` | 推进至最先满足的条件。返回原因 `TargetReached / Restart / HalfTime / FullTime`。同一步阶段结束优先于普通重启，普通重启优先于查看点 |
| `resume_manager(windowId, changes)` | 一次提交双方最终槽位和可选阵型、战术。允许空提交。返回已应用的进出场名单、生效时刻、最终槽位、锁定槽与名额。确认后完成一次原生准备步再允许快照 |
| `get_state / set_state` | 继续使用原封装。只有正在进行的比赛返回可续跑快照。恢复时用冻结的开场输入重新建队，再读原生状态 |
| `FullTime` 的输出 | 返回全场累计报告一次。重复读取等价。统计开关只供测试，正式详细比赛缺报告不能结算 |

每次返回至少含 `phase, matchTimeMs, physicsTick, sequence, score, windowId, squads`。`reason` 描述推进为何停止，`phase` 描述处于哪一半场，`windowId` 描述现在是否能执行调整。三者不能互相推算。`actualTimeMs`、`info.step` 可做诊断。输出可以附带本段新增关键事实与独立的坐标帧，均不得作为恢复比赛的输入。

- **身份。** `side = Team::GetID()`，主队 0、客队 1。不能用 `FirstTeam()`、球衣号或 `stable_id`。队内最多 23 人，合法下标为 0–22。Scala 根据初始计划中的 `AthleteId` 查 `participants`，不依赖其存储顺序。每次恢复校验两队有序身份、能力、初始阵型、规则和种子的指纹。
- **时间。** `matchTimeMs` 用于显示、出场和生效时刻。`actualTimeMs` 用于裁判等待。真实运动只按有效物理步的 10 ms 计算。每个真正执行的物理步只分配一个 `physicsTick`，统计器不另加一遍。同一步在动作、判罚、阶段和确认之间递增 `sequence`。跨请求保存序号，避免把同秒两件事合并。
- **阶段。** `PreMatch → 1stHalf → HalfTime → 2ndHalf → FullTime`。半场末先结算本步进球和已判罚下，再封段。普通重启不改变半场。沿用阶段稿的首版固定时长假设，不含补时、加时和点球延时。这是游戏规则选择。
- **体能。** 首版新比赛所有人以 GRF 初始值 1.0 开始，不把生涯体能预乘进基础能力。中场恢复量作为规则参数，先用 `+0.10` 测试并封顶，仅作用于连续在场者。报告区分 GRF 剩余体能与 [`MatchFitness`](https://github.com/mengguangxuan/Football_club/blob/dfac800ea3a4a5e07135cdcf97ffed66895b39c4/backend/src/main/scala/services/matches/utils/MatchFitness.scala) 结算后的生涯体能。

### 2.3 哪些边界应该结束统计

| 边界 | 暂停及换人权限 | 对统计的影响 |
| --- | --- | --- |
| 传球飞行中到达查看点 | 可以保存，不允许立即换人 | 保存传球者、出球点、目标、未归属时间和上一次有效运动样本。接球后继续同一回合 |
| 裁判掌握有利 | 尚无正式死球窗口 | 保留候选双方和发生时刻，待正式判罚或有利成立，不能提前计犯规 |
| 普通死球 | 已判停后按规则结束运动战，直到准备摆位前才允许换人 | 停表时关闭有效运动区间。裁判决定、窗口开放、摆位、实际开出各有含义，各计一次 |
| 中场 | 强制暂停，可保存、调整或空确认 | 关闭上半场回合，先存半场比分与恢复前体能。读档和编辑草稿均不触发恢复 |
| 终场 | 无换人窗口，不再推进 | 关闭出场区间，结清或标记未判定项，导出全场结果，不能把各段累计值相加 |

**快照只写一遍。** 以 [`GameEnv::ProcessState`][envstate] 为总入口。先校验原生版本与名单指纹，读取两队槽位映射和当前阵型，重建所需身体与控制器，再由 [`GameContext`][context] 还原随机数。在 [`Match::ProcessState`][matchstate] 中按 `first_team`、`second_team` 及各自固定报名顺序注册全员指针表，之后才能解析 `Player*`。全员保存个人状态，只有占槽者执行身体序列化，避免[未激活球员的空指针][body]。裁判窗口、运动中未决动作、帧内余数和已消费编号都属于这份状态。加载时不重放进场、进球、换人或阶段恢复。

## 3. 实施顺序与每批退出条件

建议按以下顺序拆分提交。先让隔离的 C++ 引擎完成最小比赛，再把经理业务切过去。无需先改完全部统计页，也无需先在现有按槽位的模型上实现一次临时统计。

```text
引擎    P0 构建与基线 → P1 全名单与能力 → P2 阶段与推进 → P3 真实换人 → P4 快照与基础报告
生涯    P0 构建与基线 → P5 生涯能力与报名
集成    P4 和 P5 完成 → P6 后端提交 → P7 回放与界面 → P8 指标扩展
```

P5 可以在 P0 确定字段后独立准备。P1 到 P4 使用固定测试名单。P4 结束前引擎只在测试环境运行，P6 先在关闭回放的条件下联调。P7 完成存储和界面改造后才切换新开局的默认入口。

### P0　固定构建和可重复的对照

1. [构建脚本](../../backend/tools/build_grf_linux.sh) 从主项目索引读取 GRF 子模块提交，核对源码版本后导出独立 WSL 构建树。原生实现和 C++14 规则测试由 [Fork](https://github.com/mengguangxuan/football) 维护。
2. 构建标识覆盖 GRF 提交、工具链版本、Python 适配器与构建脚本。区分接口版本、快照格式和统计规则版本，使仅涉及展示的变动可以直接使用既有报告。新协议只接受受信任的后端快照。
3. 固定两套左右队处理顺序、相同首发、不同长度替补、两名能力不同的前锋。先跑当前实现，记录步号、两种时钟、进球、场上人、耗时和快照大小。保留 `take_facts` 供比对，但不能给新统计供数。

**通过条件**　从空目录构建两次均能加载，旧测试仍可在原目录运行。测试可读出实际加载的构建标识和队伍处理顺序。以后比对轨迹以同一个新构建的连续运行作为基准，计划内的能力和时钟变化不要求复现旧比赛比分。

### P1　一次完成全队建模和能力输入

- 改 `ai.cpp → ScenarioConfig → MatchData → TeamData → PlayerData`。对 22 个原生键做整批校验，缺项、重复键、非有限数、超出 `[0.01, 1.00]` 或未知键直接拒绝。在解码为字典之前检查重复键。一次写入 `PlayerProperties` 并刷新速度缓存，不重复计算年龄或预乘难度。
- 从 [`Team::InitPlayers`][team] 提取 `ActivateSlot`。两队首发和裁判按原顺序创建，再创建未激活替补。球队统一拥有对象，`Exit` 只释放一次。外观采用明确的默认值，避免额外替补消耗模拟随机数。只在经理模式启用 11 人限制。
- 建只读诊断接口，按报名身份输出基础能力、缓存速度、是否激活和所在槽位。诊断不做随机调用。保留 `technical_header`、`mental_resilience`、`mental_offensivepositioning`，在验证前不承诺其会改变比赛行为。

**通过条件**　11+0、11+12、两队人数不同、反序处理都不串人。22 个互异小数随机打乱键顺序后，逐项绝对误差不超过 `1e-6`。只追加未用替补时，首发调度和轨迹不变。重复建队、退出无空指针和重复释放。

### P2　先做能停下和空确认的比赛

- 改 `gamedefines.hpp`、`Match`、[`Referee`][ref] 和 `RefereeBuffer`。增加 `HalfTime / FullTime`，移出阶段赋值的恢复副作用。半场末停止使用旧的直接跳转，保留下半场开球权。普通窗口统一在裁判缓冲有效、已停球、未准备且到达准备时间时开放。
- 在 [`GameTask::ProcessPhase`][task] 完整返回后判定是否交还控制。用 `prepared` 和 `restartId` 保证一次摆位。不要在镜像尚未还原时返回。`GameEnv` 负责推进循环、帧内余数、超时保护和停在窗口时零步返回。
- 修改 `ai.cpp` 和 [`football_env_core.py`][core] 的经理路径，避开自动跳过死球的循环、按步数判终场的逻辑及恢复时必须处于活球的断言。保留普通训练场景原有入口。

**通过条件**　压哨球计入正确半场。中场返回时下半场触球为零。反复查询两个钟均不动。空确认只恢复一次，旧窗口不能重复消费。暂停再继续与自动通过同一重启结果一致。终场不存在待执行开球。

### P3　接入一套真实换人和战术调整

1. 先在中场调用 `Match::Resume`，验证一人换一人。复用 [`Activate / Deactivate`][activate]。双方先完成校验，再停用旧人、安装两队槽位及阵型、激活新人。留场者调位不结束其出场区间。
2. 把同一入口接到界外球、角球、球门球、任意球、点球准备和进球后开球。所有已判罚下都在开放窗口前结算，包含无动画时尚未到延迟生效点的红牌。罚下者留在锁定槽，真实活跃人数减少。检查门将、主控人、指定控球人、盯防、支援、主罚人和对手引用。
3. 用两个集合表示当前与目标在场人员。`next − old` 的人数是本次消耗的换人名额。按当前规则每队最多 5 人，同一窗口可多人，只调位不扣名额。已离场者不能回场，仍在场的替补可以再次被替换。申请时和实际提交时都验证。进入窗口后两队变更要么全部成功，要么都不消费。
4. 用同一份目标阵型更新 `position`、`start_position` 和当前动态职责。解决[开球时借用对方站位][kick]的问题。先接入能证明生效的进攻纵深、防守宽度等 `TeamTactics` 参数。战术不改写个人基础能力，未支持的指令明确拒绝。

**通过条件**　同槽连续换两人、十人应战、门将被罚后换门将、双方同时调整、同人换位均可完成。新人不继承旧人的牌、疲劳和动作。非法请求不改变当前窗口或用额。单独更换一队阵型不改变另一队开球站位。

### P4　把续跑和基础统计一起打通

- P1 起就明确全员状态与身体状态的区别，P2/P3 新增字段随实现加入同一个快照读写路径。本批完成跨进程全量复核，不能漏掉恢复时的激活顺序、当前阵型、战术、延迟判罚或指针注册。
- 接入 `Player` 的射门、正常进球，球队的乌龙送分和未归属进球，半场比分和必要进球时间线。按 `squad` 导出全部有入场记录的人，包含零次射门者，未上场替补只出现在名单中。出场时间以 `[inMs, outMs)` 计。
- 每份报告按指标、球队或球员标记 `complete / partial / notCollected`。分母为零时比率为空。未知与真实的 0 分开。只读导出不重新执行 AI、碰球或预测。

**通过条件**　同一开场输入分别连续推进、进程内分段、关闭进程读档后推进。三组执行相同换人决策，按第 4 节对账。可在无回放情况下从开场走到终场。这里交付第一份可复核的原生比赛报告。

### P5　让真实生涯数据替换测试名单

- 在 [AthleteAttributes](../../backend/src/main/scala/services/athlete/objects/athlete/AthleteAttributes.scala)、[前端球员类型](https://github.com/mengguangxuan/Football_club/blob/dfac800ea3a4a5e07135cdcf97ffed66895b39c4/frontend/src/apis/squad/objects/squad.ts)、[开局生成器](../../backend/tools/build_premier_league_opening.py) 和测试数据中一起替换六维字段。按能力稿第 5.2 节更新开局校验、简略赛果、更衣室竞争及训练。外围临时评分保持原来的百分制，不存第二套能力。
- [StartMatchMessage](../../backend/src/main/scala/services/matches/api/StartMatchMessage.scala#L31) 复用 `participants`。赛前修正后按两队最终首发槽序和替补顺序生成报名映射。允许改变报名集合时必须重新校验并同步更新 `participants`。首次推进后冻结，读档不能用最新生涯能力覆盖本场。
- 使用新开局 ID 和独立测试库。缺少逐人数据时标明使用位置模板。旧六维数据和旧快照在进入新解码器前给出版本提示，首版不做历史转换。

**通过条件**　球员卡、冻结名单、C++ 原生值一致。中场换人读到替补本人的值。仅修改生涯后续训练值不影响已开始的比赛。简略赛果与更衣室不依赖 GRF 进程。

### P6　提交比赛进度和独立报告

1. [grf_match.py](../../backend/tools/grf_match.py) 改为构造、恢复、调用经理接口和编解码。从新路径移除 `confirmed_events`、比分差补球和由回放观察推断控球的逻辑，用原生时钟和身份校验替代旧步号检查。Scala `GrfMatchEngine` 按 `phase`、时钟、窗口、名单、版本及前后比分验证返回值。阶段结束必须收到对应的阶段事实，不能由 Scala 在固定秒数补造。
2. `ChangeMatchPlanMessage` 在赛前执行修正，赛中保存或替换草稿。`AdvanceMatchMessage` 携带推进目标或确认当前窗口，沿用 `WorldWrite` 的操作 ID 和版本。显式区分“查看到指定时刻”“下一次合法重启停下”“确认当前方案并继续”。首版允许教练在两次推进请求之间操作，不向正在运行的同步 worker 插入指令。
3. 复用 [DetailedMatch](../../backend/src/main/scala/services/matches/objects/matchplay/DetailedMatch.scala) 和 [Player](https://github.com/mengguangxuan/Football_club/blob/dfac800ea3a4a5e07135cdcf97ffed66895b39c4/backend/src/main/scala/services/matches/objects/matchplay/lineup/Player.scala) 表达实际出场。区分未上场、在场、换下、罚下。`MatchParticipation` 由原生区间投影，`playedSeconds` 仅供展示。`appearances`、剩余名额和状态从同一回执获取。仅 `FullTime` 触发正式结算及赛后反应。
4. 所有校验在写入前完成。通过 [`WorldFrameWrites.writeChanges`](https://github.com/mengguangxuan/Football_club/blob/958debb5e3c5ca7d2181d8ff853ce4941a1df784/backend/src/main/scala/services/career/tables/WorldFrameTable/WorldFrameWrites.scala#L29) 的 `afterPersist` 同连接提交。当前 [Database.run](../../backend/src/main/scala/services/system/Database.scala#L18) 在 IO 成功时提交，包括成功返回 `Left` 的情况。写入后的错误必须抛出，使整个事务回滚。用户思考期间不保留连接和进程。

| 持久化位置 | 约束与动作 |
| --- | --- |
| [MatchEngineStateTable](../../backend/src/main/scala/services/matches/tables/MatchEngineStateTable/MatchEngineStateTable.scala) | 沿用 `(world_id, match_id)` 一行。保存构建、快照版本、名单指纹、引擎进度与快照。草稿修改可以提高世界版本，不得要求快照生成版本永远等于最新世界版本 |
| 拟新增 `matches/tables/MatchReportTable/` | 新增表和初始化文件，接入[现有初始化入口](https://github.com/mengguangxuan/Football_club/blob/958debb5e3c5ca7d2181d8ff853ce4941a1df784/backend/src/main/scala/services/career/tables/WorldFrameTable/WorldFrameTableInitializer.scala#L37)。`(world_id, match_id)` 唯一，保存结算版本、构建、统计规则版本及报告正文。终场校验后插入并删除快照，不允许覆盖已确认报告 |
| 世界快照与比赛输出 | 保存正式计划、实际出场和当前进度。`TargetReached / Restart / HalfTime` 均保存可续跑快照，不写终场报告。可选回放使用同一提交版本另存 |

**失败处理必须区分两种情况。** 已停在某窗口时收到非法确认，原快照和名额不动。若从 63:00 推进到 63:17 期间目标被罚下，则推进成功、草稿失效，保存 63:17 的真实判罚和开放窗口，提示重选。不能把新判罚跟草稿一起回滚。worker 超时或载入失败时不提交任何新进度。

**通过条件**　终场插入报告后模拟一次写入失败，确认比分、回执、报告、回放和快照一起回滚。重试成功后再次提交同一操作只返原回执，不再执行 GRF。另一生涯同名比赛互不影响。

### P7　把统计查询、回放、比赛界面分开，再切换默认入口

- **报告。** 保留 [GetMatchReportMessage](../../backend/src/main/scala/services/matches/api/GetMatchReportMessage.scala) 及其鉴权路由，改为直接查正式报告。按需扩展 [MatchReport](../../backend/src/main/scala/services/matches/objects/apiTypes/MatchReport.scala) 的比分、关键事实、覆盖范围和出场字段。查不到时用无回放的状态查询区分未完赛、简略赛果、版本不支持及新比赛异常缺报。球队、个人、导出共用已保存结果，禁止退回逐帧计算。
- **世界快照。** [`withoutReplay`](https://github.com/mengguangxuan/Football_club/blob/958debb5e3c5ca7d2181d8ff853ce4941a1df784/backend/src/main/scala/services/career/tables/WorldFrameTable/WorldFrameTable.scala#L135) 会剥离 `events / frames`，[MatchReplayTable](https://github.com/mengguangxuan/Football_club/blob/dfac800ea3a4a5e07135cdcf97ffed66895b39c4/backend/src/main/scala/services/matches/tables/MatchReplayTable/MatchReplayTable.scala#L23) 又在读取时拼回。对新协议比赛，调整剥离逻辑，将比赛中需要展示的少量关键事实和生效计划留在世界快照。跳过旧回放块的写入和自动恢复。正式统计页面和导出只读报告，事件列表无需反算比分或乌龙。
- **坐标。** 只保留 [MatchPlaybackTable](../../backend/src/main/scala/services/matches/tables/MatchPlaybackTable/MatchPlaybackTable.scala) 作为新比赛画面来源。按 `(world_id, match_id, revision)` 每次提交至多一段，内部按时间和序号排序。[读取 API](../../backend/src/main/scala/services/matches/api/GetMatchPlaybackMessage.scala) 及前端缓存改为 `afterRevision / throughRevision`。每帧仅含时间、球和可见球员坐标及必要显示身份，换人或重置处断开插值。新表使用版本化表名或显式更新建表逻辑，单改 `CREATE TABLE IF NOT EXISTS` 不会改变已有主键。
- **操作。** [MatchCentre](https://github.com/mengguangxuan/Football_club/blob/dfac800ea3a4a5e07135cdcf97ffed66895b39c4/frontend/src/pages/coachDesk/components/MatchCentre.tsx#L53) 按返回阶段和窗口显示允许的按钮、草稿和已生效换人。去掉用分钟推断中场与终场的提示。回放关闭时仍能查看比分并完成全部操作。[分析页](https://github.com/mengguangxuan/Football_club/blob/dfac800ea3a4a5e07135cdcf97ffed66895b39c4/frontend/src/pages/coachDesk/components/MatchAnalysis/Overview.tsx) 对未采指标明确说明，不把未知显示成零。
- **退出旧链路。** 按 [MatchRoutes](../../backend/src/main/scala/services/matches/routes/MatchRoutes.scala) 逐项检查旧查询消费者。已覆盖的接口改读报告，无消费者的退役。仍需保留的功能先补报告证据或明确标为暂不可用。两份补丁已迁入 Fork，退役旧事实队列时保留射门意图标记与判罚接入点。

**通过条件**　测试库内移除该场旧事件块与全部画面，关闭 GRF、重启后端，仍能读取相同的赛果、个人行和报告。反向测试只提供时间、坐标与显示身份即可播放。第 63 分钟连续两段均可增量加载，画面不跨人插值。

### P8　按证据扩展统计

本地 `docs/statics.md` 是产品需求清单。以下顺序覆盖各类需求，指标判定细节沿用[统计稿](../statistics/grf-cpp-statistics.md)第 5 节。每批同步交付采集、跨进程恢复、报告字段、展示及正例、反例、证据不足样例。

| 批次 | 交付范围 | 不重复设计的做法 |
| --- | --- | --- |
| A　基础和失权 | 触球、传球、控制、关键传球、助攻、犯规、牌、角球、越位、失权原因及后果 | 接球、抢断、拦截、失权共用一次控制变化判定。个人责任、丢球区域、对手夺回区域及其后果分开 |
| B　空间和战术 | 渐进传带、场势、防线、传球网络、平均站位、热区、体能和跑动 | 使用原生米制坐标与有效物理步。只有已生效的战术才开启新的对比区间。重启位移不计跑动 |
| C　需要校准的动作 | 射正、封堵、门将扑救与出击、传中、解围、争抢、被过、PPDA、反击 | 同一射门及其后续干预共享关联。没有证据时标未判定。不能把所有身体碰撞当成对抗 |
| D　分析与经理业务 | 速览、球队和球员三页，筛选、导出、位置评分依据、样本提醒与建议 | xG、xA、门将阻止进球等依赖另行验证的模型。士气、伤病和更衣室反应由生涯系统提供，缺数据不编造结论 |

#### 2026-12-22 增量审计与下一批开发

**实施进度**　已完成判罚、角球与越位汇总，初版传控、关键传球和助攻已随快照恢复，详见[实际口径和验证](grf-manager-status.md)。当前协议 12、快照 10、报告结构 8、规则 11。已接入射门明细、传中、球权回合、反击及失权后果，暂缓高级分析与责任判定。过人从地面对抗中拆出，按连续控球期间的近身超越判定。已加入禁区内射门，并部分覆盖高球争抢、过人和被过、多人干预与门线封堵。已按半场接入跑动强度、热图、模拟疲劳、带球和球队阵形，并按全场汇总出脚分区和两米内有对手的传球。已接入传球网络、出脚与接管位置、向前和渐进传球、进入进攻三区及禁区、失权与夺回位置及原因。已修复反向处理时历史球路恢复错误，并接入越位导致的传球失败。定点恢复已覆盖传球在途、裁判等待后确认犯规和继续比赛。争抢时保留未决传球，普通接球经连续两步确认，已验证折射、双方争球与门将接稳。已关联射门、出脚球路、实际中框、封堵与门将接住或拨出。动作目标、位置和干预链尚未完整采集，传控保留 partial。已接入部分地面对抗、抢断、传球拦截与禁区紧急解围。射门结果和干预仅报告已确认部分，多次折射和门线解围仍待校准。

**以下为改动前的审计基线（`21c8715`）**，行号与版本对应当时构建。单独汇总已有判罚无需改快照，本次同时接入传控，已调整布局。

现有实现替代了早期草案里的 `BeginSegment`、全场人员编号表、Python 跨步统计和 Scala 回放推断。继续用 [Appearance 和 Totals](https://github.com/mengguangxuan/football/blob/bbf98e7fcc0ce0bde9646f75f53dc67f3989aa11/third_party/gfootball_engine/src/manager_rules.hpp)、[ProcessManagerState](https://github.com/mengguangxuan/football/blob/bbf98e7fcc0ce0bde9646f75f53dc67f3989aa11/third_party/gfootball_engine/src/manager.cpp) 和 [Report](https://github.com/mengguangxuan/football/blob/bbf98e7fcc0ce0bde9646f75f53dc67f3989aa11/third_party/gfootball_engine/src/manager_bindings.hpp)。经理模式协议为 2，快照格式、报告结构和统计规则版本分别为 1。生涯身份通过开场冻结的 `(side, squadIndex)` 对应到 AthleteId。球员换槽不换身份，替补不会继承被换下者的计数。

**代码取证。** 下表行号基于迁移前的构建树。当前改动直接提交到 [GRF 源码](https://github.com/mengguangxuan/football/tree/bbf98e7fcc0ce0bde9646f75f53dc67f3989aa11/third_party/gfootball_engine/src)，构建目录只用于核对。

| 事实 | 已有证据 | 要补的能力与误判风险 |
| --- | --- | --- |
| 犯规、出牌、罚下 | `referee.cpp:551–564` 已有 Foul、Yellow、Red。候选与有利在 405、443、494 行。球员状态在 `player/player.hpp:114–118`，实际离场见 ManagerBoundary 和 SendOff | 直接红牌令内部 cards 加 3，黄牌加 1。不能把 cards 当作牌数。第二黄、直接红、实际罚下分开。仅统计已吹罚的犯规，候选和继续比赛的有利不重复入账 |
| 越位、角球 | `referee.cpp:316–366` 的 BallTouched 检查实际接应者及优先犯规；163–175 行设置角球；准备与实际开出另有分支 | 只在越位判罚成立后记责任人。角球先定义为判给次数，不能计入随后被覆盖的候选。开出次数必须另取真实执行证据。不能数经理停窗，玩家可以选择不停 |
| 传球与触球 | `player/humanoid/humanoid.cpp:502–510` 已传 Pass 和可选目标。`team.cpp:261–268` 先记录再经 `match.hpp:110` 同步触发裁判。`match.cpp:866–876` 在经理模式丢弃 Pass、Touch 和位置 | 在过滤前保留统计所需的动作上下文，裁判返回后确认有效性。目标可能为空，也可能与实际接应者不同。门将持球期间的重复附着不计新触球。不要把同队传球目标塞进按对手索引解释的现有事件字段 |
| 控球、拦截与失权 | `match.cpp:948–974,1213–1231` 在两队更新后选占优队，除持球者外还比较预计到球时间 | 占优不等于控制。由持球、有效主动接触和连续控制证据确认，保留无人控制与争抢。失权、传球失败和夺回共用一次控制转换，不能重复计入。门将接稳、折射、越位各做反例 |
| 射门与进球 | `player/humanoid/humanoid.cpp:540–545` 真正触球且有 RecordShot 标记才记射门。`match.cpp:982–1033` 判进球并确定归属 | 射门与进球目前没有直接关联 ID。不能把最近射门自动归给进球。保留乌龙、无人归属和无可关联射门的进球 |
| 射正、门框、扑救、封堵 | `ball.cpp:248–339,572–583` 区分预测与已提交物理步。`match.cpp:1175–1211,1651–1774` 有过线和碰撞路径；门将接球与拨球见 `player/humanoid/humanoid.cpp:570–605` | 干预前读取已有球路，区分预测与实际过线。门框只在物理步提交时记一次。身体碰撞可能有多个接触者，无法归属时保留未知。接回传、没收传中、触球后仍入网均不能直接记扑救 |

**首批报告契约与验收。**

1. 在 C++ 的 Report 中遍历已有正式时间线一次，按球员和球队聚合 `foulsCommitted`、`yellowCards`、`straightReds`。按报名对象的 `appearance.dismissed` 汇总 `dismissals`。第一批无需新增可变计数或更改快照布局。两黄被罚下应得到 2 黄、0 直接红、1 罚下。直红应得到 0 黄、1 直接红、1 罚下。吹罚与生效时间不同，判罚不等于已离场。
2. 个人行继续包含所有实际出场者。逐指标核对球队合计与个人合计，不能归属的事实保留差额并标 partial。新字段明确进入 coverage。报告结构和规则拟升至 2，原生协议与快照布局独立判断。同步修改 [Scala 解码与校验](../../backend/src/main/scala/services/matches/utils/grf/GrfReportMapper.scala)、[报告契约](../../backend/src/main/scala/services/matches/objects/apiTypes/MatchReport.scala) 及 [报告表](../../backend/src/main/scala/services/matches/tables/MatchReportTable/MatchReportTable.scala) 的版本检查。旧报告不得补零冒充已采集。Python 原样传递，Scala 只校验归属、合计、版本并保存。
3. 后续传球与射门关联在 C++ 内保留尚未决出的动作、动作序号、发起者、发生时钟、触球位置、目标与后续干预。位置统一为场地米制坐标，临时镜像只还原副本。球在飞、掌握有利、折射待判时暂停，未决状态与计数一起进 EnvState，布局变动必须更新快照格式。统计内部序号独立于对外 timeline 的 delivered 游标。不能将每次触球都塞进已设上限的经理时间线。
4. 用固定事件验证无犯规、犯规无牌、两黄、直接红、换人前后同槽不同人、同毫秒两事件和重复读报告。引擎回归比较连续推进与跨进程恢复、开关统计、开关采样。增加球在飞和有利期间的定点快照。传球判定至少覆盖目标接稳、另一队友接稳、弹碰后被断、越位和半场未决。射正须覆盖进球、偏出、中框、封堵、扑出及扑后补射，未验证前保留 notCollected。

## 4. 第一场验收比赛

用可控动作样例检查精确计数，再用真实 GRF 比赛检查接入。下表是测试输入与期望值，不要求随机 AI 在指定分钟自行打进特定进球。

| 比赛动作 | 必须观察到的结果 |
| --- | --- |
| 主队槽 8 的 A 上半场射两脚进一球，持一张黄牌。进入中场后退出进程 | 半场 1–0。重建后仍停在 `HalfTime`，A 的射门、牌、体能和基本能力都在，下半场无人触球 |
| 以 B 换下 A，同时让两名留场者交换位置 | A 的出场区间结束，B 使用本人能力，零牌零进球。两名调位者计时连续。消耗一个名额 |
| B 射一脚未进。63:00 查看并申请 C 换 B，63:17 第一次合法死球生效 | 同一分钟两次保存均成功。期间 B 仍在场。C 入场后再次重启进程，A 和 B 仍能单独导出 |
| C 射一脚进一球，90:00 终场，无其他射门 | A、B、C 依次为 2700、1097、1603 秒，合计 5400 秒。三人的射门为 2、1、1，进球为 1、0、1。主队两次换人、四次射门、两粒进球 |
| 单独构造有乌龙、归属缺失、罚下及未执行换人的变体 | 每队正式比分等于正常进球、对方乌龙送分、未归属进球之和。退场者不能回场，罚下不能补人，终场过期的申请不扣名额 |

必须再跑四组交叉检查。

1. **推进方式。** 连续运行、进程内停下、跨进程恢复都在相同窗口执行相同调整。额外在传球飞行中、裁判掌握有利时、同一次死球准备前保存。逐项比较首次出现差异的物理步、比分、人员、体能、未决动作和终场报告。
2. **采集开关。** 统计开关与回放开关四种组合，以及不同采样频率。相同输入下比分、人员、判罚与运动轨迹一致。统计开启时报告正文一致。先重复空白对照评估自然差异，不能只凭相同种子判断。
3. **恢复与故障。** 旧窗口、跨场快照、名单变化、错误构建、重复请求、只改草稿后读档、终场写入失败。验证只拒绝无效操作，已保存状态可继续使用。记录耗时、峰值内存、快照与报告字节数，检查[现有 45 秒进程上限](https://github.com/mengguangxuan/Football_club/blob/dfac800ea3a4a5e07135cdcf97ffed66895b39c4/backend/src/main/scala/services/matches/utils/GrfMatchEngine.scala#L167)。
4. **项目回归。** 更新 [GrfMatchSmoke](../../backend/src/test/scala/services/system/GrfMatchSmoke.scala)、[MatchReportSmoke](../../backend/src/test/scala/services/system/MatchReportSmoke.scala)、[MatchQuerySmoke](https://github.com/mengguangxuan/Football_club/blob/dfac800ea3a4a5e07135cdcf97ffed66895b39c4/backend/src/test/scala/services/system/MatchQuerySmoke.scala)。把“草稿立即耗额”“必须有完整帧才有统计”等旧断言换成实际回执与独立报告断言。后端运行 `sbt compile` 和 `sbt "Test / runMain services.system.FootballBackendSmoke"`，前端运行 `npm run build` 并联调中场及临场换人。

## 5. 切换与回退

**第一轮可验收点是 P4，正式切换点是 P7。** P4 证明原生引擎正确，P7 证明经理游戏在没有回放时也能开场、调整、续跑、结算和查询。P8 按指标逐项发布。若产品要求旧页面某项能力不能缺失，对应指标的验收提前到切换前，不用回放推导填补。

新开局明确记录协议与构建。保留旧运行目录和原库，测试只写独立库。切换失败时停止创建新协议比赛，保留未完成比赛的原构建与快照。已经确认的赛果和报告保持不变。无需为本次重构批量迁移旧档，也不能把半场数据冒充全场。

[upstream]: https://github.com/google-research/football/tree/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine
[stats]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/utils.hpp#L38-L62
[goal]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/match.cpp#L924-L980
[envstate]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/game_env.cpp#L351-L356
[context]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/main.cpp#L216-L235
[matchstate]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/match.cpp#L643-L757
[body]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/player/playerbase.cpp#L155-L167
[team]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/team.cpp#L50-L142
[ref]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/referee.cpp#L93-L118
[task]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/gametask.cpp#L55-L63
[core]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/gfootball/env/football_env_core.py#L191-L240
[activate]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/player/player.cpp#L88-L131
[kick]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/teamAIcontroller.cpp#L1104-L1140
