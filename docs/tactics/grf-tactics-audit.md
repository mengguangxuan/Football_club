# GRF 战术能力与 Scala 战术类型审计

2026-12-21。项目基线 `fe855d2`，上游 GRF `3d9e754720a95621bba6475c4d3b0d56fe919014`。审计范围为经理模式、原生球队与个人 AI、现有 19 个战术对象。下文区分源码证据、实测和建议。没有修改引擎或游戏存档。

**建议继续按[比赛精简方案](../backend/scala-matches-simplification-audit.md#32-战术收敛到原生能力)保留 5 个战术对象文件，移除其余 14 个旧定义。** 第一批接通防守宽度与进攻纵深。下一批优先验证进攻宽度与防守纵深，使教练可以分别调整攻守形状。传球选择、逼抢时机、攻守转换和个人职责仍有产品价值，需在相应决策点实现后再开放。

## 一、从教练方案到比赛行为

旧模型源于 `b097136`，`a66fa00` 的 Scala 比赛引擎曾根据传球风格等指令决策。`264d97f` 接入 GRF 后，原决策逻辑不再驱动当前详细比赛。以引擎实际读取的字段判断能力，旧页面的控件及调用情况不参与取舍。

| 环节 | 当前证据 | 影响 |
|---|---|---|
| Scala 保存 | [TacticRules](../../backend/src/main/scala/services/tactics/utils/TacticRules.scala#L26) 校验版本、槽、坐标和职责引用。[TrainingRules](../../backend/src/main/scala/services/training/utils/TrainingRules.scala#L32) 按战术 ID、版本和槽验证训练 | 保留稳定槽与历史版本。保存成功只能证明数据合法 |
| Scala 发给引擎 | [ManagerProtocol](https://github.com/mengguangxuan/Football_club/blob/fe855d238b7d2fc462350721c66097da1e663931/backend/src/main/scala/services/matches/utils/ManagerProtocol.scala#L31) 序列化一套 inPossession 坐标和原生角色。[ManagerMatchEngine](https://github.com/mengguangxuan/Football_club/blob/fe855d238b7d2fc462350721c66097da1e663931/backend/src/main/scala/services/matches/utils/ManagerMatchEngine.scala#L33) 开场与确认调整均未发送球队参数。[LineupRules](../../backend/src/main/scala/services/matches/utils/LineupRules.scala#L38) 拒绝经理模式下改指令、个人职责及无球坐标 | 当前可控的是人员、阵型和角色。后卫和边锋按 y < 50 区分左右，见 [role](https://github.com/mengguangxuan/Football_club/blob/fe855d238b7d2fc462350721c66097da1e663931/backend/src/main/scala/services/matches/utils/GrfMatchEngine.scala#L144) |
| Python | [create 和 change_request](../../backend/tools/grf_manager.py#L30) 开场只构造阵型、名单等输入。临场复制请求并转换坐标及角色，可透传 tactics | 在 start 的 JSON 中加字段只会影响输入指纹，开场还需原生配置入口 |
| C++ | [绑定](https://github.com/mengguangxuan/football/blob/bbf98e7fcc0ce0bde9646f75f53dc67f3989aa11/third_party/gfootball_engine/src/manager_bindings.hpp#L205) 要求每次提交 11 槽，选填的 tactics 必须同时给出 defenseWidth、offenseDepth，均在 0–1。[Resume](https://github.com/mengguangxuan/football/blob/bbf98e7fcc0ce0bde9646f75f53dc67f3989aa11/third_party/gfootball_engine/src/manager.cpp#L244) 在合法窗口应用，[ApplyTactics](https://github.com/mengguangxuan/football/blob/bbf98e7fcc0ce0bde9646f75f53dc67f3989aa11/third_party/gfootball_engine/src/manager.cpp#L43) 写用户参数并立即刷新 AI | 未传 tactics 时沿用原值。纯战术变化也要保留合法槽位，不能凭草稿扣换人名额 |
| 恢复 | [ProcessLineup](https://github.com/mengguangxuan/football/blob/bbf98e7fcc0ce0bde9646f75f53dc67f3989aa11/third_party/gfootball_engine/src/manager.cpp#L79) 保存两个用户值及阵型。上游 TeamAIController::ProcessState 保存实时参数和进攻倾向 | 新参数须同步覆盖开场、临场、快照、恢复、版本校验和正式生效记录 |

引擎在 [TeamData 构造处](https://github.com/mengguangxuan/football/blob/bbf98e7fcc0ce0bde9646f75f53dc67f3989aa11/third_party/gfootball_engine/src/data/teamdata.cpp) 使用传入阵型覆盖上游预处理结果。十种角色为 GK、CB、LB、RB、DM、CM、LM、RM、AM、CF。原生的静态和动态阵型会被无球策略混合使用，不能直接对应教练手绘的有球、无球两套站位。

## 二、原生已有的调节能力

以下上游路径相对本地 `backend/football/third_party/gfootball_engine/src/`。源码以指定提交为准。重点见 [球队 AI](https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/teamAIcontroller.cpp#L56)、[默认值](https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/data/teamdata.cpp#L90) 和 [个人 AI](https://github.com/google-research/football/blob/3d9e754720a95621bba6475c4d3b0d56fe919014/third_party/gfootball_engine/src/onthepitch/player/controller/elizacontroller.cpp#L835)。

`TeamAIController::UpdateTactics`（1221–1278 行）先从基础值重建实时参数，再应用用户修正。14 个基础站位值有 10 个配置了非零修正倍数。下表每对数值均按进攻 / 防守排列。有效值是角色、比赛局面和站位边界修正之前的值。

```text
有效值 = clamp(基础值 + (用户值 − 0.5) × 2 × 倍数, 0, 1)
```

| 参数后缀 | 基础值 | 用户默认 | 倍数 | 默认有效值 | 实际作用 |
|---|---|---|---|---|---|
| width_factor | .90 / .80 | .74 / .70 | .10 | .948 / .840 | 横向展开。经理绑定只开放防守 |
| depth_factor | .90 / .75 | .34 / .30 | .10 | .868 / .710 | 前后跨度。经理绑定只开放进攻 |
| midfieldfocus | .60 / .50 | .88 / .96 | .30 | .828 / .776 | 中场偏前或偏后，按阵型纵坐标加权 |
| sidefocus_strength | .10 / .40 | .88 / .16 | .10 | .176 / .332 | 纵向中心参考球位置与近期控球区域的权重。不能用来指定左路或右路 |
| microfocus_strength | .70 / .80 | .92 / .96 | .15 | .826 / .938 | 球员向局部焦点靠拢的力度，受球区和控球倾向影响 |

- **0.5 表示不偏移基础值。** 默认防守宽度输入 .70、进攻纵深输入 .34。把两项都填成 .5 会改变原有设定。宽度输入从 0 到 1 时防守系数从 .70 到 .90，进攻纵深系数范围为 .80 到 1。它们没有米或百分比单位。
- `ownhalf_factor` 和 `midfieldfocus_strength` 各有攻守两项基础值，修正倍数缺省为零。仅新增同名用户键无法调节它们。角色仍能在 `mixup` 中调整部分值。
- `GetAdaptedFormationPosition`（321–475 行）根据控球趋势、球区、比分、时间等混合攻守系数，计算中心和边界，再受越位线及角色影响。进攻纵深加大不保证整队前移。防守纵深也不等于防线高度。见 `onthepitch/AIsupport/AIfunctions.cpp:35–92` 与 `strategies/offtheball/default_{def,mid,off}.cpp`。
- 另有两个直接被带球 AI 读取的用户参数。`dribble_centermagnet`（默认 .72）影响带球目标的横向位置，`dribble_offensiveness`（默认 .50）以 .05 的权重影响向前吸引力。见 `AIfunctions.cpp:249–321`、`elizacontroller.cpp:1036–1038`。两项未开放，不能据此承诺改变全队传球方向。

## 三、19 个 Scala 类型的处置

| 现有类型 | 建议 | 原生机制和缺口 |
|---|---|---|
| Tactic、TacticId、Formation、FormationSlot | 保留 4 个，精简字段 | 保留版本、槽 ID、位置、一套基准坐标。去掉 Tactic.positions 和第二套坐标。区分槽位、球员身份及原生角色 |
| TeamInstructions | 保留并重写 | 首批明确防守宽度和进攻纵深。移除未接通的 adaptToScore 开关，保留引擎自动适应。现阶段不新建字符串参数字典 |
| TeamWidth | 合并后删除 | 单一宽度无法表明攻守阶段。不要把旧 Narrow / Standard / Wide 静默解释为防守宽度 |
| Mentality、DefensiveBlock | 暂删 | 球队 AI 第 104–125、1221–1250 行以比分、剩余时间和近期控球调整进攻倾向，结合球位置调节防线。需单独设计教练偏置及自动调整的叠加方式 |
| PassingStyle、ProgressionFocus | 暂删 | ElizaController 第 835–934 行先筛传球对象，再比较短、长、高球成功机会和战术收益。传球距离偏好与目标区域需要两个独立评分项，保留最低可行性判断，并处理换边坐标 |
| PressingTrigger、OnLoss、OnRegain | 暂删 | 球队 AI 第 185–211 行自动团队施压调用已被注释。1185 行的 ApplyTeamPressure 只指定短时施压者，人工控制仍能调用。常规防守、盯人仍运行。反抢需明确失权证据、触发时刻、参与者、持续时间与退出条件，不能把一次施压当作整套转换策略 |
| InPossessionRole、OutOfPossessionRole、PositionInstruction | 暂删 | 第 90–99、214–255、1178–1183 行按距离和对手密度选前插者。中前场无球策略读取前插目标。现有机制没有指定右后卫套边、右后腰同时补位的联动约束 |
| PossessionInstructions、DefensiveInstructions、TransitionInstructions | 暂删 | 三个容器失去有效下层指令后无独立用途。后续按实际决策点引入可验证字段 |

## 四、同一快照对照

本机经理构建 `14e39068e4ee2817025732e9f1feaee9cefddf8ce08397ba3a69379633e6c6e3`。直接调用经理原生绑定，绕过尚未传参的 Scala 层。从每个种子的第一个合法窗口恢复同一快照，主队槽位固定，客队不改。每 5 个比赛秒比较一次主队全部在场球员的编号和二维坐标，共 60 帧。表中为不相同的帧数。

| 种子 | 窗口及比赛毫秒 | 重复显式默认 | 显式默认与省略 | 防守宽度 0 与 1，纵深 .34 | 进攻纵深 0 与 1，宽度 .70 |
|---|---|---:|---:|---:|---:|
| 42 | 死球 1071720 | 0 | 58 | 58 | 58 |
| 43 | 中场 2700000 | 0 | 0 | 60 | 60 |
| 44 | 死球 160560 | 0 | 59 | 59 | 59 |

两组单变量对照表明原生参数能改变模拟轨迹。帧差异只表示至少一人的数据不同，不能衡量战术强弱、效果方向或胜率。现有 `ManagerTest.test_restore`（含换人、.8 宽度和 .4 纵深）单独复测通过。

**值得优先排查的行为**：两个死球样本中，显式重发默认值和省略指令产生了不同轨迹。可疑位置是 ApplyTactics 立即执行 UpdateTactics，而常规刷新按实际时间每 1000 ms 触发。尚未隔离确切原因。接入前应记录调用前后的实时系数、进攻倾向与时钟；未改指令时省略 tactics，避免单纯换人顺带改变战术刷新时机。

### 复测

在 WSL 的 `backend/tools` 下运行。仅生成临时比赛，退出后释放。依赖[经理构建](../grf/grf-manager-status.md)。

```bash
~/touchline-grf-manager/venv/bin/python -B -m unittest test_grf_manager.ManagerTest.test_restore
~/touchline-grf-manager/venv/bin/python -B - <<'PY'
from pathlib import Path
from tempfile import TemporaryDirectory
from test_grf_manager import fixture, worker

def compare(seed, path):
    start = fixture(seed)
    game = worker.create(start, path)
    try:
        stop = game._env.advance_manager(5400000, True)
        saved = game.get_state({})
    finally:
        game.close()

    def branch(width=None, depth=None):
        game = worker.create(start, path)
        try:
            game.set_state(saved)
            native = game._env
            change = dict(side=0, slots=stop["teams"][0]["slots"])
            if width is not None:
                change["tactics"] = dict(defenseWidth=width, offenseDepth=depth)
            native.resume_manager(stop["windowId"], [worker.change_request(change)])
            frames = []
            for i in range(1, 61):
                status = native.advance_manager(stop["matchTimeMs"] + i * 5000, False)
                frames.append(worker.frame(native, status)["teams"][0])
            return frames
        finally:
            game.close()

    def changed(a, b):
        return sum(x != y for x, y in zip(a, b, strict=True))

    default = branch(.70, .34)
    print(seed, stop["reason"], stop["matchTimeMs"],
          changed(default, branch(.70, .34)), changed(default, branch()),
          changed(branch(0, .34), branch(1, .34)),
          changed(branch(.70, 0), branch(.70, 1)), flush=True)

print(worker.BUILD)
with TemporaryDirectory() as tmp:
    for seed in (42, 43, 44):
        compare(seed, Path(tmp))
PY
```

## 五、接入次序与验收

1. 先补纯换人、空确认、原值重发和相同阵型重发四组基线，区分阵型重置和战术刷新。覆盖主客、换边、普通死球和中场。相同输入连续推进与读档续跑的阶段、人员、轨迹和报告应一致。
2. 首批接通两个现有参数。冻结开场配置，校验数值有限且在范围内；草稿只记录意图，窗口成功确认后才记录生效版本。允许只改一项，传输时从有效方案补齐另一项。失败和过期窗口不得改变既有方案。
3. 再验证进攻宽度与防守纵深。用原生测试记录同一局势下目标站位的横向、纵向跨度，分攻守、排除门将和定位球，验证变化方向、边界与角色修正。采样画面只用于回归对比，正式统计继续由 C++ 提供。
4. 高层指令优先验证传球风格与推进区域。固定候选人和防守压力，分别测距离、目标区域和不安全路线拒绝。之后再开发逼抢、转换和个人联动。每项都有原生正反例、续跑及比赛效果证据后才进入公开类型。
