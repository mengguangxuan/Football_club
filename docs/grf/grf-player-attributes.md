# 球员能力与 GRF 的 22 项 PlayerStat 对齐

**设计稿，尚未实施。** 项目基线 `605e89e`，对照本机 [Google Research Football 源码][root] `3d9e754`。下文分别标明源码行为、建议方案和需要实测的效果。

**建议直接用 GRF 的 22 项基础能力替换现有六维 `AthleteAttributes`。** 球员档案、训练、比赛报名快照和 C++ 引擎共用这 22 个名称和含义。生涯保存当期基础能力，GRF 在比赛中自行考虑疲劳、难度和动作环境。一个球员换到另一个位置，能力跟人走。

| 先决定的问题 | 建议 |
| --- | --- |
| 对齐到哪一层 | 对齐 `PlayerData::GetStat` 返回的基础值。每项采用 GRF 内置球员生成范围 0.01–1.00，前端可显示为 1–100 |
| 新增多少模型 | 直接调整现有 `AthleteAttributes`，C++ 复用 `PlayerStat`、`PlayerProperties` 和 `PlayerData`。不再持久化六维汇总、单独门将总值或第二份比赛能力 |
| 有些字段没用怎么办 | 22 项全部保留。本版 19 项能追到比赛计算，另 3 项只找到定义与赋值。先完成传输和验证，补充行为另做实验 |
| 首轮做到哪里 | 新开局可生成完整能力，指定球员上场后 C++ 读到其本人数据，无换人中场恢复后不漂移。换人与调位通过专门验证后再切换正式比赛 |

## 1. 能力、状态与比赛表现分开

一个例子可以检验设计。某前锋的 `technical_shot` 为 0.82，球员卡显示 82。当前项目将两队难度均设为 0.7。如果原生剩余体能系数为 1.0，按 [Player::GetStat][effective] 算出的射门有效值是 **0.6478**。剩余体能系数降到 0.8 时，有效值变成 **0.608932**。两种情况下，生涯属性仍为 0.82。若本场射门 4 次、进球 1 次，这两个次数进入单场统计。

```text
Athlete.attributes.technical_shot   0.82     生涯保存，可通过训练或成长改变
            ↓ 报名时冻结
PlayerData::GetStat(technical_shot) 0.82     C++ 基础能力
            ↓ 受难度和当时疲劳影响
Player::GetStat(technical_shot)     0.6478   参与本次动作计算
            ↓ 实际执行及裁判结果
Player 本场统计                       4 射 1 球  供复盘和赛季汇总
```

`PlayerStat` 在这份源码里表示能力。与[单场统计方案](../statistics/grf-cpp-statistics.md)衔接时，按后续讨论的方案 A，让场上 `Player` 持有本人的比赛累计量。其引用的 `PlayerData` 提供基础能力。球队和比赛各自维护仅属于该层的结果。换人需要保留下场球员的统计，不能复用同一槽位的计数。

继续保留 [AthleteProfile](../../backend/src/main/scala/services/athlete/objects/athlete/AthleteProfile.scala) 的惯用脚、位置适应性和内切、套边等倾向。[AthleteCondition](../../backend/src/main/scala/services/athlete/objects/athlete/AthleteCondition.scala) 仍保存当前体能和伤停。耐力表示消耗速度，体能表示当下状态。球员偏好、教练指令、身高与士气均不塞进 22 项。首轮维持现有体能结算，暂不把生涯体能额外乘进所有能力。

## 2. 逐项核对 GRF 实际读取位置

字段顺序来自 [utils.hpp 的 PlayerStat][enum]，名称与 [PlayerStatFromString][names] 逐个核对。序号只便于阅读，跨语言按键名传输。`player_stat_max` 是数组长度哨兵，不是第 23 项。身体 7 项、技术 9 项、精神 6 项。

