# 实际使用 GRF 条件指令

2026-12-25 · 经理协议 15，快照 12，GRF Fork `efa7d9e`。用于有本队参与的 GRF 详细比赛。前端在战术助教中通过自然语言生成和复核条目。快速结算、定位球和守门员不执行此处的个体指令。

## 直塞打身后

在战术助教输入「B 费多尝试直塞，他持球时库尼亚打身后」。核对两条规则，加入草稿并保存，让两人同时上场。比赛中修改还需要回比赛中心应用新版本。以前通过双人面板保存的组合会以普通条目显示，移除后保存即可撤下。

- 传球人持球时，`ThroughBall` 提高符合条件的原生长传评分。接应者在越位线以内，预计落点越过防线，且至少领先接应者 2 米、领先传球人 5 米。传中和转移优先按原类别识别。
- 指定传球人控球时，`RunInBehind` 让前插球员寻找空当，先靠近越位线，传球在途时再冲向身后。路线仍受站位、空间和跑动名额约束。
- 组合对全部进攻阶段生效。传球人仍可选其他队友。固定验证见 [test_through_ball_and_run_in_behind](../../backend/tools/test_grf_decisions.py)，种子 19 的测试阵容中检查 7 号下标的直塞评分与 9 号下标的前插目标。

## 保存与应用

从 `/api/gettactic` 读取方案，复制阵型、16 项参数和全部条目为 draft。修改 draft.entries，用当前方案 ID 和版本生成 Revise 提案。按[后端说明](../backend/scala-backend.md#战术数据)预览并调用 `/api/savetactic`，版本由服务端分配。清空条目要显式传空数组。下例是可放入 entries 数组的一个元素。

```json
{
  "id":"fullback-cross",
  "name":"边后卫传中",
  "instruction":"边后卫持球时多尝试传中",
  "rules":[{
    "target":{"Positions":{"kinds":["FullBack"]}},
    "instruction":{"WithBall":{"action":"Cross","phase":null}},
    "tendency":"Often",
    "score":null
  }],
  "runLimits":[]
}
```

外层 instruction 保存教练原话，内层 instruction 才参与执行。单条战术至少有一条规则或一个人数上限，同一版本内条目 ID 唯一。多个条目合并后最多 128 条规则和 64 个上限。同目标、指令、比分的相反倾向会被拒绝。完全重复的偏好只计一次，重叠名额都须满足。联合示例见 [CoachPlanFixture](../../backend/src/test/scala/services/system/CoachPlanFixture.scala)。

开场用 StartMatchMessage 选择方案与名单。临场用 ChangeMatchPlanMessage 提交已保存的版本。等 AdvanceMatchMessage 确认实际窗口，才能在比赛事件里看到生效版本。切回旧版也允许。保存新版本本身不会修改正在比赛的队伍。

## 运行中如何工作

- [Scala 领域对象](../../backend/src/main/scala/services/tactics/objects/Tactic.scala)保留原条目。[GrfBinding](../../backend/src/main/scala/services/matches/utils/grf/protocol/GrfBinding.scala)按开场报名编号、当前阵型位置和冻结能力生成[引擎专用类型](../../backend/src/main/scala/services/matches/utils/grf/protocol/GrfDirective.scala)。个人规则跟人，位置规则跟占位者。临时换位不换指令，替补不能接管已启动的跑动。
- [Python 通信](../../backend/tools/grf_manager.py)传递两队配置。GRF 从实际安装状态回读规则。恢复时先核对 expectedBefore，调整生效后再次核对。引擎内部省略 directives 表示保留，显式传空规则和空上限表示清除。这个格式只用于 Scala 和 GRF 之间。
- [场面采集](../../backend/football/third_party/gfootball_engine/src/coach/context.cpp)在两队行动前读取同一场面。独占确认需连续两个物理步。正常传球在途可保留接应，明确要求持球人的规则须等重新确认。[规则求值](../../backend/football/third_party/gfootball_engine/src/coach/evaluate.hpp)区分进攻、防守、转换和比分。
- [跑动分配](../../backend/football/third_party/gfootball_engine/src/coach/allocate.hpp)优先保留合法任务，每人最多一个，按名额、队友间距和球后保护选择新路线。[无球控制](../../backend/football/third_party/gfootball_engine/src/coach/support.cpp)接入套上、回撤、打身后和拉宽。锚点限制使目标方向反转时保留原接应，阻塞持续 30 步后撤销。上限只管已命名跑动，无法保证任何时刻防线都有人留守。
- [球员控制器](../../backend/football/third_party/gfootball_engine/src/onthepitch/player/controller/elizacontroller.cpp)调整逼抢距离、传中、转移和直塞评分、盘带时的传球门槛。原生动画、解围、射门和风险判断仍然有效。套上和传中是独立偏好，当前无法限定仅在完成一次指定套上后传中。

## 诊断与测试

可在 Python 经理请求顶层传 `"trace":{"side":0,"start":0,"end":1000,"squadIndex":4}`。start 和 end 是闭区间物理步，省略 squadIndex 查看本队。最多输出 8192 行，超出时 truncated 为真。诊断不进存档、事件或正式统计。规则序号从 0 开始，用当时方案的 directives.rules 和 sourcesOf 查原条目。

| stage | 能验证的事 |
| --- | --- |
| Started、Running、NotAllocated | 本次检查时是否获得或保有跑动任务。未分配的具体拒绝原因暂未细分 |
| SupportY、RunX、AnchorBlocked | 拉宽前后横坐标、当前纵坐标和目标纵坐标、站位边界阻挡的反向目标 |
| OverlapCompleted、MissedOutside | 到达终点时是否曾从参照队友外侧超越 |
| HuntDistance、PassScore、PassThreshold | before、after 表示原值与调整值。前两者分别以米和评分计，第三项为传球门槛 |
| PassTouch、ShotOrClearance | 实际触球。当前未给每条命令附加跨动画跟踪编号，不能将一次触球归功于最近一次评分变化 |

在 backend/tools 运行 `python -m unittest test_grf_directives test_grf_decisions test_grf_tactics test_grf_manager`。恢复后比较相同物理步的状态、轨迹、事件和诊断。原生快照即使同种子无指令也可能有不同字节。Scala 单测为 GrfDirectiveTest，完整存档、确认、换人、清除和回滚见 [ManagerMatchSmoke](../../backend/src/test/scala/services/system/ManagerMatchSmoke.scala)。

[原始协议设计](grf-directive-protocol.md) · [算法与参数初值](grf-directive-execution.md) · [验收设计](grf-directive-checks.md)。参数尚未用多场对照校准。[预览与翻译接口](natural-language-to-match.md)已接入。逐条收藏和赛后评价仍在设计中。
