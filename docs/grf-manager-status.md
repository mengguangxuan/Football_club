# GRF 经理模式实施记录

2026-12-22　[P8 A](grf-refactor-implementation-plan.md#2026-12-22-增量审计与下一批开发) 已接入首批统计。经理协议 3，快照格式 2，报告结构和规则均为 2。未决传球、射门关联、球权和计数一同保存。旧快照请用原程序与原构建续跑，旧报告请用原版本查询。新版拒绝旧报告，不补零。

- C++ 从已确认判罚统计犯规、黄牌、直接红牌和越位，从实际离场状态统计罚下。两黄罚下记两黄、零直接红、一次罚下。角球按判给球队计数，开出与否不影响计数。
- [传控规则](../backend/tools/grf/manager_possession.hpp)按报名身份跟踪，同一物理步同一人只计一次触球。传出后由另一名队友控制计成功，对手控制、本人重新控制或明确出界计失败，中断时证据不足则保留未判定。接球队员在关联有效时射门，给传球人记关键传球，该射手直接进球再记助攻。运动战控制权易手记失权，射门后直接交给对手和死球重置除外。折射、争抢和连续干预仍需验证，传控类均标为 `partial`。
- 实测使用测试夹具、关闭回放、中场不换人。种子 3 客队一次犯规、一张黄牌。种子 7 主队一次越位，26 次传球中 19 次成功、5 次失败、2 次未判定，客队获两个角球、两次助攻。种子 11 双方控制时间分别为 219710 和 66800 毫秒，加上 11940 毫秒争抢时间，合计 298450 毫秒运动战物理时间。

[全场统计开关测试](../backend/tools/test_grf_manager.py) 使用种子 42、每 5000 比赛毫秒采样，在中场恢复快照并将主队第 8 号槽位换为报名下标 11 的球员（均从 0 起）。统计开关两组的全部采样帧、剔除射门及私有序号后的事件、中场及终场比分、时钟、物理步、阵容、实际出场和体能均一致。只有开启统计的组导出正式报告。这个用例验证了固定决策和采样点的一致性，不能证明所有种子或每个物理步都一致。

2026-12-21　经理模式协议升至 2，快照字节布局仍为 1。需要重新构建。旧构建和旧快照留在原目录，用原程序继续。新构建支持开场分别设置两队的防守宽度和进攻纵深，在死球与中场按差异调整。Scala 校验 C++ 回执中的实际参数与确认毫秒。详见[战术接入方案](grf-tactics-implementation-plan.md)。

2026-12-20　[实施计划](grf-refactor-implementation-plan.md)的第一场无回放比赛已从开球跑到终场。普通死球与中场各换一人，24 人出场。终场后移除两张回放表，仍可读取详细赛果和个人进球、射门、出场时间。

## 当前入口

后端新开的详赛统一使用 [grf_manager.py](../backend/tools/grf_manager.py)，由 Python 创建环境、恢复快照并传输数据。阶段、出场区间和统计在 [C++](../backend/tools/grf/manager.cpp) 中处理。[Scala 适配器](../backend/src/main/scala/services/matches/utils/ManagerMatchEngine.scala) 校验回执，将队内序号映射为生涯球员，并提交赛果。原 GRF 仓库保持在 `3d9e754720a95621bba6475c4d3b0d56fe919014`，修改通过构建脚本应用到独立副本。

详赛现统一使用扁平的 DetailedMatch。旧格式请用原版本读取。前端尚未适配窗口确认。完整请求顺序见 [ManagerMatchSmoke](../backend/src/test/scala/services/system/ManagerMatchSmoke.scala)。

| 操作 | 请求与结果 |
| --- | --- |
| 开赛 | `startmatch` 移除经理模式开关。每队 11 名首发、最多 12 名替补。报名时冻结个人能力，首次推进按最终首发槽和替补顺序绑定队内序号。赛前只能在原报名集合内修正 |
| 查看 | `advancematch` 的 `targetMs` 是绝对比赛时间，默认 5400000。设 `stopAtRestart: true` 请求下一次合法重启前暂停。实际停点以 `getmatch` 中 `detail.clock.matchTimeMs`、`detail.phase` 和 `detail.windowId`为准。窗口内的 `restart` 表示 GRF 准备执行的重启类型，窗口外为空 |
| 坐标 | 按次启用 `recordPlayback`。用 `getmatchplayback` 读取 `(afterRevision, throughRevision]`，与正式报告独立 |
| 申请 | `changematchplan` 赛中只覆盖本队草稿，重交当前已生效方案可取消。运动战中有草稿时，再推进会尝试在合法窗口停下。遇到目标时刻可继续保留草稿。未执行的申请不占名额 |
| 确认 | 有 `windowId` 时，下一次 `advancematch` 必须带同值的 `confirmWindow`，推进目标要晚于当前时刻。双方同时确认，允许空方案。过期窗口拒绝。中场给继续留场者恢复 0.1 体能，上限 1，换人上限每队 5 人 |
| 结算 | `FullTime` 触发结算。世界版本、操作回执、删除快照、写入 `football_match_reports` 共用一次 SQLite 事务。相同操作 ID 和相同请求可重试。赛后 `getmatchreport` 直接读正式报告，未采集射正。缺少报告或版本不兼容时返回 409 |

每次新操作使用当前的世界版本和新的操作 ID。生涯快照保存关键事件、已生效计划、草稿与确认名单。原生续跑数据只存于服务端，含构建标识、版本和开场指纹。更换构建不能直接续跑旧快照。

## 复测顺序

以下命令从 `backend/` 开始，使用独立运行目录和测试库。WSL 中需已有 GRF 构建依赖和指定版本的 `backend/football`。如无旧 Python 环境，可省略 `GRF_DEPENDENCY_PYTHON`，让脚本安装依赖。

```bash
unset PYTHONPATH
GRF_DEPENDENCY_PYTHON="$HOME/touchline-grf/venv/bin/python" bash tools/build_grf_linux.sh "$HOME/touchline-grf-statistics"
cd tools
py="$HOME/touchline-grf-statistics/venv/bin/python"
"$py" -B -m unittest -fv test_grf_manager test_grf_match
```

构建先运行 [C++ 规则测试](../backend/tools/grf/tests/rules.cpp)。2026-12-22 复测通过 C++ 规则测试和 18 项 Python 测试，其中经理模式 14 项、旧事实处理 4 项。对照组覆盖重启和中场后的跨进程续跑、连续模拟、不同采样频率、统计与回放开关。此轮 WSL 构建标识为 `927971946658ad3fe4a19ffd77faadb11dc200a546dc1609fe755f914e996e4e`，会随工具链或源文件改变。

回到 Windows 的 `backend/`，将用户名换成本机 WSL 用户。各项测试可独立运行。未安装 sbt 命令时可用[交接文档](handoff.md)中的启动器替换。

```powershell
$env:FOOTBALL_GRF_WSL_DISTRO = 'Ubuntu-24.04'
$env:FOOTBALL_GRF_PYTHON = '/home/<WSL 用户>/touchline-grf-statistics/venv/bin/python'
$env:FOOTBALL_DB_PATH = 'target/grf-test-career.sqlite3'
sbt compile
sbt "Test / runMain services.athlete.AttributeRegression"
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

1. P0–P6 仍有边界用例待补，包括门将罚下后重排、压哨判罚、传球飞行中与掌握有利期间的精确续跑对照、旧档提示和性能基线。
2. P7 已接入按版本分段的可选坐标采样。比赛中心按阶段、草稿和窗口操作，补齐未采指标提示、导出与浏览器联调，再切换前端。当前默认关闭采样。
3. P8 优先核对折射、越位、争抢和有利期间的传球归属，补足精确续跑对照，再扩展失权位置与原因、传球网络、射正和扑救。未采指标不能从回放推测。