| 序号 | C++ 枚举与 JSON 键 | 球员卡名称 | 当前版本能确认的用途 |
| ---: | --- | --- | --- |
| 1 | `physical_balance` | 平衡 | [身体碰撞][contact]中影响双方受力和摔倒倾向 |
| 2 | `physical_reaction` | 反应 | [反应延迟][react]、[处理来球][touch]、[扑挡后能否抱住球][retain] |
| 3 | `physical_acceleration` | 加速度 | [加速上限][accel]和动作难度 |
| 4 | `physical_velocity` | 速度 | [最高速度][maxv]使用缓存的基础值，不能只改属性数组 |
| 5 | `physical_stamina` | 耐力 | [按移动距离扣减体能][stam]，值越高，同距离的消耗越小 |
| 6 | `physical_agility` | 敏捷 | [急停、变向][agile]及动作难度 |
| 7 | `physical_shotpower` | 射门力量 | [射门力量上限][power]，与来球动量、动画共同作用 |
| 8 | `technical_standingtackle` | 站立抢断 | [身体碰撞][contact]中，干扰动作待触球时的对抗偏移 |
| 9 | `technical_slidingtackle` | 滑铲 | [身体碰撞][contact]中，滑铲待触球时的对抗偏移 |
| 10 | `technical_ballcontrol` | 控球 | [处理来球][touch]时减小距离、高度、球速带来的惩罚 |
| 11 | `technical_dribble` | 盘带 | [持球触球向量][dribble]与移动中的动作处理 |
| 12 | `technical_shortpass` | 短传 | [出球难度][pass]。GRF 的 ShortPass 和 LongPass 都使用这一项 |
| 13 | `technical_highpass` | 高球传球 | [出球难度][pass]。供 HighPass 使用，不等同于所有长传 |
| 14 | `technical_header` | 头球 | **未找到**比赛计算读取。头部触球本身仍可发生 |
| 15 | `technical_shot` | 射门 | [射门落点偏差][shoot]及 AI 瞄准噪声 |
| 16 | `technical_volley` | 凌空射门 | [人与球相对运动造成的射门难度][volley]，源码没有只限空中来球 |
| 17 | `mental_calmness` | 镇定 | [持球处理][calm]中对身边对手干扰的敏感程度 |
| 18 | `mental_workrate` | 工作投入 | [短时跑动负荷][work]下 AI 对目标速度的限制 |
| 19 | `mental_resilience` | 韧性 | **未找到**比赛计算读取，不推断其影响落后时的心态 |
| 20 | `mental_defensivepositioning` | 防守站位 | [门将判断球是否奔向球门][keeper]。未发现通用后卫站位读取 |
| 21 | `mental_offensivepositioning` | 进攻站位 | **未找到**比赛计算读取，不推断其影响跑位选择 |
| 22 | `mental_vision` | 视野 | [门将来球判断][keeper]。未发现通用中场传球视野读取 |

**对门将的影响最大。** 原生枚举没有 `goalkeeping`。用反应、防守站位、视野等原生值参与现有门将逻辑。门将页面可以优先展示这些值和实际扑救统计，不编造“门将 80 = 反应、视野、站位均 80”的关系。若在固定射门样例中证实原生模型区分度不足，再单独讨论接球、出击等专项机制。

这里的“读取”是静态代码证据，不能据此断言所有项目对胜率都有显著影响。特别是 `technical_header`、`mental_resilience` 和 `mental_offensivepositioning`，首轮允许保存、读取和展示，界面注明当前模拟未使用，避免推荐以提升 GRF 表现为目的的专项训练。

## 3. 存哪一层数值

### 3.1 保留一份当期基础值

上游 [PlayerData 构造函数][gen] 为内置球员读取 `baseStat`、年龄和 22 项模板系数，逐项调用 [CalculateStat][calc]，再写入 `PlayerProperties`。对通常的有限输入，按 [curve][curve] 和 [NormalizedClamp][clamp] 可整理为以下计算。

```text
t = min(abs(age - 27) / 13, 1)
年龄系数 = (1 + cos(π × t / 2)) / 2
基础能力 = clamp(模板系数 × 2 × baseStat × 年龄系数 × 1.2, 0.01, 1)
```

这用于解释内置样本和生成初值。**经理存档直接保存上式的结果。** 无需为每人再保存内部 XML 或强制设定 `baseStat`。输入已经是当期能力时，导入、开赛、换人、续跑都不再调用 `CalculateStat`。今后训练或年龄变化由生涯系统在明确的时间点修改数值，并产生新快照。当前开局没有出生日期的球员无需猜年龄。

