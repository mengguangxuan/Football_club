# HELIOS 的阵型、角色与行动类型

2026-12-23 · 阅读本地 helios-base `b83962d` 和 librcsc `3ff0661` 的定义、配置、构造和使用点。以下为静态审查，未运行比赛。与[教练语言审查](clang-tactics-audit.md)衔接，关注球员实际用什么数据作决定。

## 一、同一个人有几个不同的身份

| 层次 | 源码中的表达 | 能表达与不能保证的关系 |
| --- | --- | --- |
| 球员与位置的对应 | [Strategy::exchangeRole](https://github.com/helios-base/helios-base/blob/b83962ddd8d16a514a4f7d84c480e27c821f78fb/src/player/strategy.cpp#L378) 交换两名球员的角色编号 | 球员号码保持不变。两个编号均是整数，传反了仍可能通过编译。存在交换方法也不表示比赛中会主动交换 |
| 阵型位置 | [Formation](https://github.com/helios-base/librcsc/blob/3ff06617767b451c9284313494b9d9c2d4a03f5b/rcsc/formation/formation.h#L69) 用三个长度为 11 的数组表示角色名、RoleType 和配对编号 | 数组长度固定，同一索引的三项是否一致由创建者维护。[配对写入](https://github.com/helios-base/librcsc/blob/3ff06617767b451c9284313494b9d9c2d4a03f5b/rcsc/formation/formation.cpp#L95) 检查自配对、越界和冲突。位置配对不代表临场换位许可 |
| 位置类别 | [RoleType](https://github.com/helios-base/librcsc/blob/3ff06617767b451c9284313494b9d9c2d4a03f5b/rcsc/formation/role_type.h#L49) 组合门将、后卫、中场、前锋等类别与左、中、右侧 | 可表达两名同线球员分居不同侧。类别和侧别无法唯一确定球员或行为 |
| 行为实现 | [创建角色](https://github.com/helios-base/helios-base/blob/b83962ddd8d16a514a4f7d84c480e27c821f78fb/src/player/strategy.cpp#L446) 先按球员号码查位置编号，再按当前阵型的角色名从工厂创建 SoccerRole | 角色名是字符串。[加载时](https://github.com/helios-base/helios-base/blob/b83962ddd8d16a514a4f7d84c480e27c821f78fb/src/player/strategy.cpp#L301) 检查工厂是否认识该名字，并检查各阵型的门将编号是否一致。名称存在不保证每种角色都有独立跑法 |

这四项不应合并成一个越来越长的位置枚举。对我们而言，球员身份由 AthleteId 保留，战术中两个中前卫各有稳定槽位，临时上抢只改变当前任务。替补继承槽位上的常规职责，原球员的个人例外需要重新判断。

## 二、一张战术板如何变成随球移动的阵型

1. [Strategy::updateSituation](https://github.com/helios-base/helios-base/blob/b83962ddd8d16a514a4f7d84c480e27c821f78fb/src/player/strategy.cpp#L493) 先处理比赛模式。活球时比较双方预计最早触球步数，相差至少两步才判进攻或防守，差距小则保留中性局面。这里的攻防判断有预测成分，不能把它当成一次已确认的球权转换。
2. [getFormation](https://github.com/helios-base/helios-base/blob/b83962ddd8d16a514a4f7d84c480e27c821f78fb/src/player/strategy.cpp#L714) 按局面选阵型。相同的球位可以在进攻、防守、常规和重启时得到不同目标。不同局面的先后关系由代码决定。
3. [FormationData::Data](https://github.com/helios-base/librcsc/blob/3ff06617767b451c9284313494b9d9c2d4a03f5b/rcsc/formation/formation_data.h#L58) 用一个球位配一组按位置编号排列的球员坐标。构造器预留 11 项容量，容器仍为可变长度。即使每张图都有 11 个点，若两个槽位的顺序颠倒，坐标仍可能落到错误的人身上。
4. [updatePosition](https://github.com/helios-base/helios-base/blob/b83962ddd8d16a514a4f7d84c480e27c821f78fb/src/player/strategy.cpp#L550) 在活球等情况下以最早可能触球时的预估球位为输入。[FormationDT](https://github.com/helios-base/librcsc/blob/3ff06617767b451c9284313494b9d9c2d4a03f5b/rcsc/formation/formation_dt.cpp#L71) 在球位样本构成的三角网中定位，再逐槽位插值。没有包含该点的三角形时尝试最近样本。随后还要修正越位。
5. [边后卫角色](https://github.com/helios-base/helios-base/blob/b83962ddd8d16a514a4f7d84c480e27c821f78fb/src/player/role_side_back.cpp#L108) 将常规移动委托给 [Bhv_BasicMove](https://github.com/helios-base/helios-base/blob/b83962ddd8d16a514a4f7d84c480e27c821f78fb/src/player/bhv_basic_move.cpp#L74)。球员可以先选择拦截，才考虑跑向阵型目标。示范坐标表达常规站位，不能据此推断实际位置或跑动动机。

### 迁移到 GRF 的关键约束

- 把一张示范图理解为“某个局面下，给定一个参照球位，各槽位的目标点”。图中按槽位标识关联，进入引擎再转换为固定顺序。它与带时间和实际球员身份的比赛回放用途不同。
- 插值前确认各张图共享同一参考系和同一批槽位。若同一球位下有两套意图，例如领先时稳住和落后时压上，先按计划选择样本组。把两套图混合插值会得到教练从未要求的折中站位。
- 对样本不足、球出样本范围、球员被罚下分别定义处理规则。样本不足可以回到 GRF 现有目标。空槽位不能自动交给其他球员，更不能恢复已被罚下的人。
- 同一空间量只让一层决定。若示范图已经规定横向站位，再套一遍全队宽度和向球收缩可能产生二次偏移。必须先定义示范点是绝对目标还是相对原阵型的偏移。

## 三、想做什么、预计会怎样和实际做了什么

[CooperativeAction](https://github.com/helios-base/helios-base/blob/b83962ddd8d16a514a4f7d84c480e27c821f78fb/src/player/planner/cooperative_action.h#L55) 定义持球、盘带、传球、射门、解围、移动和无动作等类别。基类共用执行者、目标球员、目标点、球速、步数等字段。[Pass 构造器](https://github.com/helios-base/helios-base/blob/b83962ddd8d16a514a4f7d84c480e27c821f78fb/src/player/planner/pass.cpp#L43) 同时接收传球者、接球者和接球点，说明“传给谁”和“球落在哪里”可以同时成立。基类本身允许携带对某一类别无意义的字段。

| 决策环节 | 实现 | 类型设计启示 |
| --- | --- | --- |
| 产生候选 | [SamplePlayer](https://github.com/helios-base/helios-base/blob/b83962ddd8d16a514a4f7d84c480e27c821f78fb/src/player/sample_player.cpp#L797) 将不同生成器与动作链长度过滤器组合，例如首步传球、后续射门 | 候选生成和偏好评分可独立变化。降低评分与禁止产生候选含义不同 |
| 预测后续 | [严格传球生成器](https://github.com/helios-base/helios-base/blob/b83962ddd8d16a514a4f7d84c480e27c821f78fb/src/player/planner/actgen_strict_check_pass.cpp#L80) 检查目标球员，再把传球与假定接球成功后的 PredictState 组成 [ActionStatePair](https://github.com/helios-base/helios-base/blob/b83962ddd8d16a514a4f7d84c480e27c821f78fb/src/player/planner/action_state_pair.h#L42) | 预测有明确假设。不能拿它记一次成功传球，或认定队友已接受跑动任务 |
| 比较方案 | [ActionChainGraph](https://github.com/helios-base/helios-base/blob/b83962ddd8d16a514a4f7d84c480e27c821f78fb/src/player/planner/action_chain_graph.cpp#L395) 展开候选，由评价器结合局面和路径评分 | 给出偏好时应能说明改变了哪些候选、哪个评分项，保留失败时的选择 |
| 执行动作 | [Bhv_PlannedAction](https://github.com/helios-base/helios-base/blob/b83962ddd8d16a514a4f7d84c480e27c821f78fb/src/player/planner/bhv_planned_action.cpp#L224) 按首个动作类别分派。此处分支没有单列 Clear，不能由枚举反推该路径支持全部动作 | 新增动作要核对生成、选择和执行三处。该观察不排除其他路径执行解围 |

**建议保留的界线**是教练意图、球员候选、预测结果和比赛事实。一次计划传给前锋的球可能被后卫截获。意图仍指向前锋，实际触球人是后卫，预测中的接球成功永远不应进入正式统计。多人如何分担任务见[协作类型审查](coordination-tactics-types.md)。
