# GRF 如何执行教练指令

[执行协议](grf-directive-protocol.md) · [验证与示例](grf-directive-checks.md) · [已有行为类型](tactics-v1-types.md)

**[首版运行说明与边界](grf-directives.md)。** 以下保留算法设计，核心控制逻辑已在 Fork `d465821` 接入。时间、距离、权重都是首轮对照实验的起点，未实测标定。只扩展经理模式的开放比赛。定位球、手控、守门员和已经开始的触球动画沿用原生控制。

## 1. 先决定何时读场面

[Match::Process](../../backend/football/third_party/gfootball_engine/src/onthepitch/match.cpp#L902) 依次镜像并处理两队，随后才更新双方控球信息。[Team::Process](../../backend/football/third_party/gfootball_engine/src/onthepitch/team.cpp#L434) 又逐人推进。[Humanoid::Process](../../backend/football/third_party/gfootball_engine/src/onthepitch/player/humanoid/humanoid.cpp#L226) 在需要命令时才遍历队列，选第一个可用动画。如果在某名球员请求命令时才争抢名额，遍历顺序和动画时机会决定谁能跑。

建议在 [GameEnv::ManagerTick](../../backend/football/third_party/gfootball_engine/src/manager.cpp#L259) 加两个入口。所有新增状态归当前 Match 和双方 Team 持有。只读规则与跨步运行状态分开。

```text
第 t 步开始，尚未进入 ProcessPhase
  TacticalContext    从 t−1 已结束的同一场面生成双方视图
  TacticalEvaluator  逐人逐动作匹配条件，保留获胜规则及来源
  TacticalCoordinator  续留或释放旧任务，统一审核新任务，发布只读结果
ProcessPhase         控制器按需读取结果，原生动画与物理继续处理
第 t 步结束           用已发生的触球和双方控球采样更新观察状态，供下一步使用
```

- 首步无已确认球权。使用 physicsTick，当前每步 10 ms，比赛钟另受 [matchDurationFactor](../../backend/football/third_party/gfootball_engine/src/onthepitch/match.cpp#L1909) 调整。每步查撤销条件和持球偏好，每 10 步及控球易主时评估新跑动。采样回放、切分请求和输出日志不能改变决策步。
- 两队只读同一份输入，各自只能看到本队的指令与任务。帧内哨响、出界、球员失活、门将接住或发生改变球权的新触球时，控制器可撤销过期建议，不能依靠刚更新的半边场面重新分配。下一步统一处理。原生控制器继续使用自己的感知和动作可行性。
- 无规则且无上限直接旁路新增动作逻辑。运行中清空配置立即释放本队任务。监测球权独立于是否有指令，允许下次启用。所有新增判断无随机抽样。

## 2. TacticalContext 记录什么

| 事实 | 判定与边界 |
| --- | --- |
| 当前人员 | 以 side、squadIndex 固定身份，按当前在场分配查 SlotIndex。忽略 inactive 和被罚下者。临时代守门员也排除外场动作。不可用动态角色覆盖教练指定位置 |
| 坐标 | 使用 [GetPitchPosition](../../backend/football/third_party/gfootball_engine/src/onthepitch/player/player.cpp#L74) 和按 isBallMirrored 还原的已提交球坐标。取 d=主队 +1、客队 −1，本队视角 X=d·x 向前，Y=−d·y 向右，地面单位米。控制器内转换回局部坐标用 dLocal=−GetDynamicSide()，点为 (dLocal·X, −dLocal·Y)。[镜像](../../backend/football/third_party/gfootball_engine/src/base/math/vector3.hpp#L46) 同时反转两轴 |
| 相对侧与距离 | 球场半长 55、半宽 36。球 Y 小于 −12 为左、大于 12 为右，边界归中。与该位置的 lane 同侧为 Strong，异侧为 Weak，任一居中则两者均不命中。within 按实际球员与球的二维距离 ≤ 阈值。禁止直接使用回放比例或 [FormationEntry](../../backend/football/third_party/gfootball_engine/src/gamedefines.hpp#L258) 内部 y 判边 |
| 比分 | 按本队进球减对手进球的符号匹配。生涯 revision、比赛上下半场、攻防阶段分别处理 |

**球权与持球人。** [现有统计](../../backend/football/third_party/gfootball_engine/src/manager_possession.hpp#L164) 用连续两步独占确认球员，owner 可在争抢中保留。[统计采集](../../backend/football/third_party/gfootball_engine/src/manager.cpp#L265) 受 collectStats 控制。不能只读 owner，也不能把预计最先到球的 designated player 视为持球人。

1. 从 [SetLastTouchPlayer](../../backend/football/third_party/gfootball_engine/src/onthepitch/team.cpp#L262) 取得真实接触和出球种类，在统计开关外采集。复用双方更新完毕后的独占判据，抽出纯观察函数，保持原有报表计数。紧急解围标识也要从 [统计开关](../../backend/football/third_party/gfootball_engine/src/onthepitch/player/controller/elizacontroller.cpp#L1160) 解耦。
2. 开放比赛中最后触球者仍活跃、有控球、对方无控球且同人连续两步成立才进入 Controlled(side, player)。记录上次出球步，出球者未再次触球不能靠残余控球标志确认。已确认控球队正常传球离脚立即切到 InFlight(side)，持球人为空，直至接应确认、对手触球、出现争抢或超时（初值 300 步）。同一步多个触球按实际顺序处理。
3. 争抢、未决解围、射门、无依据的散球进入 Unknown，双方不启动指令。进入 Unknown 的首步即停用进攻建议，只有单纯控球标志中断可保留名额最多 10 步，原队重新确认后再查安全性。对手触球、争抢或超时直接释放。死球、定位球、门将抱球及半场边界清空开放比赛任务和易主历史。重新开球后首次确认按 Settled 处理。
4. Unknown 不改写上次明确控球队。新确认球队与上一明确球队不同时，记首次可用新球权的决策步为 turnoverTick。满足 `0 ≤ physicsTick − turnoverTick < 300` 时攻方 AttackPhase.Transition、守方 DefencePhase.Transition，达到边界转 Settled。正常同队传接不重置时间。无确认易主就不能触发反抢。

## 3. TacticalEvaluator 如何选择规则

先筛选在场身份与 Target，再核对比分、控球分支、阶段和分支内全部条件。WithBall 要求本人确实持球。Support 排除持球人，要求本队控球，无 carrier 限制时允许本队传球在途。指定 carrier 时同一人须同时匹配 who 和 qualified。Defend 要求对手控球。缺失的事实不能满足显式条件。

按“球员、动作”分组。个人优先于阵型位置、位置类别、全队。同级有附加条件的命中优先于无条件命中，再取 Rarely、Balanced、Often 中较低者。条件包含 score、phase、side、within、carrier。记录所有并列来源，倾向只加一次。记 b 为 −1、0、+1。未命中默认走原生逻辑，人数限制始终独立检查。

## 4. 无球动作与多人分配

现有 [CalculateDynamicRoles](../../backend/football/third_party/gfootball_engine/src/onthepitch/teamAIcontroller.cpp#L499) 负责同角色换位，[GetAdaptedFormationPosition](../../backend/football/third_party/gfootball_engine/src/onthepitch/teamAIcontroller.cpp#L327) 计算随球和局势变化的阵型锚点 A。两处保持原义。直接改 A 会连带影响换位、盯人和第二人逼抢判断。

| 动作 | 候选与执行 |
| --- | --- |
| Overlap | 在本人基准边路找实际位于该侧、身前至少 3 米的最近外场队友作参照，同距按位置下标。先到其身后 3 米、向边线外移 3、4 或 5 米的途经点，再沿同一外侧跑到其身前 3、4 或 6 米。边线内留 1 米。无参照、路线过窄或无法超越则拒绝。弱侧队友可以是无球边锋 |
| DropDeep | 面向球回撤，试探自身身后 4、7、10 米及横向 0、±3 米的接应点。要求缩短接球距离、与队友至少相隔 3 米、传球线路净距至少 1 米 |
| StayWide | 以本人 lane 判方向。右路 Y 加 3b 米，左路减 3b 米，受原横向范围限制。中路位置无约定侧时不强选边。与跑动同向时不叠加两次，冲突时优先已批准的路线 |
| Press | 在 [ElizaController 的追防分支](../../backend/football/third_party/gfootball_engine/src/onthepitch/player/controller/elizacontroller.cpp#L453) 调整 huntDistanceThreshold，初值乘 1+0.2b。保留第一人直接争球、盯人、疲劳和第二人的动态锚点距被追防者不足 10 米的约束。仅对已确认对手持球者且与原追防对象一致时调整，不直接强制抢断或拉出第三人 |

**跑动选择。** 新增的两类路线只在匹配对应 Run 偏好时生成。Balanced 开启基础评分，Rarely 相对它降分，0 人限制禁止启动。单独下上限不生成任务。未配置时沿用原生一般性前插。若教练要求减少原生前插，Codex 应提示当前边界。Rarely 仍可能让原先不会套上的球员发起套上，人数限制也不能保证某人始终留守。

1. 检查场界、越位线、队友占位和可达性。按本人当前最大速度跑完全程仍超过 5 秒就放弃。试用 `0.4·clamp01(净距/6) + 0.35·clamp01(线路净距/3) + 0.25·(1−clamp01(路程/30)) + 0.12b`。单位米，净距取终点到最近对手的距离。将球与终点连成线段，线路净距取所有对手到该线段的最小距离。路程按途经点分段相加。低于 0.55 不申请。评分只比较这两类跑动。
2. 按启动步、位置下标保留安全的旧任务。新候选按得分降序、位置下标、动作（先 Overlap）、候选点枚举顺序排序。依次试放，若同人已有任务、终点距已选终点不足 3 米、任一相交组会超限则跳过，再试后续候选。按当前人员重算每组人数，只对同类动作计数。贪心分配保证合法，暂不保证全队总分最高。
3. 保护身后空间。若路线使一人从球后移到球前，试放后至少保留两名球后外场人（X ≤ 球 X），按全部已分配终点和其余球员实际位置重算。已有不足时禁止继续抽走球后人。该保护只限制额外跑动，不能保证原生 AI 的最终防线人数。
4. 批准时冻结执行者、启动侧和路径。转边后仍沿原侧接应，启动条件不逐步重触发。到达途经点 1 米内才切换到终点。到终点 1 米内算到点。套上完成还须在与参照队友的前后顺序反转时，实际比他更靠该侧边线至少 2 米。若队友位移使这一步失效，仅记录未完成的尝试。
5. 接球、本人或参照者离场、失权、哨响、到点、超时（500 步）、连续 30 步目标被安全检查挡住或指令撤销时释放。结束后同人同类等 100 步才能再申请，避免连续回撤。新配置重查上限，死球清空任务和等待时间。替补不接管未完成任务。

**控制器接入。** [后卫](../../backend/football/third_party/gfootball_engine/src/onthepitch/player/controller/strategies/offtheball/default_def.cpp#L31) 不读 makeRun，[中场](../../backend/football/third_party/gfootball_engine/src/onthepitch/player/controller/strategies/offtheball/default_mid.cpp#L43) 和 [前锋](../../backend/football/third_party/gfootball_engine/src/onthepitch/player/controller/strategies/offtheball/default_off.cpp#L42) 才读它。[supportRange](../../backend/football/third_party/gfootball_engine/src/onthepitch/team_shape.hpp#L25) 又把边后卫向前接应限制为 A 前 8 米，开启 makeRun 也不变。

三处统一在进攻接应混合后、AddDefensiveComponent 前调用同一函数。有任务时禁用该人的原生 makeRun 加力，改用当前途经点或终点作为接应目标。仅该任务可暂时放宽对应方向的锚点范围，首轮套上前限 22 米、回撤后限 12 米、横限 10 米。保留 [排斥与越位检查](../../backend/football/third_party/gfootball_engine/src/onthepitch/player/controller/elizacontroller.cpp#L803)，对调整后的目标重查越位线、场界和碰撞。随后仍经过防守修正、速度限制及 [移动命令](../../backend/football/third_party/gfootball_engine/src/onthepitch/player/controller/playercontroller.cpp#L531)。失去许可立即恢复常规范围与回收，不瞬移。

## 5. 持球选择

[GetOnTheBallCommands](../../backend/football/third_party/gfootball_engine/src/onthepitch/player/controller/elizacontroller.cpp#L842) 先按战术收益筛接球队友，再在短、长、高球中择优，之后才检查传球门槛。横向转移可能在第一关就被丢弃。盘带是末尾的移动输出，传球和射门是命令队列中的候选。这里没有统一的“传中概率”旋钮。

1. 复用 [_GetPassingOdds](../../backend/football/third_party/gfootball_engine/src/onthepitch/player/controller/elizacontroller.cpp#L1187) 内的接应点估计，按队友和球型逐个分类，长传有额外向前的提前量。原生第一关未通过者，仅对命中 Often 的相应球型补算。所有新增候选须有正的传球评分、超过 passMinimum、接球人当前不越位且预计接应点在界内。无偏好时保持原有筛选与顺序。
2. Cross 要求起点 3X ≥ 55、|Y| ≥ 20.15，预计接应点 X ≥ 38.5、|Y| ≤ 20.15，且起点的 |Y| 比接应点的 |Y| 大至少 5 米，允许低平球。其余起终点处于相反边路（±12 米以外）才算 SwitchPlay。一次传球只归一类。已有 [crossIntoBox](../../backend/football/third_party/gfootball_engine/src/manager_movement.hpp#L25) 在出脚时预测两秒内能否进入禁区，实际是否进入还需轨迹证据。
3. 先保存原生最佳传球供紧急解围判断。对符合类别的候选在归一化 totalRating 上加 0.08b，再与 passThreshold 比较，取过线者中最高正分，同分沿用队友顺序和短、长、高球顺序。Dribble 另将普通传球门槛增加 0.05b，两项可并存。正向提高门槛前，复用 [AI_GetBestDribbleMovement](../../backend/football/third_party/gfootball_engine/src/onthepitch/AIsupport/AIfunctions.cpp#L238) 的唯一一次计算，要求速度为正、0.25 秒后仍在界内且距预计最近对手至少 1 米。不调整盘带能力值。
4. 只有实际持球者同时进入原生持球分支才应用。保留紧急解围和原射门机会。原本已有射门且无传球排在前面时，新传球只作射门后的备选。最终仍由 _AddPass、AI_GetPass、动画选择及 [触球时修正](../../backend/football/third_party/gfootball_engine/src/onthepitch/player/humanoid/humanoid.cpp#L440) 执行。选中传中、实际传出、队友接到是三件事。

## 6. 状态归属

- Match 保存最后确认控球队、最近确认易主步、当前球权状态与开始步、独占候选与连续步数、出球人和出球步。Team 保存当前配置、各人各类可再次申请的步数、执行者的报名编号、动作、来源、启动侧、起止步、路径、当前路径段、参照人、上一步相对前后关系、是否已外侧超越及受阻计数。每步只读视图、名单索引和上限计数可重建。
- 用独立的 C++14 纯函数测试条件、几何和分配。绑定只做解析。经理模式读写与控制器接入分开，新增编译单元登记到 [sources.cmake](../../backend/football/third_party/gfootball_engine/sources.cmake)。按[验证顺序](grf-directive-checks.md)接通，未支持的分支不可默默忽略。
