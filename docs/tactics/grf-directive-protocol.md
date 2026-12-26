# 怎样把一场比赛的战术传给 GRF

[教练新建战术](coach-tactics.md) → [选择本场方案](match-plan-api.md) → **执行协议** → [C++ 决策](grf-directive-execution.md) · [验收用例](grf-directive-checks.md)

**[协议 15、快照 12 已接入](grf-directives.md)。** 下文保留从协议 14 升级的设计，预览和 Codex 部分仍未实施。范围是本队参与的 GRF 详赛，快速结算无逐帧执行证据。

## 一次编译，按局面判断

教练说「能盘带的中场拿球，弱侧边后卫套上，最多同时一人」。哪些队员达到能力门槛，在报名后就能确定。哪名球员此刻踢中场、球在哪一侧、还有没有名额，取决于本场变化。

| 负责方 | 何时做什么 | 产物 |
| --- | --- | --- |
| Codex | 把教练原话按意图翻译为战术，指出歧义和无法表达的要求 | 待教练按组确认的提案 |
| tactics | 校验教练确认的条目，把偏好去重，同组同类上限取最严 | 版本化 Tactic，按条目推导 TacticalDirectives 和来源 |
| matches | 预览和正式应用共用目标绑定。按选定版本、开场报名和冻结能力生成传输值 | 每队一份 Directives，另保留来源映射 |
| Python | 建场、转换坐标、验证构建与快照、透传规则和调整 | 原生配置或窗口请求 |
| C++ | 核对在场人员、控球、比分和空间条件，分配跑动，影响原生控制器 | 状态回执、可选的决策记录 |

