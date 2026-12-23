# Scala 战术类型设计审查

2026-12-23 · 现有实现以主项目 `a046bfd`、GRF `d7f42c3` 为准。本文是静态审查与设计建议。示意类型尚未加入服务、协议或存档。

## 最容易混淆的五个问题

| 问题 | 应由谁回答 | 混在一起会丢失什么语义 |
| --- | --- | --- |
| 这是哪个位置？ | 某版战术中的稳定槽位 | 两个中前卫都叫 CM，无法单独给其中一人下指令 |
| 谁在这个位置？ | 本场当时生效的阵容分配 | 换人后留在槽位的要求和只给原球员的要求会一起转移 |
| 谁适合做什么？ | 球员能力、位置适应性和职责要求的比较 | 适合上抢的球员会被误认为已获授权上抢 |
| 此刻谁负责什么？ | 球队根据局面分配的任务 | 临时补防会变成永久换位，或让两名球员同时以为对方负责 |
| 实际发生了什么？ | 带比赛时钟的动作与结果记录 | 计划中的接球者会被当成真正触球者，实际跑位会被误读为教练命令 |

依据课程第 14、19、24 条及[项目约定](../../AGENTS.md)，先确认关系的定义域、值域与生效时间。必须同时存在的事实用组合表达，互斥的可能性用封闭分支表达。身份可以持续新增，动作类别则要让编译器能检查分支遗漏。不要把每一种组合出来的打法都命名成新类型。

## 保留现有关系，先找表达缺口

