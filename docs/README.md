# 足球俱乐部执教游戏文档

| 我想做什么 | 从这里开始 |
| --- | --- |
| 接着上次工作 | [项目交接](handoff.md) |
| 检查课程要求和 API 设计 | [课程代码审计 · 类型与操作、62 条规范和整改建议](course-code-audit.md) |
| 跟进课程验收开发 | [API 开发计划](course-api-plan.md) · [按服务查候选](course-api-plan.md#按服务查候选) · [分阶段交付与验收](course-api-plan.md#3-p2-扩展计划) |
| 运行比赛 | [后端与 API](backend/scala-backend.md) · [前端](frontend/frontend.md) · [GRF 构建](grf/grf-manager-status.md) |
| 准备课程展示 | [三分钟演示分镜与旁白](overview/demo-3min.md) · [战术第一版](tactics/tactics-v1.md) · [类型设计审查](tactics/tactics-type-design.md) |

各主题先列常用入口。审查和方案记录写作时的版本，当前支持范围见交接与运行说明。

## 项目与领域

- [功能计划](overview/football-club-feature-plan.md)
- [世界类型设计](overview/football-world-types.md)
- [个人初始能力](overview/initial-player-ratings.md)
- [俱乐部财务和转会结算](overview/club-finances.md)
- [更衣室设计草案 · 球员来信、球队会议、关系与比赛态度](overview/dressing-room.md)

## 教练战术

- [报告素材 · 从教练的一句话到赛场上的一次选择](tactics/natural-language-to-match.md)

- [战术 API 总体设计与首期验收](tactics/tactics-api-design.md) · [类型组合与消息目录](tactics/tactics-api-catalog.md)
- [新建战术、Codex 翻译与赛后归档](tactics/coach-tactics.md)
- [课程版战术方案与验收](tactics/tactics-v1.md)
- [课程版战术类型与组合规则](tactics/tactics-v1-types.md)
- [战术方案的保存与预览](tactics/tactics-api.md) · [本场预览与应用](tactics/match-plan-api.md)
- [实际使用 GRF 条件指令与诊断](tactics/grf-directives.md)
- [把指令传给 GRF](tactics/grf-directive-protocol.md) · [逐步决策与球员控制](tactics/grf-directive-execution.md) · [如何验证战术生效](tactics/grf-directive-checks.md)
- [教练战术系统设计概述](tactics/tactics-system.md)
- [Scala 战术类型设计审查](tactics/tactics-type-design.md)
- [GRF 战术能力与 Scala 战术类型审计](tactics/grf-tactics-audit.md)
- [战术类型精简与 GRF 经理模式接入方案](tactics/grf-tactics-implementation-plan.md)
- [战术系统的开源与公开源码参考](tactics/tactics-references.md)
- [HELIOS 的阵型、角色与行动类型](tactics/helios-tactics-types.md)
- [多人协作的类型审查](tactics/coordination-tactics-types.md)
- [RoboCup CLang 战术表达能力审查](tactics/clang-tactics-audit.md)
- [CLang 两端解析复现实验](tactics/clang-parser-check.md)

## Scala 后端

- [共享 AI 服务与 Codex 调用](backend/ai-service.md)

- [足球俱乐部 Scala 后端](backend/scala-backend.md)
- [足球经理后端重构方案与时间轴设计](backend/backend-service-refactor.md)
- [后端服务边界重构实施记录](backend/backend-refactor-status.md)
- [后端 API 与类型审查](backend/backend-api-type-audit.md)
- [后端领域类型审查](backend/backend-domain-type-review.md)
- [Scala 比赛服务精简审计与实施方案](backend/scala-matches-simplification-audit.md)

## 前端

- [前端运行与验收](frontend/frontend.md)
- [前端审计与重构方案](frontend/frontend-refactor-audit.md)

## GRF 引擎

- [GRF 经理模式实施记录](grf/grf-manager-status.md)
- [球员能力与 GRF 的 22 项 PlayerStat 对齐](grf/grf-player-attributes.md)
- [GRF 比赛阶段、完整名单与通用换人设计](grf/grf-match-lifecycle.md)
- [GRF 的足球领域模型与基本事实采集草案](grf/grf-domain-and-facts.md)
- [GRF 重构实施计划与三份设计的联合审计](grf/grf-refactor-implementation-plan.md)

## 比赛记录与统计

- [球场类型设计 · 第四版](statistics/match-field-types.md)
- [从比赛记录构造赛后统计](statistics/match-statistics.md)
- [GRF 比赛统计重构草案与交接](statistics/grf-statistics-refactor.md)
- [在 GRF 内用 C++ 完成单场统计](statistics/grf-cpp-statistics.md)

## 许可

- [Google Research Football](licenses/google-research-football.md) · [Apache 2.0](licenses/Apache-2.0.txt)