战术服务提供只读领域结果，比赛服务通过 [GetTacticMessage(…).plan(connection)](../../backend/src/main/scala/services/matches/api/MatchWrite.scala#L64) 读取，禁止跨服务调用内部 utils。原话、名称、教练评价和数据库主键无需加入规则载荷。既有 start 的 world、match、team、roster 等身份字段保持原用途。每次推进都重发相同开场输入，比赛中无需逐帧访问 Scala 或 Codex。

## 三种身份不可混用

沿用 [GrfRequestBuilder](../../backend/src/main/scala/services/matches/utils/grf/GrfRequestBuilder.scala#L17) 的 **每队独立** 编号。区分球员、阵型位置和指令来源。JSON 从 0 编号。建议在 matches 内部定义下列传输类型，C++ 也用不同值类型区分两种序号。

```scala
opaque type SquadIndex = Int
opaque type SlotIndex = Int
enum Selector:
  case Everyone
  case Players(indices: Vector[SquadIndex])
  case FormationPositions(indices: NonEmptyVector[SlotIndex])
  case Positions(indices: Vector[SlotIndex])
final case class Carrier(who: Selector, qualified: Option[Vector[SquadIndex]])
```

| 领域目标 | 传输选择器 | C++ 匹配方法 |
| --- | --- | --- |
| Everyone | `{"kind":"Everyone"}` | 本队在场球员 |
| Players | `{"kind":"Players","indices":[4,11]}` | 以开场阵型顺序的 11 人再接替补。整场 squadIndex 固定，离场不改号 |
| FormationPositions | `{"kind":"FormationPositions","indices":[4]}` | 当前方案的阵型位置下标 0–10，取这个位置当前在场的人 |
| Positions | `{"kind":"Positions","indices":[1,4]}` | Scala 用阵型中声明的 Position 展开到位置下标，保留类别标签以决定优先级 |

- 当前占位关系是 `slots[SlotIndex] → Option[SquadIndex]`，仅在协议中用 -1 表示空位。第 4 号位置从报名 4 换为 11，个人目标 [4] 失去执行者，位置目标 [4] 转给 11。指定 [11] 的个人规则从替补阶段就要保留。动态换位不转移指令。
- 未报名的个人从选择集合中剔除并在预览提示，某类别可无人。编译后空集只允许 Players、Positions，匹配零人。未知具体位置阻止提交。换方案即重按新阵型编译，不可复用前一版下标。红牌仍遵守[原有锁位和一名在场门将的校验](../../backend/src/main/scala/services/matches/utils/LineupRules.scala#L41)。
- 每项 [formation](../../backend/src/main/scala/services/matches/utils/grf/protocol/GrfRequest.scala) 增加 lane，按战术板 y 的三等分得到 Left、Centre、Right，边界归 Centre。用原始 Double 判定，避免从 LB/RB 或变换后的浮点坐标反推。每次变阵一并更新。

## 传输值与完整示例

Directives 只有必填数组 rules、limits。保留 [Scala 的三个决策分支](tactics-v1-types.md)，传输层单独编码，C++ 用封闭枚举与对应结构。下例是一队的 directives。假设报名 5、7、11 同时通过教练设定的全部能力门槛，11 当前在替补席。第二条是教练另行确认的「边后卫持球多传中」。

```json
{
  "rules": [
    {
      "target": {"kind":"Positions","indices":[1,4]},
      "tendency":"Often",
      "instruction": {
        "kind":"Support","action":"Overlap","self":{"side":"Weak"},
        "carrier":{"who":{"kind":"Positions","indices":[5,6,7]},"qualified":[5,7,11]}
      }
    },
    {
      "target":{"kind":"Positions","indices":[1,4]},
      "tendency":"Often",
      "instruction":{"kind":"WithBall","action":"Cross"}
    }
  ],
  "limits":[{"group":{"kind":"Positions","indices":[1,4]},"kind":"Overlap","maximum":1}]
}
```

- 每条规则必填 target、tendency、instruction。可选 score 取 Leading、Level、Trailing。tendency 取 Rarely、Balanced、Often。三个分支均可选 phase，取 Transition 或 Settled，按所属攻防分支解码。
- WithBall 的 action 取 Cross、SwitchPlay、Dribble、ThroughBall。Support 取 Overlap、DropDeep、RunInBehind、StayWide，前三项由 SupportAction.Run 展开。Defend 只取 Press。仅 Support、Defend 可带 self，内含可选 side（Strong 或 Weak）和 within（非负有限 Double，米，含等号）。空 self 省略。
- 仅 Support 可带 carrier。缺省时允许传球在途。存在时 who 必填，即使 Everyone 也要求有已确认持球者。qualified 是通过全部门槛的本队报名下标。先把 who 按当前占位解析为球员，再与 qualified 取交集。无门槛省略 qualified，空数组表示无人达标。按 [Attribute.read](../../backend/src/main/scala/services/athlete/objects/athlete/Attribute.scala) 读取本场冻结的能力，以 `attribute.read(values) >= minimum.value` 逐项检查，避免 [GetStat](../../backend/football/third_party/gfootball_engine/src/onthepitch/player/player.cpp#L457) 的难度、疲劳修正改变资格。
- 限制必填 group、kind（Overlap、DropDeep 或 RunInBehind）、maximum（整数 0–11）。每个索引数组升序去重。各规则和限制保持领域归一化后的首次出现顺序，禁止按哈希表遍历输出。不同领域规则投影到相同下标后仍保留关联，决策时只计一次偏好。
- Scala 以“球队、方案 ID、版本、规则或限制的数组下标”还原非空的 RuleRef 或 LimitRef 来源集合。保留合并前各限制值与生效最严值。来源由已保存方案重建，不让 C++ 理解条目 ID。
- 可选字段缺省，拒绝 null、重复键、未知字段、跨分支字段、非法枚举、布尔冒充数字、非有限值、越界或重复下标。Scala 编码前及原生入口均校验，Python 保留重复键检测。建议每队最多 128 条规则、64 项限制作为首轮性能测试预算，定值前压测，超限须明确拒绝，禁止截断。

## 开球、调整、回执

| 位置 | 协议 15 的改动 |
| --- | --- |
| [Scala 请求](../../backend/src/main/scala/services/matches/utils/grf/protocol/GrfRequest.scala) | start.teams 两队必带 directives。Change 仍必带 side 和完整 slots，可独立省略 formation、tactics、directives。缺省沿用，显式空双数组清除全部规则与上限 |
| [Python](../../backend/tools/grf_manager.py#L39) | create 将两队 directives 和 lane 附加到 set_squads。change_request 转坐标时保留 lane，透传 directives。两条路径使用相同解析器 |
| [原生绑定](../../backend/football/third_party/gfootball_engine/src/manager_bindings.hpp#L60) | SetSquads 先完整解析两队，再写 ScenarioConfig。Team 构造时安装。[Resume](../../backend/football/third_party/gfootball_engine/src/manager_bindings.hpp#L480) 先校验窗口、双方名单与候选配置，再由 [Apply](../../backend/football/third_party/gfootball_engine/src/manager.cpp#L373) 一次安装，按最终占位重建匹配关系 |
| [原生 Status](../../backend/football/third_party/gfootball_engine/src/manager_bindings.hpp#L123) | 每队从实际安装状态导出完整 directives 和 11 个 lanes，与 slots、tactics 同返。禁止直接抄回请求。协议号与时钟、窗口确认的 confirmedMs、Python 返回的 build 保持原有归属 |
| [Scala 回执](../../backend/src/main/scala/services/matches/utils/grf/GrfStateValidator.scala) | GrfResponse.Side 严格解码，逐队比较计划与回执。离散值与索引精确匹配，within 保留双精度，16 项参数沿用现有浮点容差。任一不符整次推进回滚 |

1. 首次推进按最终 openingPlans 构造 start。开球前改报可重新编号。首个快照后永远以开场数据重建 start，临场版本只走 changes。有快照时请求顶层另带 expectedBefore，按主客顺序给出两份已确认的 directives、lanes、tactics 和扣除红牌的 slots。Python 在恢复后、应用窗口前先比对原生 Status，防止错误快照被新调整覆盖。
2. 修改 [change](../../backend/src/main/scala/services/matches/utils/grf/GrfRequestBuilder.scala#L76) 比较实际编译结果。只改上限也发 Change，只换人可仅发 slots。纯文案或完全等效版本无需重装，仍在合法窗口确认逻辑版本。没改的 16 项参数不重发，不额外触发 UpdateTactics。
3. 只在 confirmWindow 匹配 windowId 时消费 pending。Python 将 changes 覆盖到已校验的双方配置上，与 resume_manager 返回的双方配置及确认时钟比对后再推进。Scala 独立检查最终状态，期间新红牌按实际状态扣除。沿用 [GrfEventMapper](../../backend/src/main/scala/services/matches/utils/grf/GrfEventMapper.scala) 的实际生效时钟。无确认、过期窗口、失败、终场未执行的草稿不得记为生效。

## 快照与升级

- [Python 外层](../../backend/tools/grf_manager.py#L102) 和 [GrfSnapshot](../../backend/src/main/scala/services/matches/utils/grf/protocol/GrfSnapshot.scala) 同步改为 12。key 仍只由 start 决定。开场规则计入 key，临场调整、采样间隔、诊断开关不计入。拒绝错误版本、构建或 key，保留旧库，不用新引擎续跑旧局。
- [ProcessManagerState](../../backend/football/third_party/gfootball_engine/src/manager.cpp#L108) 和 ProcessLineup 保存当前双方规则、lane、运行中任务和控球状态。逐字段写入，先检查长度和索引再分配，禁止保存裸指针。恢复时先读报名拓扑，[完整恢复](../../backend/football/third_party/gfootball_engine/src/game_env.cpp#L351) 后重建派生缓存和校验。不得重扣换人、重抽随机数或重新启动跑动。
- 同步更新 Scala、Python、C++ 绑定与测试夹具。部署前核对原生支持的动作集合，未实现的动作在报名或改阵时拒绝。引擎异常时沿用 [ManagerMatchEngine](../../backend/src/main/scala/services/matches/utils/grf/ManagerMatchEngine.scala) 失败路径。空数组为新协议下的无指令基线。
