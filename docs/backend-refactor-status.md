# 后端服务边界重构实施记录

截至 2026-12-20，已按[重构方案](backend-service-refactor.md)实现 B0、B1 的核心流程和 B2 的首个完整用例。**没有批准任何跨服务共享 Table 方法。** 现有服务的事务行为已修复。新存储仍在独立库中验证，未切换 HTTP 或前端，未迁移旧存档。

**2026-12-21 战术 T1**　独立库新增 matches 私有 tactic_versions，开局每队有一个默认战术。按读版本查询、同队追加、操作重试、并发竞争、故障回滚与跨存档隔离见 [VersionedTacticTest](../backend/src/test/scala/services/system/VersionedTacticTest.scala)。TacticRules、LineupRules 和 PrepareTacticsMessage 已移除对 CareerState 的依赖。当前边界清单剩 52 项。HTTP、训练和正式比赛尚未切换新库，详见[战术接入方案](grf-tactics-implementation-plan.md)。

## 已经接入现有后端

- [Database](../backend/src/main/scala/services/system/Database.scala) 的 `runTransaction` 让 `Either` 跨过事务边界。只有成功结果才提交。业务拒绝、异常、取消和提交失败都会回滚。HTTP 和两条导入命令使用相同语义。普通 `run` 在编译期排除直接返回 `Either` 的调用。每个 SQLite 连接启用外键。
- 启动和命令行调用服务初始化消息。选队、列出俱乐部改调 `HasCareerMessage` 与 `GetOpeningTeamIdsMessage`，账号服务不再读取生涯表。
- [边界检查](../backend/src/test/scala/services/system/BoundaryRegression.scala) 对照[待清理清单](../backend/src/test/resources/legacy-boundaries.txt)检查主源码中的跨域 Table、内部工具和旧全量状态依赖。清单从 71 条减到 55 条，含 13 条跨域 Table 引用。这是按文件和符号记录的历史债务，不授权新增调用。该检查基于源文本，无法识别所有别名、动态 SQL 或改名后的全局对象，仍需代码评审。

## 独立存储已验证的路径

[VersionedStore](../backend/src/main/scala/services/system/VersionedStore.scala) 通过各服务初始化消息建表。独立测试库没有旧世界快照和回放表。每个测试结束后释放临时库。

1. [CreateVersionedCareerMessage](../backend/src/main/scala/services/career/api/CreateVersionedCareerMessage.scala) 接收已核验身份和一次性 `CareerSetup`，复用现有球员与球队类型。创建生涯元数据，由球员和阵容服务分别写入资料、球队、教练、归属和任职，提交版本 0。赛季和赛程尚未导入新库。
2. [时间轴 API](../backend/src/main/scala/services/timeline/api) 实现操作去重、版本分配、按顺序追加事件与回执、按版本或时刻解析、固定上界分页查询。数据表仅限 `timeline` 使用。回执按存档和操作 ID 区分，规范化请求只留摘要。新路径的球员身份、体能与 22 项能力不保存在时间轴中。
3. [TransferRegisteredAthleteMessage](../backend/src/main/scala/services/squad/api/TransferRegisteredAthleteMessage.scala) 核验存档所有者、球员、目标球队、比赛状态和未生效归属。只更新本队员的归属记录和时间轴。若上一段归属恰在当前时刻开始，则追加撤销记录，保留旧版本可见的归属。
4. [GetRegisteredSquadMessage](../backend/src/main/scala/services/squad/api/GetRegisteredSquadMessage.scala) 用同一读版本查归属、任职，跨域调用球员可用性 API。转出和转回可发生在同一日历时刻，通过版本号区分。

## 复测

从 `backend/` 使用 JDK 21 和 sbt。最后两条涉及完整比赛的命令需按 [GRF 实施记录](grf-manager-status.md) 配置 WSL 和经理模式引擎。开局核对命令还需要已生成的 `target/manager-opening.json`，只读取其中的 `setup`。其他单项测试无需该文件。

```powershell
sbt compile
sbt "Test / runMain services.system.BoundaryRegression"
sbt "Test / runMain services.squad.RegistrationRulesTest"
sbt "Test / runMain services.system.TransactionRegression"
sbt "Test / runMain services.system.RouteTransactionRegression"
sbt "Test / runMain services.timeline.TimelineTableTest"
sbt "Test / runMain services.matches.PlayingMatchTest"
sbt "Test / runMain services.system.TimelineRegression"
sbt "Test / runMain services.system.VersionedCareerSmoke"
sbt "Test / runMain services.matches.TacticRulesTest"
sbt "Test / runMain services.system.VersionedTacticTest"
sbt "Test / runMain services.system.LegacyTacticFormatTest"
sbt "Test / runMain services.system.VersionedOpeningCheck target/manager-opening.json"
sbt "Test / runMain services.system.FootballBackendSmoke"
sbt "Test / runMain services.system.ManagerMatchSmoke"
Set-Location ../frontend
npm run build
```

本轮先在旧实现复现了返回业务拒绝仍写入数据库的故障，修复后通过上述分层验证。时间轴测试覆盖并发同版本竞争、重复提交、同一时刻多版本、分页中新写入、缺回执和回滚。独立开局检查核对 20 支球队与 625 名球员。原有生涯流程和 24 人出场的 GRF 无回放流程也通过，二者仍使用原存档格式。

## 下一批工作

- 球员服务已负责新库的球员写入和查询。现有 `Athlete` 等公开类型暂留 `squad.objects`，避免并行维护两套类型。后续统一迁移包引用。教练目前只支持新库开局登记与查询，换帅命令待迁移。
- B3 将赛季、赛程、战术及实际 GRF 比赛写入新库。当前 `match_versions` 只具备比赛阶段查询所需的最小字段，测试使用固定记录。尚无新库正式比赛写入方。补齐写入后验证比赛期间禁转会和正式赛果唯一性。
- B4 接入训练、球员行动和关系变化，补齐业务日历调度。B5 完成工作台查询替换、权限与旧档提示后再切换默认入口。禁止向同一场比赛双写两种存档。