### 3.2 赛中有效值交给 GRF

- 普通读取路径为 `基础能力 × (0.3 + 0.7 × 球队 AI 难度) × (0.7 + 0.3 × fatigueFactorInv)`。项目的 [grf_match.py](../../backend/tools/grf_match.py#L18) 设置双方均为 0.7。首轮保留这个基线。难度还影响反应和逼抢，不通过反向放大属性来抵消。
- [最高速度][maxv] 为 `sprintVelocity × (0.9 + 0.1 × 缓存速度)`。底层另有一个读取 `physical_velocity` 的局部量，但应以实际参与运算的最高速度路径做测试。[耐力][effective] 则直接取基础值参与体能消耗。禁止在 Scala 端统一预乘难度或疲劳。
- [SetMatchPhase][phase] 会为双方恢复体能。现有 [MatchFitness](https://github.com/mengguangxuan/Football_club/blob/605e89e20ae484e2a8f98565ecf562aa2a6f1ea0/backend/src/main/scala/services/matches/utils/MatchFitness.scala) 另按首发与替补扣减生涯体能。若未来要将开赛体能传入 GRF，应独立确定设置时点及中场恢复规则，并测试不重复扣减。

### 3.3 契约与样例

沿用 [AthleteAttributes.scala](../../backend/src/main/scala/services/athlete/objects/athlete/AthleteAttributes.scala) 的单个 `final case class`。建议 Scala 字段使用 `physicalVelocity`、`technicalShortPass` 等驼峰名称，伴生对象把 22 个原生键明确映射到这些字段。通用驼峰转换会把 `technicalShortPass` 编成错误的 `technical_short_pass`。前端 [squad.ts](https://github.com/mengguangxuan/Football_club/blob/605e89e20ae484e2a8f98565ecf562aa2a6f1ea0/frontend/src/apis/squad/objects/squad.ts#L5) 保留相同的 22 个必填数字键，分组和中文标签仅用于显示。

建议 Scala 使用 `Float`，与 [GRF real][real] 一致。所有输入必须是有限数，区间为 `[0.01, 1.0]`，存档和传输保留小数，界面显示时才乘 100 取整。原生 [PlayerProperties::Set][properties] 经 [real_to_str][precision] 格式化到六位小数，回读用绝对误差不超过 `1e-6` 验证。以下为一名假想前锋的完整 `attributes` 对象，版本号 `grf-player-stat-v1` 放在开局与比赛输入的外层。

```json
{
  "physical_balance": 0.71,
  "physical_reaction": 0.79,
  "physical_acceleration": 0.86,
  "physical_velocity": 0.90,
  "physical_stamina": 0.73,
  "physical_agility": 0.83,
  "physical_shotpower": 0.87,
  "technical_standingtackle": 0.32,
  "technical_slidingtackle": 0.24,
  "technical_ballcontrol": 0.84,
  "technical_dribble": 0.81,
  "technical_shortpass": 0.76,
  "technical_highpass": 0.61,
  "technical_header": 0.68,
  "technical_shot": 0.82,
  "technical_volley": 0.75,
  "mental_calmness": 0.80,
  "mental_workrate": 0.69,
  "mental_resilience": 0.70,
  "mental_defensivepositioning": 0.44,
  "mental_offensivepositioning": 0.87,
  "mental_vision": 0.72
}
```

入口严格核对完整键集，拒绝缺项、多项、重复键、字符串、布尔值、非有限数和越界值。重复键需在原始 JSON 解析时检测，转成字典后可能已丢失。不要对缺失字段自动补满值，`PlayerProperties` 默认将数组全部初始化为 1.0。上游 `PlayerStatFromString` 遇未知键会进入致命错误路径，还会识别哨兵。绑定层先验证白名单和索引范围，再进入原生赋值。

## 4. 能力怎样进入比赛

### 4.1 谁提供能力，谁消费能力

```text
Scala 读取本场报名快照，按有效阵容生成双方各 11 个槽位
  └─ 每个槽位包含 person、位置、角色和完整 attributes
       └─ Python 只转交给 ScenarioConfig 新增的双方能力设置接口
            └─ GameEnv::reset → MatchData → TeamData → PlayerData
                 └─ Team::InitPlayers → Player::Activate → 动作、AI 和体能
```

| 位置 | 现状与建议改动 |
| --- | --- |
| [StartMatchMessage](../../backend/src/main/scala/services/matches/api/StartMatchMessage.scala#L36) | 已把报名球员保存在 `DetailedMatch.participants`。复用它作为本场能力来源，包括替补。后续训练或转会不能改写本场数据 |
| [GrfMatchEngine](https://github.com/mengguangxuan/Football_club/blob/605e89e20ae484e2a8f98565ecf562aa2a6f1ea0/backend/src/main/scala/services/matches/utils/GrfMatchEngine.scala#L55) | 当前只传初始坐标和角色。复用 `slotId → AthleteId`，再从报名快照按 ID 查能力。按初始阵型槽位顺序构造请求，不按报名向量顺序拼接。用本场唯一的 `person` 关联引擎结果，避免向 GRF 发送生涯隐私字段 |
| [grf_match.py](../../backend/tools/grf_match.py#L18)、[ai.cpp][binding] | 保留 `AddPlayer`。完成双方场景名单后调用拟新增的 `settings.set_player_attributes(left, right)`，一次传两队。Python 不推导能力、不计算评分 |
| [ScenarioConfig][config] | 增加按左右队和槽位排列的基础值。C++ 边界一次性把精确键名转为 `PlayerStat` 索引，使用 `std::array<float, player_stat_max>` 表示完整一行。先校验两队全部数据再启用，禁止只覆盖一部分球员。原版独立场景可以不提供新参数，经理新协议必须完整 |
| [GameEnv::reset][reset]、[MatchData][matchdata] | `setConfig` 之后才创建 `MatchData`。在其构造函数体内，两个 `TeamData` 就绪后按 0、1 队号应用配置。此时尚未 [InitPlayers][init]，原生球员和动画第一次读取时即可拿到正确值 |
| [TeamData][teamdata]、[PlayerData][properties] | 当前固定构造 11 个内置球员。首版保留构造和外观初始化，覆盖全部 22 项，再执行 [UpdateValues][cache]。身高暂由原生槽位提供，会影响动画，需在对比测试中保持同槽位。后续再按球员传身体资料 |
| [构建脚本](../../backend/tools/build_grf_linux.sh) | 通过项目维护的补丁修改导出树，例如 `backend/tools/grf_player_attributes.patch`，与现有统计补丁按固定顺序应用。用独立 WSL 目录验证干净构建，不能只修改被忽略的 `backend/football` 工作树 |

核心改动可以很小。以下为新增方法示意，调用前已验证整批输入，`stats` 是现有 `PlayerProperties`。复用内部缓存更新方法，避免出现面板数值已变但最高速度不变的情况。

```cpp
using AttributeRow = std::array<float, player_stat_max>;

void PlayerData::ApplyAttributes(const AttributeRow& values) {
    for (int i = 0; i < player_stat_max; ++i) {
        stats.Set(static_cast<PlayerStat>(i), values[i]);
    }
    UpdateValues();
}
```

在绑定层准备一份原生键与枚举的对应表，编译期检查长度，测试检查键名唯一、索引全覆盖。向 Python 暴露一次只读诊断，按队号和槽位返回 `PlayerData::GetStat` 的实值及速度缓存。测试用 22 个不同小数打乱 JSON 键序，再逐项核对。不要让字符串查找进入每个物理步。

### 4.2 中场续跑、调位和替补

**当前快照不能单独还原球员能力。** [Player::ProcessState][pstate] 与 [PlayerBase::ProcessStateBase][pbase] 保存牌、体能、位置历史等动态信息，[MatchData::ProcessState][matchdata] 保存比分和控球倾向。目前这几处没有序列化 `PlayerProperties`。在新进程中只执行 `set_state` 可能继续使用新场景的默认能力。

1. **开场。** 使用 0 分钟修正后的生效首发，将比赛键、构建版本、能力版本、双方槽位与本场编号映射随续跑记录保存。完整能力复用报名快照。两队都按逻辑队号绑定，[先处理的一队][init]可能是客队。
2. **恢复。** 先用快照产生时的名单与能力重建场景，再调用 `set_state`。恢复前核对构建与版本，恢复后核对步号、比分、名单和基础值。首版新增配置仅用于构造，不将整组新字段写入原有二进制布局。[原生恢复][restore]会比较场景常量，禁止用新阵容直接改写上半场快照。
3. **仅调位。** 同一个人换位置，要保留他的体能、牌和统计，并更新站位与职责。不能交换两份基础能力后让其他状态留在原槽。[LineupRules](../../backend/src/main/scala/services/matches/utils/LineupRules.scala#L30) 目前限制 GRF 比赛中更换战术，这份方案不解除该限制。
4. **替补。** 在第二段第一步之前，保留下场者的个人统计，使用替补本人的基础能力、身份和独立动态状态。原生 [Activate][activate] 会创建动作与控制器，不能只改能力后沿用前任的持牌、疲劳和待执行动作。换人后的 `Player`、统计归属与经理名单必须同时切换。
5. **实现边界。** 原生 [TeamData][teamdata] 只创建 11 份数据再按场景人数调整容器大小。[Team::InitPlayers][roster] 只激活首发数量的球员，且现有快照路径会访问 `humanoid`。不能简单把替补追加成第 12 个场上槽位。首轮只在隔离测试中验证无换人续跑，保留现有正式比赛入口，直到真实换人验证通过再切换。

## 5. 新开局和六维旧数据

### 5.1 开局能力从哪里来

当前[英超开局生成器](../../backend/tools/build_premier_league_opening.py)从个人能力快照导入 22 项数值。数据来源、样本权重和缺失处理见[个人初始能力](../overview/initial-player-ratings.md)。

- **接入测试**保留固定能力样例，验证从创建生涯到比赛读回的完整路径。
- **正式新开局**按球员 ID 关联，未匹配到赛季表现时保留资料来源等级。
- **旧档**不批量重写，不在比赛查询时猜测缺项。使用新开局 ID，例如在原 ID 后追加 `-grf22-v1`。[OpeningTable](../../backend/src/main/scala/services/career/tables/OpeningTable/OpeningTable.scala#L11) 对同 ID 插入会忽略，需确认实际读到的是新版本。旧六维 JSON 通过外层版本或完整旧键集识别，在进入新解码器前返回明确提示。原库保留，先在独立测试库验证。

### 5.2 现有调用点如何改

| 调用点 | 改造建议 |
| --- | --- |
| [WorldRules.setup](https://github.com/mengguangxuan/Football_club/blob/958debb5e3c5ca7d2181d8ff853ce4941a1df784/backend/src/main/scala/services/career/utils/WorldRules.scala#L26)、[OpeningRules](../../backend/src/main/scala/services/career/utils/OpeningRules.scala#L27) | 能力按 0.01–1.00 校验，体能和位置适应性继续 0–100。开局导入和手动创建共用同一校验 |
| [简略赛果](../../backend/src/main/scala/services/matches/api/ResolveMatchSummaryMessage.scala#L37) | 仍按旧模型的 0–100 尺度计算。首版建议用 `(100 × technical_shot + 100 × technical_shortpass + fitness) / 3` 替代旧进攻值。检查联赛场均进球和强弱差，概率常量单独校准 |
| [更衣室竞争](../../backend/src/main/scala/services/dressingroom/utils/RelationshipRules.scala#L107) | 原先使用传球、终结、站位的整数均值。建议暂用短传、射门、进攻站位的均值乘 100 后取整，保留原来相差 8 分的尺度。进攻站位在此只属于经理系统评估，不能据此声称 GRF 已使用它 |
| [训练结算](../../backend/src/main/scala/services/training/utils/TrainingRules.scala#L54) | 当前主要修改体能。首版不自动增加能力。未来专项训练只改变明确的目标字段，使用小数增量和上限，比赛中已冻结的参赛资料保持原值 |
| [前端球员类型](https://github.com/mengguangxuan/Football_club/blob/605e89e20ae484e2a8f98565ecf562aa2a6f1ea0/frontend/src/apis/squad/objects/squad.ts#L5)、[SmokeData](../../backend/src/test/scala/services/system/SmokeData.scala#L23) | 更新六维字面量、类型、测试构造与 `copy(passing = ...)`。球员卡依身体、技术、精神分组，显示基础值。旧球探摘要仅在有实际调用需求时临时计算 |

这些汇总公式是保持外围业务可用的过渡建议，均不传回 GRF。球队战术继续由 `Tactic` 提供。比如球员短传能力控制执行质量，教练短传指令影响决策偏好，不能通过临时提高 `technical_shortpass` 实现短传战术。

## 6. 实施顺序和验收

| 阶段 | 最小验证 | 通过条件 |
| --- | --- | --- |
| 1　字段契约 | 从当前上游枚举提取键集，比对开局、Scala 编解码、TypeScript 和 C++ 绑定 | 恰好 22 个互异字段，哨兵不进入数据。0.01、1.0 通过，缺项、非法数值、旧六维误传被拒绝 |
| 2　原生写入 | 用单人 22 项互异数据验证 `ApplyAttributes`，再测两队共 22 人 | 逐项读回在误差内。速度 0.40 和 0.90 对应最高速度倍率 0.94 和 0.99。两队处理次序反转也不串人 |
| 3　行为验证 | 固定动作环境，每次只改一项 | 同距离下耐力 0.90 与 0.40 的疲劳增量之比约为 1.1/1.6，排除体能截断。固定射门动作与随机输入，核对射门偏差因子。再用多组配对场景验证效果，不凭单场比分判断 |
| 4　中场与身份 | 同进程连续推进、新进程恢复、同队调位、替补接管、红牌、0 分钟修正 | 同一人基础能力不漂移，新人不继承前任的牌、统计或体能。列表顺序打乱后仍按人正确绑定。旧版本失败不破坏原快照 |
| 5　业务回归 | 用新开局副本跑单元、集成、[GRF 比赛](../../backend/src/test/scala/services/system/GrfMatchSmoke.scala)、简略赛果、更衣室及前端构建 | 球员卡、报名快照和 C++ 基础值一致。关闭统计或回放后能力仍生效。正式切换前保留原引擎目录和原数据库 |

**第一项可交付成果**是一份对照记录。同一槽位放入两名射门能力不同的前锋，固定其他 21 项、难度、体能、身高与动作条件。记录生涯值、报名值、原生基础值、有效值和射门偏差因子。再把其中一人放到另一个槽位，检查能力是否随人移动。这能区分输入映射错误、原生缓存错误和随机比赛波动。

## 附录　按原生 11 份模板复算的接入样例

按 [TeamData 内置槽位][positions]和[球员构造顺序][teamdata]，将 11 份配置分为四组。门将用 398，后卫用 11、254、320、103，中场用 188、74、332，前场用 290、391、264。最后一组覆盖 LM、CF、RM，是为了对应项目开局的四类位置而作的分组。先用每个模板内置的年龄和 `baseStat` 逐项计算、截断，再在组内取算术平均，表内保留三位小数。

本次根据源码复算了 11 × 22 = 242 个值，约在 0.207–1.000 之间，其中 39 个达到上限。**这组样例适合核对数据接口，直接作为正式联赛平衡参数会让多项能力缺乏成长空间。** 下列数值没有经过新引擎实战校准，也不代表真实球员测评。

| 字段 | 门将 | 后卫 | 中场 | 前场 |
| --- | ---: | ---: | ---: | ---: |
| `physical_balance` | 0.941 | 0.902 | 0.803 | 0.631 |
| `physical_reaction` | 1.000 | 0.857 | 0.813 | 0.796 |
| `physical_acceleration` | 0.796 | 0.734 | 0.814 | 0.997 |
| `physical_velocity` | 0.652 | 0.734 | 0.814 | 0.997 |
| `physical_stamina` | 0.796 | 0.686 | 0.736 | 0.796 |
| `physical_agility` | 0.941 | 0.703 | 0.863 | 1.000 |
| `physical_shotpower` | 0.941 | 0.839 | 0.940 | 1.000 |
| `technical_standingtackle` | 0.362 | 0.901 | 0.647 | 0.300 |
| `technical_slidingtackle` | 0.362 | 0.887 | 0.578 | 0.218 |
| `technical_ballcontrol` | 0.507 | 0.684 | 0.814 | 0.878 |
| `technical_dribble` | 0.362 | 0.525 | 0.786 | 1.000 |
| `technical_shortpass` | 0.941 | 0.799 | 0.960 | 0.960 |
| `technical_highpass` | 1.000 | 0.775 | 0.882 | 0.878 |
| `technical_header` | 0.362 | 0.742 | 0.658 | 0.631 |
| `technical_shot` | 0.507 | 0.490 | 0.786 | 1.000 |
| `technical_volley` | 0.362 | 0.351 | 0.583 | 0.713 |
| `mental_calmness` | 0.796 | 0.686 | 0.736 | 0.796 |
| `mental_workrate` | 0.796 | 0.686 | 0.736 | 0.796 |
| `mental_resilience` | 0.796 | 0.686 | 0.736 | 0.796 |
| `mental_defensivepositioning` | 1.000 | 0.899 | 0.657 | 0.424 |
| `mental_offensivepositioning` | 0.217 | 0.490 | 0.786 | 1.000 |
| `mental_vision` | 0.796 | 0.782 | 0.735 | 0.713 |

复核时从 `data/playerdata.cpp` 的各 `case` 取 `profileString`、`baseStat` 和 `age`，与 `utils.hpp` 的枚举检查键集。最终接入测试还应导出未覆盖前的 `PlayerData::GetStat` 实值逐人对比，确认原生浮点舍入和模板顺序。

[root]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/utils.hpp#L38-L62
[effective]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/player/player.cpp#L448-L457
[enum]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/utils.hpp#L38-L62
[names]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/data/playerdata.cpp#L26-L53
[contact]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/match.cpp#L1279-L1302
[react]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/player/controller/icontroller.cpp#L30-L33
[touch]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/player/humanoid/humanoid_utils.cpp#L193-L217
[retain]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/player/humanoid/humanoid.cpp#L563-L584
[accel]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/player/humanoid/humanoidbase.cpp#L2136-L2148
[maxv]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/player/playerbase.cpp#L128-L136
[stam]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/player/player.cpp#L322-L331
[agile]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/player/humanoid/humanoidbase.cpp#L1861-L1898
[power]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/player/humanoid/humanoid_utils.cpp#L431-L443
[dribble]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/player/humanoid/humanoid_utils.cpp#L312-L331
[pass]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/player/humanoid/humanoid.cpp#L2256-L2273
[shoot]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/player/humanoid/humanoid_utils.cpp#L497-L507
[volley]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/player/humanoid/humanoid_utils.cpp#L454-L466
[calm]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/player/humanoid/humanoid_utils.cpp#L272-L275
[work]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/player/controller/elizacontroller.cpp#L573-L582
[keeper]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/player/controller/strategies/offtheball/goalie_default.cpp#L247-L296
[gen]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/data/playerdata.cpp#L489-L507
[calc]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/utils.cpp#L124-L140
[curve]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/base/math/bluntmath.hpp#L85-L88
[clamp]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/base/math/bluntmath.cpp#L36-L41
[phase]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/match.cpp#L488-L492
[real]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/base/math/bluntmath.hpp#L30
[properties]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/data/playerdata.hpp#L30-L70
[precision]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/base/utils.cpp#L225-L231
[binding]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/ai.cpp#L170-L214
[config]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/main.hpp#L103-L168
[reset]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/game_env.cpp#L365-L396
[matchdata]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/data/matchdata.cpp#L23-L51
[init]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/match.cpp#L115-L128
[teamdata]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/data/teamdata.cpp#L276-L289
[cache]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/data/playerdata.cpp#L542-L545
[pstate]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/player/player.cpp#L459-L480
[pbase]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/player/playerbase.cpp#L155-L167
[restore]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/main.cpp#L216-L235
[activate]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/player/player.cpp#L90-L113
[roster]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/team.cpp#L76-L115
[positions]: https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/data/teamdata.cpp#L78-L89
