# 战术系统的开源与公开源码参考

2026-12-23 · 为[战术系统设计](tactics-system.md)查阅的公开资料。下文区分源码、项目文档与迁移建议。已在本地编译并对照测试 rcssserver 和 librcsc 的解析器，见[CLang 战术表达审查](clang-tactics-audit.md)。未运行第三方完整比赛，也未引入其代码。

| 项目与证据 | 值得借鉴的机制 | 迁移边界 |
| --- | --- | --- |
| RoboCup [CLang 教练语言](https://rcsoccersim.readthedocs.io/en/latest/coach.html)与[动作定义](https://github.com/rcsoccersim/rcssserver/blob/ce870013f2c6b31b9e93774abb2822c2f346c287/rcss/clang/clangaction.h) | 将条件、区域、对象、动作和规则分别命名、组合、引用 | 语言能描述指令，仍需球员解释和执行 |
| HELIOS [阵型选择](https://github.com/helios-base/helios-base/blob/b83962ddd8d16a514a4f7d84c480e27c821f78fb/src/player/strategy.cpp)与[空间插值](https://github.com/helios-base/librcsc/blob/master/rcsc/formation/formation_dt.cpp) | 按局面选阵型，依据预估球位在多个示范站位间连续插值 | 可供战术板生成常规目标，不能单凭球位决定盯人或压迫 |
| RoboTeam Twente [启动与维持](https://github.com/RoboTeamTwente/roboteam/blob/d56259f1b26618976d395e013c4139a5ff0ad439/roboteam_ai/src/stp/Play.cpp)、[任务分配](https://github.com/RoboTeamTwente/roboteam/blob/d56259f1b26618976d395e013c4139a5ff0ad439/roboteam_ai/src/utilities/Dealer.cpp) | 分开判断开始和继续，按优先级和代价为角色选择执行者 | 复用分配思路，保留 GRF 原有换位限制 |
| B-Human [策略定义](https://github.com/bhuman/BHumanCodeRelease/blob/8ab2b6e5148edf13768c738d90f9d1da2049e897/Src/Tools/BehaviorControl/Strategy/Strategy.h) | 根据场上人数、比分、球在阈值一侧的持续时间切换战术状态，单列定位球方案 | 适合宏观计划，局部协作需要同时存在 |
| Open Football [槽位指令](https://github.com/ZOXEXIVO/open-football/blob/19ba5b4e11b27562664d71722bcf4218d853e3ce/src/core/src/club/team/tactics/instructions.rs)与[定位球配置](https://github.com/ZOXEXIVO/open-football/blob/19ba5b4e11b27562664d71722bcf4218d853e3ce/src/core/src/club/team/tactics/set_pieces.rs) | 将球队风格、个人偏好、盯防对象、主罚人和套路分开表达 | 此处只核对数据定义，未验证每个字段对比赛的影响 |
| OpenFoot Manager [战术模拟说明](https://github.com/openfootmanager/openfootmanager/blob/develop/docs/MATCH_SIMULATION.md) | 保留中性默认值，分别检查每个指令的作用环节 | GRF 需通过实际跑位和决策改变机会，不直接给比分或命中率加成 |

## 基于本地源码的类型审查

先读[Scala 类型设计与反例](tactics-type-design.md)。追踪一名球员如何获得常规位置、生成候选和选择首步动作，见 [HELIOS](helios-tactics-types.md)。追踪任务分配、角色切换以及俱乐部配置是否进入比赛，见[多人协作审查](coordination-tactics-types.md)。这些记录使用本地克隆对应的固定提交。

## 建议阅读顺序

1. **从教练语言开始。** 先看 CLang 怎样表达球权、区域、对象和动作，再看 Open Football 怎样把射门倾向、传球风险和具体盯人对象放进槽位指令。前者适合表达条件规则，后者适合编辑持续偏好。二者可以共存。
2. **再看多人选择。** RoboTeam Twente 先[筛选并评价可启动的方案](https://github.com/RoboTeamTwente/roboteam/blob/d56259f1b26618976d395e013c4139a5ff0ad439/roboteam_ai/src/stp/PlayDecider.cpp)，再分配角色。若照搬成全队同一时刻只能选择一个方案，可能妨碍弱侧保护与强侧进攻并存。建议只让争用同一球员或空间的任务互斥。
3. **区分常规位置和临时决策。** HELIOS 的插值回答球移动时队形怎么跟随。其[动作链搜索](https://github.com/helios-base/helios-base/blob/b83962ddd8d16a514a4f7d84c480e27c821f78fb/src/player/planner/action_chain_graph.cpp)还会展开候选动作并评价后续局面。前者可服务无球站位，后者可启发持球者比较多步推进路线。是否适合实时 GRF 需另测计算成本。
4. **最后看比赛计划。** B-Human 的转换条件可以表达何时换整体策略。OpenFoot Manager 的中性默认值提供回归思路。教练主动确认的版本变更与版本内已授权的条件变化，应在复盘时明确区分。

## 参考范围

机器人足球和十一人制经理游戏在人数、感知、动作成本和比赛规则上都有差异。可借鉴任务分配和条件表达方法，不能直接沿用跑动距离、时间或评分权重。公开可读也不代表可任意移植，若后续复用代码需按各仓库具体许可核对。