| 已有实现 | 已经保证的内容 | 仍靠约定或尚未表达 |
| --- | --- | --- |
| [Tactic](../../backend/src/main/scala/services/matches/objects/tactics/Tactic.scala) 与 [FormationSlot](../../backend/src/main/scala/services/matches/objects/tactics/FormationSlot.scala) | 战术有 ID、版本、阵型和球队输入。槽位有 ID、位置类别和基准点 | 槽位 ID 是字符串。[TacticRules](../../backend/src/main/scala/services/matches/utils/TacticRules.scala) 校验唯一性和跨版本顺序，不能由字符串判断它属于哪套战术 |
| [LineupAssignment](../../backend/src/main/scala/services/matches/objects/matchplay/lineup/LineupAssignment.scala) 与 [MatchPlan](../../backend/src/main/scala/services/matches/objects/matchplay/lineup/MatchPlan.scala) | 一场比赛将人员和确定版本的方案关联 | 槽位、人员及暂时任务的存续期不同。换人、被罚下、切换战术要分别处理 |
| [TeamInstructions](../../backend/src/main/scala/services/matches/objects/tactics/TeamInstructions.scala) | 16 项有名称的球队输入，按范围校验 | 数值不携带选人范围、触发时机、先后关系或执行结果。不能仅靠新增几个 Double 表达配合 |
| [GrfRequest.Role](../../backend/src/main/scala/services/matches/utils/grf/protocol/GrfRequest.scala) | 枚举覆盖当前协议的十种位置代码 | [转换器](../../backend/src/main/scala/services/matches/utils/grf/GrfRequestBuilder.scala#L43) 根据位置和 Y 坐标区分左右。右后卫内收后仍可承担右路防守，不能用瞬时坐标重建身份 |
| [MatchFrame](../../backend/src/main/scala/services/matches/objects/matchplay/field/MatchFrame.scala) | 记录时刻、球和实际球员位置 | 可以推导间距，无法确定谁收到补位任务、谁打算传球、跑动为何取消 |

## 建议的最小表达方式

### 1. 先分清身份与引用

建议用独立的槽位标识类型替代散落的字符串。在同一版战术内部只引用槽位，跨方案引用须能找到球队和战术版本，避免两支球队都叫 s1 的槽位被误认。针对具体对手的例外可留在本场计划，避免可复用战术依赖下一场对手的报名名单。

以下是局部 Scala 3 设计草图，只展示互斥关系。正式实现时应分别建文件和伴生编解码，复用已有 AthleteId 和 PitchPoint。

```scala
final case class SlotId(value: String)

enum Assignee:
  case Occupant(slot: SlotId)
  case Individual(player: AthleteId)

enum OpponentTarget:
  case Individual(player: AthleteId)
  case Occupant(slot: SlotId)

enum PassingIntent:
  case ToFeet(receiver: Assignee)
  case Lead(receiver: Assignee, destination: PitchPoint)
  case IntoSpace(destination: PitchPoint)
```

这三个传球分支分别表达传到脚下、让指定队友跑向落点、传向空当而不指定接球者。第二种同时需要人和点。用两个可空字段会额外允许“人和点都没有”，也说不清为什么缺失。Assignee 和 OpponentTarget 虽然外形相似，传球接口不应接受一个盯防目标。球员是否确属本队仍需依据当时名单校验。

草图中的传球目标是战术意图，执行前还要把槽位解析为当前在场者，把相对空间解析为同一坐标系下的点。若要表达整片接应区域，应先建模区域和选点规则。不能用区域中心冒充唯一落点。

### 2. 分清条件、选择、约束和偏好

| 语义 | 输入与输出 | 典型反例 |
| --- | --- | --- |
| 条件 | 同一时刻的局面及必要历史 → 是否适用 | 门将持球不能证明刚接到队友回传 |
| 选择 | 合格人选、排序依据、名额 → 选中者或缺员 | 离球最近的人可能已背负必须完成的盯防 |
| 约束 | 同一轮拟议任务及预估覆盖 → 可接受或违反的要求 | 两人分别离开都合法，同时离开却使身后不足两人 |
| 偏好 | 可行行动与局面 → 排序依据 | 优先纵传不能排除安全回传，禁止冒险则要明确哪些行为不可行 |

“禁止后腰前插”和“要求后腰留在保护区”也不等价。前者排除一类动作，后者规定持续维持的空间关系。把二者都编码为前插频率 0，会丢失后腰被拉到边线时应否回收的信息。

### 3. 让多人共用同一个决定

- 一次具体的传接配合共享发起人、接应人和预计落点。两项任务可以并行，出球和实际接球有时间顺序。明确前置、并行、互斥及交接，避免用数组下标表示它们。
- 每轮先读同一份当前职责，生成候选并联合检查，确认后统一切换。指定者离场时，绑定个人的任务按约定取消或重选，绑定槽位的常规职责可由新占用者继承。空槽位没有执行者。
- 临场改变战术版本、规则已生效、任务已指派、动作已发生是不同事实。持续任务只为续跑所需时放入快照。复盘必须解释且无法从事件推导的指派与取消原因，才作为带时钟的历史事实记录。

## 哪一层应该拒绝错误

| 检查层次 | 必须覆盖的反例 |
| --- | --- |
| 类型与编解码 | 接球对象误用对手目标，指定跑动传球缺少落点，未知分支被自动当成默认行为 |
| 保存战术 | 引用不存在的槽位、循环依赖、同一条件下对同一人既必须又禁止执行相同行动 |
| 比赛报名与临场变更 | 选中未报名者、已离场者或空槽位。对方切换方案后原盯防引用可能失效 |
| 球队决策 | 两个任务争用同一名球员，必要保护人数不足，多条规则同时满足却未规定优先次序 |
| 引擎传递与复盘 | 单改职责没有传入引擎，重载后重复启动任务，未成功的传球在报告中变成完成 |

尤其要注意 [GrfRequestBuilder.change](../../backend/src/main/scala/services/matches/utils/grf/GrfRequestBuilder.scala#L67) 目前比较阵型、球队输入和人员映射。若将来把职责放到三者以外，沿用此判断会漏掉仅改职责的调整。开场、临场差量、引擎回执和快照必须成套验证。仅版本号改变、实际执行内容不变则应保留版本历史，避免无意义重置。

## 用互不依赖的要求检验类型边界

以下是纸面推演，后三列用于审查未来的类型签名和规则。上方草图只实现了其中的身份及部分传球表达。

| 要求 | 合法组合 | 类型应排除 | 比赛中才能确定 |
| --- | --- | --- | --- |
| 回传逼抢 | 回传事件 + 最近一名合格者 + 施压持球人 | 把一次持续的控球状态当作回传事件 | 哪位球员能及时到达且不破坏保护要求 |
| 弱侧转移 | 指定队友与提前量落点，或只指定空当 | 用对方盯防对象充当本方接球者 | 传球线路是否仍然可用 |
| 区域交接 | 原盯人者 + 接替者 + 同一名对手 + 确认条件 | 用区域坐标替代需要确认的接替者 | 接替者是否到位，两个人选是否实际指向同一人 |
| 反抢时留守 | 保护区 + 至少两人 + 对整批任务检查 | 用偏好权重表示必须满足的最低人数 | 合并各人的离位决定后是否仍满足下限 |
| 角球二点保护 | 角球事件 + 动态保护区 + 最少一人 + 解除条件 | 用预计落点代替开球已发生的证据 | 球被解围时是否应交接到新的保护者 |

后两行共用人数约束，第三行的交接关系也可用于第五行。若只能把某项要求编码为新的战术名称，就没有通过这项组合检查。

源码依据见 [CLang](clang-tactics-audit.md)、[HELIOS](helios-tactics-types.md) 和[多人协作与经理游戏](coordination-tactics-types.md)。教练可表达的完整需求范围见[战术系统概述](tactics-system.md)。
