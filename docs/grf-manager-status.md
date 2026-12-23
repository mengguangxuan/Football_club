# GRF 经理模式实施记录

2026-12-23　[引擎 2b6389b](https://github.com/mengguangxuan/football/commit/2b6389b73e1de18c78574c10328f2280784c31f7) 将进球判定时球心与判定面（距中线 55.17 米）的交点写入 `statistics.goalCrossings`，按发生顺序记录，含乌龙球。坐标以进攻方正对球门为准，中心为零，向右为正，单位米。门将位置取进球判定步，纵深从球门线向场内为正。若能关联进球射门与门将，另记录射门期间每 10 毫秒采样的最小水平距离和该步球高。距离按球员位置计算，无法推断身体接触或扑救责任。

快照升至 11，须重新构建，旧在途比赛需原程序续跑。协议 13、报告结构 9、统计规则 11 不变。新字段为增量明细，旧报告缺少数据时不绘图。赛后速览及导出 JSON 均可读取，不依赖回放开关。

2026-12-23　[引擎 1168d98](https://github.com/mengguangxuan/football/commit/1168d9827cd1b00a3109b3df09199f3bbbbac5c2) 使用经理协议 13。开场与临场调整都保留战术板坐标供开球使用，另传 `referenceX` 作为无球阵型的纵深参考。以外场球员最靠前与最靠后的 X 中点为原点，半径取实际半跨度与 16 的较大值。默认 18～49 映射到约 −0.97～0.97，窄阵型保留压缩比例。门将和横向坐标沿用原来的转换。这个比例只决定阵型参考，实际跑位还受控球权、攻防指令和接应影响。

回放的零时刻帧在裁判布置开球后采样。快照格式仍为 10，报告结构 9，规则 11。需要重新构建引擎，先前在途比赛须用原版本继续。固定事件回归样本显式传入原测试坐标，另用 `test_reference_depth`、`test_reference_change` 和 `GrfWireTest` 检查纵深、开球与临场调整。

2026-12-23　[引擎 94084dd](https://github.com/mengguangxuan/football/commit/94084ddab9d35a53ef65b976e67d66684d3a405b) 将经理模式的物理时间与比赛时钟之比设为 30/90，同步缩放体能消耗。每个 10 毫秒物理步在计时期间推进 30 比赛毫秒。中场和终场仍为 45、90 分钟。开回放后每 1000 比赛毫秒采样，另保留窗口帧。需要重新构建原生绑定，旧在途比赛须用原程序及构建续跑，已结算的结构 9、规则 11 报告可继续查询。

固定事件检查点测试显式使用原时钟比例。新增 test_manager_duration 采用默认比例，检查跨进程分段推进、死球战术、中场换人和终场报告。曼联对考文垂单场对照在首次死球调整同一站位，中场用梅努换下 B 费。活球模拟从 296.61 秒增至 1792.37 秒，死球窗口从 6 增至 17，曼联传球从 26 增至 88。首次死球时刻不同，仅作为一次试跑记录。

2026-12-22　[P8](grf-refactor-implementation-plan.md#2026-12-22-增量审计与下一批开发) 已接入首批统计。经理协议 12，快照格式 10，报告结构 9，统计规则 11。未决传球、射门、对抗、拦截、解围、球权和累计统计随引擎保存。旧快照请用原程序与原构建续跑，旧报告请用原版本查询。新版拒绝旧报告，不补零。

- C++ 从已确认判罚统计犯规、黄牌、直接红牌和越位，从实际离场状态统计罚下。两黄罚下记两黄、零直接红、一次罚下。角球按判给球队计数，开出与否不影响计数。
- [传控规则](https://github.com/mengguangxuan/football/blob/a4f83c3fa156e17d21f7beb6d019f958fcd374cf/third_party/gfootball_engine/src/manager_possession.hpp)按报名身份跟踪，同一物理步同一人只计一次触球。传出后由另一名队友控制计成功，对手控制、本人重新控制、明确出界或同队接球越位计失败，中断时证据不足则保留未判定。接球队员在关联有效时射门，给传球人记关键传球，该射手直接进球再记助攻。运动战控制权易手记失权，射门后直接交给对手和死球重置除外。多人连续干预的归属仍需校准，传控类均标为 `partial`。
- 实测使用测试夹具、关闭回放、中场不换人。种子 3 客队一次犯规、一张黄牌。种子 7 主队一次越位，26 次传球中 20 次成功、5 次失败、1 次未判定，客队获两个角球、两次助攻。种子 11 双方控制时间分别为 213600 和 61620 毫秒，加上 23230 毫秒争抢及未归属时间，合计 298450 毫秒运动战物理时间。

### 2026-12-22 射门明细、传中、球权回合与反击

规则 11 接入精简版 P1、P2。[射门跟踪](https://github.com/mengguangxuan/football/blob/a4f83c3fa156e17d21f7beb6d019f958fcd374cf/third_party/gfootball_engine/src/manager_shots.hpp)在同一次结算中生成结果和汇总。[回合和传中规则](https://github.com/mengguangxuan/football/blob/a4f83c3fa156e17d21f7beb6d019f958fcd374cf/third_party/gfootball_engine/src/manager_movement.hpp)使用引擎物理步和球位，无需开启回放。Python 只传输，Scala 保存开场报名映射。

- 射门记录射手、出脚坐标、比赛时钟、物理步、结果、中框、多人干预和本方回合下标。直接进球、接住、拨出合计为射正。被封堵、偏出、未判定各自单列。所有已记录起脚都有位置，结果仍为部分覆盖。同一步越位等中断可产生没有回合下标的未判定射门，不强行归到上一回合。
- 传中按出脚瞬间的既有球路判定。出脚在进攻三区，距中轴至少 20.15 米，未来两秒内出界前预计进入对方禁区且向中轴收进至少 5 米。地面和高球都可入选。采用原传球结果统计成功和未决，截断或越位仍保留尝试。此定义不能判断传球人意图。
- 首次确认控制时开回合，同队传递或补射延续，换队、死球、越位、进球或半场结束时结算。回合起止位置取球位。回合跨度包含传球飞行和短暂争抢，控球率继续使用原先确认的控球时间。射门后直接转交对手不计原队失权。
- 运动战失权关联对手紧接的一个回合，记录该回合的射门次数、是否进球及是否反击。只有该回合从进攻三区外夺回，且在 800 个物理步（8 秒模拟时间）内确认控球位置净前进至少 15 米并到达进攻三区，才计一次反击。失权后果表示时序关联，不能认定个人责任。

种子 1 在第 5579 步由客队夺回，客队报名下标 10 在第 6309 步传中，下标 5 在第 6442 步接球，第 6640 步射门，第 6683 步进球。跨进程回归在传中飞行途中及射门刚出脚时恢复，核对整份报告。该场客队 3 次传中，2 次成功，1 次越位。

沿用规则 10 的 40 场输入，去除新增字段和版本、覆盖说明后，原报告逐字段一致。共 1079 个回合、183 次传中（117 次成功）、106 次反击。811 次失权中，69 次后续回合有射门（共 73 次），24 次后续回合进球。100 次起脚中 18 次结果未判定，其中 5 次同一步越位，没有关联回合。没有引入 xG、PPDA、失误责任评分或战术效果模型。

### 2026-12-22 规则 10 过人漏检复核

在独立诊断构建中重跑下方规则 9 的 40 场，逐场报告与原版一致。另取默认阵型种子 2、3、5、6、7、11、17、42 和调整属性的种子 1 至 4，逐步核对连续控球期间三米内双方的位置。12 场出现 7 段近身前后换位，其中 6 段没有对应防守人进入地面对抗跟踪。旧实现还要求动作结束时已经完成超越，种子 5 的对抗在物理步 8028 结束，到 8074 才满足领先距离。

种子 3 的物理步 9099 至 9159，客队报名下标 5 持球前进 2.574 米，从落后主队报名下标 4 的球员 1.053 米到领先 0.506 米，最近约 0.93 米。全段没有干扰或滑铲动作。新规则在这次连续控球中记双方各一次过人和被过。跨进程回归在第 9130 步（比赛时钟 1531800 毫秒）保存和恢复。

规则 10 复测同一批输入，默认组 24 场记录 9 次过人，调整属性组 16 场记录 8 次，共 16 场出现 17 次。双方过人和被过对应，剔除规则版本和这两个计数后，40 场原报告逐字段一致。没有独立人工标注，以上数字不能直接换算为召回率或准确率。

同一批 40 场中，非门将主动非踢球触球高度至少 1.5 米的回调共 45 次（筛选定位球前），仅 1 次两米内有非门将对手，该对手当时没有触球动画。100 次射门中，非门将意外碰撞候选的最大纵向绝对坐标为 44.8852 米，距门线仍有 10 米以上。这两项缺乏符合规则的正例，暂时保留原口径，需定点场景验证。

### 2026-12-22 规则 9 过人、高球争抢与射门干预验证

规则 9 只在已启动的地面对抗内判定过人。默认阵型种子 1 至 23 和 42 共 24 场，53 次射门，51 次禁区内。种子 8 客队唯一一脚来自禁区外。种子 23 客队报名下标 8 的球员射门遭多名对手干预，结果未判定，主队没有因此获得封堵。两场均已纳入回归。种子 3、7、11、17 去掉新增字段、版本和覆盖信息后，原有报告与规则 8 一致。

另取种子 1 至 16，将双方球员带球、控球设为 0.98，头球、速度设为 0.95，站立抢断、滑铲设为 0.25。47 次射门中 43 次在禁区内。两组共 40 场未触发过人、高球争抢或门线封堵，三项正例仅在原生规则测试验证。实际比赛的检出率仍需用定点场景校准，零计数不证明比赛中没有对应动作。

### 2026-12-22 跑动、站位、带球与传球环境

[空间统计](https://github.com/mengguangxuan/football/blob/a4f83c3fa156e17d21f7beb6d019f958fcd374cf/third_party/gfootball_engine/src/manager_spatial.hpp)在双方更新后按运动战物理步采样，每步 10 毫秒。上下半场分开，换人沿用报名身份，快照保留连续采样状态。七项新增覆盖均为 `partial`。

- 球员热图按本队进攻方向排列，10 列从己方球门到对方球门，6 行从左到右，按行存储，越界落入边格。平均位置保留以中圈为原点、主队向正 X 进攻的场地坐标。疲劳取最后一次运动战采样的引擎疲劳值，仅描述本场模拟。
- 距离累计相邻有效步的平面位移，停表、换人、半场切换和超过 15 米/秒的跳变断开轨迹。按连续且不重叠的 100 毫秒窗口计算平均速度。低于 5.5、从 5.5 到不足 7、达到 7 米/秒分别累计普通跑动、高速跑、冲刺时间。跨入 5.5 和 7 的次数分别计高速跑和冲刺，直接进入冲刺可同时计两项。相邻窗口加速度越过正负 3 米/秒² 阈值计加减速。残窗保留距离，不计分档时间和峰速。数据按模拟时间报告，不外推到 90 分钟。
- 同一人连续确认独占控球时累计带球距离，争抢、门将手持和未决传射等中断该段。结束时净前进至少 10 米记一次渐进带球。
- 球队宽度、纵深取至少两名在场非门将的横向、纵向跨度再按步平均。防线高度按步取中卫和边后卫距己方球门线的平均纵向距离，单独记录有效步数。
- 全场传球按出脚球位归入本方、中场或进攻三区。出脚时球的平面两米范围内有在场对手的传球另计，允许与三区重叠。距离无法说明对手是否主动逼抢。

种子 7 主队在三区分别尝试 7、14、5 次传球，其中 3 次有近身对手。上、下半场平均宽度分别为 37.59、36.50 米。种子 3、7、11、17 与上一构建逐字段对照，去除新增字段、版本及覆盖信息后，四场原有报告内容均一致。

### 2026-12-22 传球网络、推进与球权转换

[GRF 原生记录](https://github.com/mengguangxuan/football/blob/a4f83c3fa156e17d21f7beb6d019f958fcd374cf/third_party/gfootball_engine/src/manager_movement.hpp)跟踪本场报名身份。读取 `Ball::GetCommittedPosition()`，记录真实出脚和确认控球时的球位、比赛时钟与物理步，取消临时镜像后以毫米保存，报告换算为米。网络在终场按成功传球明细汇总，失权次数取自同一组失权记录。无需开启坐标回放。种子 7 的第 597、676、3992 个物理步覆盖客队出脚、确认接球与主队出脚，逐点对照同一步的原生球位观测。

- 传球在途时保存出脚点。接球方一脚传射也可直接确认接管。出界、越位和证据不足的中断没有控球终点。仅成功传球计入向前、渐进、进入进攻三区和传入禁区统计。判定方向按出球队，进攻三区从球场全长的三分之二处开始，禁区深 16.5 米、半宽 20.15 米。
- 失权点是原队最后确认控制或出脚的位置。夺回点取对手实际接管位置。按已确认的拦截、其他传球失权、抢断、紧急处理后易主和原因未知分列。多人参与时，夺回球员可能是拦截者或抢断者的队友。正常射门、死球和半场结束不计运动战失权。
- 默认阵型种子 7，主队 26 次传球、20 次成功、19 条有向连线、9 次向前、2 次渐进，越位传球单独标注。种子 3，客队 1 次传入进攻三区，主队 2 次传入禁区。种子 7 在争球、接球确认前后和越位前续跑，完整报告与连续模拟比对。

### 2026-12-22 抢断、拦截、对抗与解围

[防守规则](https://github.com/mengguangxuan/football/blob/a4f83c3fa156e17d21f7beb6d019f958fcd374cf/third_party/gfootball_engine/src/manager_defense.hpp)复用 [Possession](https://github.com/mengguangxuan/football/blob/a4f83c3fa156e17d21f7beb6d019f958fcd374cf/third_party/gfootball_engine/src/manager_possession.hpp) 的控球确认和报名身份。以下四项均为 `partial`。

- 对抗限于最近 300 毫秒有已确认持球人的地面争抢。对方球员在距球 3 米内开始实际干扰或滑铲动画，或在这种动作中真正触球时开始关联。每次对抗双方各记一次。抢球人触球后己方接管算抢断成功。对手重新控制或动作结束时原持球人仍稳定控制，防守方记负。多人介入、犯规候选、未决时中断或超过 1.5 秒记未判定。过人和高球争抢另计。
- 过人按连续独占控球区间分对手跟踪。双方持续相距三米以内，起始时防守人沿进攻方向领先至少 0.5 米，横向相距不超过两米。1.5 秒内双方曾接近到 1.5 米以内，持球人向前推进至少一米且反超至少 0.5 米，记过人和被过各一次。控球中断、他人触球、停表或等待有利判罚时断开跟踪。同一次连续控球对同一人最多记一次。过人和地面对抗胜负独立，不能相加计算对抗总数。此口径仅验证近身带球超越，无法判定防守意图。
- 高球争抢以先触球为胜，和随后谁控制第二落点分开。运动战中非门将主动以非踢球动作触及高度至少 1.5 米的球，且两米内恰有一名非门将对手处于触球动画、预计触球高度至少 1.5 米、动作触球帧相差不超过 10 步时，双方各记一次。首个高球触球后 20 步内抑制重复。该口径不区分头部与胸部，未覆盖所有争顶。
- 传球在途时没有持球人。对手主动切断传球，随后该方确认控球，记给最先主动触球者一次拦截。单纯身体碰撞不算主动拦截。出界、越位、传球队重新控制均不记拦截。
- 解围只跟踪非门将由 `_AddPanicPass` 发起、实际在本方禁区触球的紧急处理。高传、长传、踢射三种候选共用标记。实际出脚后，从禁区前沿离开且此前没有其他触球才计成功。横向离开、门将开球和普通长传不计。此类紧急出脚不列入传球尝试或射门。
- 固定种子 3 的默认阵型中，主队抢断成功 2 次、拦截 5 次。将双方五名防守队员回撤并设为中卫后，主队 1 号报名位完成一次解围。此场的三个续跑检查点为比赛时钟 242100 毫秒（对抗中）、1481400 毫秒（拦截待确认）和 3941100 毫秒（解围球在途）。

### 2026-12-22 射门与防守

[射门规则](https://github.com/mengguangxuan/football/blob/a4f83c3fa156e17d21f7beb6d019f958fcd374cf/third_party/gfootball_engine/src/manager_shots.hpp)按报名身份关联一脚射门。出脚后读取 GRF 已有球路，每 10 毫秒检查一次，最远 2990 毫秒。按进攻方向插值到整球过线平面，排除距门柱或横梁不足 18 厘米的边缘球。预测用于判断干预前的威胁。门框只在 `Ball::Process` 提交实际碰撞时登记，中框入网仍可射正。

- 同一射手直接进球确认射正。未受干预出界或中框弹出记偏出。明确射向门内时，门将接住或拨出计射正和扑救，非门将造成碰撞改向计被封堵和防守方封堵。后续进球优先于尚未结算的干预。补射另起一次。
- 禁区内起脚取射门时已提交球位，按对方禁区边界（纵深 16.5 米，半宽 20.15 米，含线）计数。该字段覆盖所有已记录射门。
- 至少两名不同对手在同一在途射门中触发干预，射手记一次多人干预。原球路明确射向门内且身体碰撞后仍明确朝门内时，允许后续门将接住或拨出获得扑救，前一次碰撞不计封堵。同一门将先拨再接计一次接住。同一步多人碰撞无法拆分，乌龙、哨声中断及证据不足的干预仍保留未判定。
- 门线封堵只计非门将身体碰撞形成的已确认封堵，球心须在门线前一米内，距两柱和横梁超过 18 厘米，碰撞后纵向速度指向场内且新球路不再明确入门。此项是封堵子集，不包含主动踢出或头球解围。除禁区内起脚外，上述新增指标均为 `partial`。字段见[报告说明](scala-backend.md)。
- 使用经理模式测试夹具，种子 7 客队 4 射 3 正，主队拨出一次。种子 11 客队一次中框，13 主队一次封堵，17 主队一次接住、一次拨出。种子 17 在三次出脚刚结束的物理步（12985、25159、28627）分别跨进程续跑，终场报告与连续模拟一致。

### 2026-12-22 争抢与折射

[每步采集](https://github.com/mengguangxuan/football/blob/a4f83c3fa156e17d21f7beb6d019f958fcd374cf/third_party/gfootball_engine/src/manager.cpp)在两队都更新完后读取双方的 `HasPossession()`。个人的 `HasUniquePossession()` 在队伍依次更新时可能读到对手上一步的状态。GRF 依据距离、速度等条件判断接近球的程度，双方可以同时满足。

- 双方同时满足时，等待期间的散球和当前争抢计入 `contestedMs`，保留未决传球。仅发生折射不确认接球或失权。
- 普通接球要求最后触球者连续两个运动战物理步持球，期间对方不满足持球条件。第二步确认时计入第一步的控制时间。换成另一人持球、出现争抢或失去持球信号会打断连续性。两步（20 毫秒）是初始校准值。快照新增上一步独占球员的报名身份。
- 明确传射或运动战中接稳球直接确认。一次触球后同一步传射仍处理动作，触球只记一次。死球时先结束传球，掷界外球者持球不取得运动战控制时间。
- 无人持球时先暂存时间。同队重新控制可计入该队控制时间，转给对手、双方争抢或死球时无法归属的时间计入 `contestedMs`。该字段不能直接当作对抗时长。

种子 7 的主队报名下标 10 传出后，旧规则在 2935980 毫秒判失败。当时两队同时满足持球条件。新规则等到 2950740 毫秒下标 9 独占，2950920 毫秒确认传球成功。上述三处及稍后的越位前均已跨进程恢复，整场事件、正式报告与连续运行一致。种子 3 验证第一次独占后的恢复和界外球准备，种子 6 验证 2313720 毫秒客队门将运动战接稳。

### 2026-12-22 定点续跑

[历史球路恢复](https://github.com/mengguangxuan/football/blob/a4f83c3fa156e17d21f7beb6d019f958fcd374cf/third_party/gfootball_engine/src/onthepitch/AIsupport/mentalimage.cpp)修正了反向处理两队时的球路恢复。GRF 在读入快照前先镜像已有对象，加载时新建的历史观测没有经历这一步，导致 AI 读到方向相反的历史预测。旧实现即使立即重新保存也能得到相同字节，但种子 5 到下一物理步就出现差异，随后漏掉犯规。现在读入每份历史观测时先与球的镜像状态对齐。该镜像修复本身未增加快照字段。接球越位导致的传球失败从规则 3 起计入。

[回归用例](../backend/tools/test_grf_manager.py)用独立进程在中场和指定时刻保存、恢复，对照不读档的整场比赛。检查存档点状态与坐标、后续阶段状态、全部事件和终场报告。下表时间均为比赛毫秒，球员编号均为队内报名下标。

| 种子 | 存档时刻 | 判定 |
| --- | ---: | --- |
| 7 | 4881600 | 主队 5 传出，4 个物理步后主队 9 越位。记一次传球失败 |
| 5 | 528120 | 裁判等待有利结果，566280 确认主队 2 对客队 9 犯规。另逐字节比较恢复后第一个物理步的快照 |
| 9 | 104040 | 裁判等待有利结果，继续比赛，整场未记犯规 |

种子 5、9 仅在测试中将双方平衡属性设为 0.05 以触发跌倒。额外抽查种子 2、5、7、18，各 5 个恢复点，每点再推进至 3 个目标时刻，60 次原生状态比较均一致。该抽查覆盖两种球队处理顺序，未穷举所有状态。

[全场统计开关测试](../backend/tools/test_grf_manager.py) 使用种子 42、每 5000 比赛毫秒采样，在中场恢复快照并将主队第 8 号槽位换为报名下标 11 的球员（均从 0 起）。统计开关两组的全部采样帧、剔除射门及私有序号后的事件、中场及终场比分、时钟、物理步、阵容、实际出场和体能均一致。只有开启统计的组导出正式报告。这个用例验证了固定决策和采样点的一致性，不能证明所有种子或每个物理步都一致。

2026-12-21　经理模式协议升至 2，快照字节布局仍为 1。需要重新构建。旧构建和旧快照留在原目录，用原程序继续。新构建支持开场分别设置两队的防守宽度和进攻纵深，在死球与中场按差异调整。Scala 校验 C++ 回执中的实际参数与确认毫秒。详见[战术接入方案](grf-tactics-implementation-plan.md)。

2026-12-20　[实施计划](grf-refactor-implementation-plan.md)的第一场无回放比赛已从开球跑到终场。普通死球与中场各换一人，24 人出场。终场后移除两张回放表，仍可读取详细赛果和个人进球、射门、出场时间。

## 当前入口

后端新开的详赛统一使用 [grf_manager.py](../backend/tools/grf_manager.py)，由 Python 创建环境、恢复快照并传输数据。阶段、出场区间和统计在 [C++](https://github.com/mengguangxuan/football/blob/a4f83c3fa156e17d21f7beb6d019f958fcd374cf/third_party/gfootball_engine/src/manager.cpp) 中处理。[Scala 适配器](../backend/src/main/scala/services/matches/utils/grf/ManagerMatchEngine.scala) 校验回执，将队内序号映射为生涯球员，并提交赛果。引擎构建使用主仓库锁定的 Fork 提交。

详赛现统一使用扁平的 DetailedMatch。旧格式请用原版本读取。前端尚未适配窗口确认。完整请求顺序见 [ManagerMatchSmoke](../backend/src/test/scala/services/system/ManagerMatchSmoke.scala)。

| 操作 | 请求与结果 |
| --- | --- |
| 开赛 | `startmatch` 移除经理模式开关。每队 11 名首发、最多 12 名替补。报名时冻结个人能力，首次推进按最终首发槽和替补顺序绑定队内序号。赛前只能在原报名集合内修正 |
| 查看 | `advancematch` 的 `targetMs` 是绝对比赛时间，默认 5400000。设 `stopAtRestart: true` 请求下一次合法重启前暂停。实际停点以 `getmatch` 中 `detail.clock.matchTimeMs`、`detail.phase` 和 `detail.windowId`为准。窗口内的 `restart` 表示 GRF 准备执行的重启类型，窗口外为空 |
| 坐标 | 按次启用 `recordPlayback`。用 `getmatchplayback` 读取 `(afterRevision, throughRevision]`，与正式报告独立 |
| 申请 | `changematchplan` 赛中只覆盖本队草稿，重交当前已生效方案可取消。运动战中有草稿时，再推进会尝试在合法窗口停下。遇到目标时刻可继续保留草稿。未执行的申请不占名额 |
| 确认 | 有 `windowId` 时，下一次 `advancematch` 必须带同值的 `confirmWindow`，推进目标要晚于当前时刻。双方同时确认，允许空方案。过期窗口拒绝。中场给继续留场者恢复 0.1 体能，上限 1，换人上限每队 5 人 |
| 结算 | `FullTime` 触发结算。世界版本、操作回执、删除快照、写入 `football_match_reports` 共用一次 SQLite 事务。相同操作 ID 和相同请求可重试。赛后 `getmatchreport` 直接读正式报告，射正只含已确认数。缺少报告或版本不兼容时返回 409 |

每次新操作使用当前的世界版本和新的操作 ID。生涯快照保存关键事件、已生效计划、草稿与确认名单。原生续跑数据只存于服务端，含构建标识、版本和开场指纹。更换构建不能直接续跑旧快照。

## Scala 适配层

2026-12-22　[AdvanceMatchMessage](../backend/src/main/scala/services/matches/api/AdvanceMatchMessage.scala) 在现有事务中读写续跑状态、坐标和报告。[ManagerMatchEngine](../backend/src/main/scala/services/matches/utils/grf/ManagerMatchEngine.scala) 只组织一次推进。协议类型在 `utils/grf/protocol`，正式报告只有一个 Scala 类型 [MatchReport](../backend/src/main/scala/services/matches/objects/apiTypes/MatchReport.scala)。[C++ ReportCheck](https://github.com/mengguangxuan/football/blob/2b037677a3312f074143674f315ee6970472ba70/third_party/gfootball_engine/src/manager_report_check.hpp) 在导出前核对出场区间、事件、双方汇总、传球和失权、射门和回合、跑动和热图。判罚、传球网络、分区统计和失权后果直接由确认记录生成。校验失败时中止推进，保留上次提交。

| 文件 | 职责 |
| --- | --- |
| [protocol](../backend/src/main/scala/services/matches/utils/grf/protocol) | 定义请求、响应、快照和事件。原生报告随响应以 JsonObject 传递。GrfContinuation 编解码数据库中的游标与原生快照。事件仍使用七元数组 |
| [GrfRequestBuilder](../backend/src/main/scala/services/matches/utils/grf/GrfRequestBuilder.scala) | 按开场名单绑定报名下标和能力，转换阵型、角色及调整差异 |
| [GrfClient](../backend/src/main/scala/services/matches/utils/grf/GrfClient.scala) | 对请求编码，调用 Python，处理 120 秒超时与临时文件，解码响应 |
| [GrfStateValidator](../backend/src/main/scala/services/matches/utils/grf/GrfStateValidator.scala) | 检查输入、阶段、时钟、窗口、事件顺序、构建和快照指纹一致性 |
| [GrfEventMapper](../backend/src/main/scala/services/matches/utils/grf/GrfEventMapper.scala) | 核对换人，将引擎事件投影到公开比赛时间线 |
| [GrfStateMapper](../backend/src/main/scala/services/matches/utils/grf/GrfStateMapper.scala) | 校验球员出场、阵容和比分，应用已确认的状态 |
| [GrfPlaybackMapper](../backend/src/main/scala/services/matches/utils/grf/GrfPlaybackMapper.scala) | 校验采样时序并转换坐标和球员身份 |
| [GrfReportMapper](../backend/src/main/scala/services/matches/utils/grf/GrfReportMapper.scala) | 核对版本、比分和事件流，附上固定报名表，以 JsonObject 保存 GRF 统计正文 |

统计正文扩展无需增加 Scala 类型。变更操作协议时先修改对应的协议类型与编解码，再改负责该信息的转换模块。Python 依赖字段是否存在来判断操作，未提供的窗口、快照、阵型或指令必须省略。见 [GrfWireTest](../backend/src/test/scala/services/matches/GrfWireTest.scala)。

## 引擎版本管理

2026-12-22　[独立 GRF 仓库](https://github.com/mengguangxuan/football) 从 Google 上游 `3d9e754` 分出。原有九次引擎改动按顺序迁入 [master 历史](https://github.com/mengguangxuan/football/commits/master/)，每次提交链接到主项目原记录。子模块 `backend/football` 锁定版本，迁移时为 [bbf98e7](https://github.com/mengguangxuan/football/commit/bbf98e7fcc0ce0bde9646f75f53dc67f3989aa11)。主项目保留 Python 通信、Scala 适配和集成测试，旧补丁及复制步骤已移除。

从主项目根目录初始化并查看实际版本和引擎历史。

```bash
git submodule update --init -- backend/football
git submodule status -- backend/football
git -C backend/football log --oneline -12
```

新克隆可直接使用 `git clone --recurse-submodules https://github.com/mengguangxuan/Football_club.git`。原先单独克隆了 Google 源码的工作区应先保存本地工作，将旧目录移出项目，再初始化子模块。本次迁移使用的工作区已完成转换。

修改引擎前检查子模块工作树和分支。Git 默认检出固定提交，开发时先从该提交建立工作分支或切到已同步的 `master`。需要跟踪官方更新时，添加 `upstream` 指向 `https://github.com/google-research/football.git`。先在子模块提交，在主项目根目录执行 `git add backend/football`，再运行下方构建和测试。通过验证后，先推送并核对 Fork 的 `master`，再推送主项目。构建脚本从 Git 索引读取子模块提交并校验子模块 HEAD，通过 `git archive` 导出，未提交的引擎文件不会进入构建。

构建标识包含引擎提交、编译器与 Python 版本、构建脚本和 Python 适配器。迁移保持协议与统计规则版本不变，但构建标识改变。在途旧比赛需用原构建续跑，已经结算的兼容报告可以继续读取。

## 复测顺序

以下命令从 `backend/` 开始，使用独立运行目录和测试库。WSL 中需已有 GRF 构建依赖和指定版本的 `backend/football`。如无旧 Python 环境，可省略 `GRF_DEPENDENCY_PYTHON`，让脚本安装依赖。

```bash
git submodule update --init -- football
unset PYTHONPATH
GRF_DEPENDENCY_PYTHON="$HOME/touchline-grf/venv/bin/python" bash tools/build_grf_linux.sh "$HOME/touchline-grf-statistics"
cd tools
py="$HOME/touchline-grf-statistics/venv/bin/python"
"$py" -B -m unittest -fv test_grf_manager test_grf_match
```

构建先运行 [C++ 规则测试](https://github.com/mengguangxuan/football/blob/2b037677a3312f074143674f315ee6970472ba70/third_party/gfootball_engine/src/tests/rules.cpp)。2026-12-22 复测通过 C++ 规则测试和 29 项 Python 测试，其中经理模式 25 项、旧事实处理 4 项。对照组覆盖重启和中场后的跨进程续跑、连续模拟、不同采样频率、统计与回放开关。此轮 WSL 构建标识为 `adb4e5ec66ec2860fd49b6b64930ec9e2cdcbb2464d227b9302997a7d7edb23b`，会随工具链或源文件改变。

回到 Windows 的 `backend/`，将用户名换成本机 WSL 用户。各项测试可独立运行。未安装 sbt 命令时可用[交接文档](handoff.md)中的启动器替换。

```powershell
$env:FOOTBALL_GRF_WSL_DISTRO = 'Ubuntu-24.04'
$env:FOOTBALL_GRF_PYTHON = '/home/<WSL 用户>/touchline-grf-statistics/venv/bin/python'
$env:FOOTBALL_DB_PATH = 'target/grf-test-career.sqlite3'
sbt compile
sbt "Test / runMain services.athlete.AttributeRegression"
sbt "Test / runMain services.matches.GrfWireTest"
sbt "Test / runMain services.matches.ManagerProtocolTest"
sbt "Test / runMain services.matches.ManagerReportTableTest"
sbt "Test / runMain services.system.VersionedTacticsSmoke"
sbt "Test / runMain services.system.VersionedManagerSmoke"
sbt "Test / runMain services.system.ManagerMatchSmoke"
sbt "Test / runMain services.system.FootballBackendSmoke"
```

- 固定输入核对 22 项字段、槽位次序、阶段事件与窗口。独立内存库验证同名比赛按生涯隔离、已确认报告不能覆盖。
- 经理比赛用临时库验证同一分钟两次保存、撤回草稿、客队死球换人、主队半场换人、非法回场和过期窗口。终场用 SQLite 的 `AFTER INSERT` 触发器制造异常，验证恢复原快照、报告数为零、重试只留一份报告。移除坐标表的操作仅发生在此临时库。
- `FootballBackendSmoke` 覆盖原生涯入口，另有独立的经理比赛测试。本轮只验证后端和引擎。
- 本机开局生成与导入另用测试库核对了 20 队、625 人、250 场后续比赛。球员属性按位置模板生成，尚无逐人实测数据。新开局标识为 `grf22-v1`，旧六维开局不会自动入选，旧存档未迁移。

## 后续工作

1. P0–P6 仍有边界用例待补，包括门将罚下后重排、压哨判罚、旧档提示和性能基线。
2. P7 已接入按版本分段的可选坐标采样。比赛中心按阶段、草稿和窗口操作，补齐未采指标提示、导出与浏览器联调，再切换前端。当前默认关闭采样。
3. 精简版 P1、P2 已完成。罕见干预校准和高级分析暂缓。未采指标不能从回放推测。
