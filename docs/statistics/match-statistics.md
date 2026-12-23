# 从比赛记录构造赛后统计

单场统计通过 [GetMatchReportMessage](../../backend/src/main/scala/services/matches/api/GetMatchReportMessage.scala) 查询。经理模式读取 GRF 的正式报告，具体采集范围见[实施记录](../grf/grf-manager-status.md)。下文的回放推导规则仅适用于仍在运行的旧比赛流程。

## 读取报告

`getmatchreport` 返回球员 `players`、双方控球 `possession` 和主客队顺序的 `teams`。球员和球队共用 `field`。可累加项目按球队汇总，比率先合计分子、分母再相除。无法判定时返回空值，旧存档可能只保存部分事件。半场进球按 `HalfTime` 之前的事件统计，并要求全场进球数与赛果一致。

## 赛后查询分层

`POST /api/getmatchreport` 接收 `worldId` 和 `matchId`。找不到比赛返回 404，未完赛或经理比赛缺少正式报告返回 409。简略赛果返回空报告。原有九个专项及重复接口已移除。

旧详细比赛仍由 [RecordedMatch](https://github.com/mengguangxuan/Football_club/blob/ef29c56cae65c2f612bcebafe17041310a94dedf/backend/src/main/scala/services/matches/utils/RecordedMatch.scala) 在单次请求内复用传球、控球、跑动和位置索引。经理比赛缺报时禁止调用这条路径。

## 空间和传球

- 主队向右，客队将两轴同时反转后再判定方向。图上保留实际坐标。GRF 的球场半长、半宽为 55、36 米，显示坐标的单位分别为 1.088、0.70224 米。禁区从球门线向内 16.5 米，半宽 20.15 米。
- [触球](https://github.com/mengguangxuan/Football_club/blob/1ca554e53b6c73bc213ada7a63bc52ca2fccfe7d/backend/src/main/scala/services/matches/utils/BallContacts.scala)包含传球、射门等动作自带的触球，每个事实只算一次。前场三区触球占两队各自前场三区触球之和的比例表示场势。左中右按进攻方向等分宽度。防线高度取运动战每帧中后卫和边后卫的平均纵坐标，再按帧平均。
- [传球结局](https://github.com/mengguangxuan/Football_club/blob/1ca554e53b6c73bc213ada7a63bc52ca2fccfe7d/backend/src/main/scala/services/matches/utils/Passing.scala)先判定实际接球人。[接球位置](https://github.com/mengguangxuan/Football_club/blob/1ca554e53b6c73bc213ada7a63bc52ca2fccfe7d/backend/src/main/scala/services/matches/utils/PitchAnalysis.scala)取该步本人触球点，缺少时只在其持续控球期间向后找最多两步的首个球位样本。夺回位置同理。预定接球人和传球目标均不充当实际落点。
- 传球成功率按已判定传球计算。分区以出球点为准。近身样本要求出球同一步有对手距球不超过 2 米。接球点更靠近对方底线计向前，纵向前进至少 10 米计渐进，分母只含起终点可定位的成功传球。传入禁区要求从外到内，出球点在禁区宽度之外计边路。门将出球按实际阵容槽位识别，统计成功出球之后同一控球回合出现射门的回合数。
- 角球按连续准备阶段合并，依据角旗附近的球位归属球队。没有落点样本的准备阶段不计入已定位数。前场压迫参考比率使用靠近对方球门的 60% 区域内对手传球数除以本方确认拦截和犯规数。缺少抢断，不能与标准 PPDA 混用。

## 失权和后果

[TurnoverImpact](https://github.com/mengguangxuan/Football_club/blob/1ca554e53b6c73bc213ada7a63bc52ca2fccfe7d/backend/src/main/scala/services/matches/objects/matchplay/possession/TurnoverImpact.scala) 组合一次运动战易主、对手取得控制的位置、后续射门和进球。以原队进攻方向统计后中前三段，保留未定位组。射门与进球必须在对手接下来这次连续控球之内，进球终止回合的那一步也计入。一次回合多次射门仍只计一次危险失权。快速被射门采用 6 个引擎步以内的观察窗。

个人按失权前最后控球人查看。传球失权沿用已确认关系。带球后易主要求此前连续持球的采样位移至少 3 米，且最后一步和易主步未传球或射门。两者都不能确认时不推断失误原因。射门后对手控球也可能形成易主。数据无法证明球员主观责任或对方一定发动了反击。

## 跑动和体能

[跑动](https://github.com/mengguangxuan/Football_club/blob/1ca554e53b6c73bc213ada7a63bc52ca2fccfe7d/backend/src/main/scala/services/matches/utils/MovementAnalysis.scala)按引擎实际时间估算。当前配置每步 0.1 秒，比赛时钟 90 分钟对应 3000 步。只累计连续运动战相邻站位的直线距离，排除中场、死球、人员更替和超过 15 米每秒的跳变。持续控球纵向推进至少 10 米计一次渐进带球。跨过 5.5、7 米每秒分别计一次高强度跑和冲刺，按 ±3 米每平方秒统计加减速阈值的跨越。区间内短暂变化可能漏记。体能使用参赛快照和与终场相同的扣减规则，不读取后来训练或转会后的体能。

## 暂不能确定的指标

还缺射门轨迹与扑救、封堵、解围、越位判罚、抢断、对抗双方和结果、停球失误、门将出击与高空球处理、伤病等直接证据。边路入禁区不能证明传中意图，近身站位不能证明主动压迫。暂不推断越位陷阱意图、战术因果、重大机会、xG、xA、评分、个人长期负荷基线、医学风险、士气或舆情。缺少这些证据时保留未知。
