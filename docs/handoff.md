# 足球俱乐部执教游戏交接

更新于 2026-12-31。项目位于 `D:/2026autumn/software_making/football`。先读 [AGENTS.md](../AGENTS.md) 和 [修订版课程代码审计](course-code-audit.md)。[文档目录](README.md) · [前端操作](frontend/frontend.md) · [后端运行](backend/scala-backend.md) · [战术 API 候选目录](tactics/tactics-api-catalog.md)

## 当前阶段与接手顺序

**Demo、课程代码审计与复审已完成，当前优先通过课程代码验收。** 进度统一看[课程验收 API 开发计划](course-api-plan.md)。P0 书面规范整改和 P1 首批业务操作均已完成。[P2 扩展计划](course-api-plan.md#3-p2-扩展计划)已完成第一阶段[轮换与出场](frontend/frontend.md#轮换与出场)和第二阶段的[球员来信、答复和承诺核验](frontend/frontend.md#球员来信与承诺)、[球队会议和赛前态度](course-api-plan.md#更衣室-dressingroom)。下一批做训练排期与时间推进预览。复杂战术和 GRF 改造留到假期。

1. **P0.1～P0.4 已通过回归。** 已统一无输入消息、[AI 任务入口](backend/ai-service.md#事务边界)和 SQL 排列，整理局部导入、会话时钟、财务资源读取与按场分组的出场记录。见[验证记录](course-api-plan.md#6-验证记录)。课程原文在项目根目录的 `../samples/samples/rules.txt`。
2. **P1 已接入战术追溯、阵容深度和排阵建议。** 「战术设置 → 版本历史」用 T05 列出保存记录，T06 比较两版，M03 [反查实际生效区间](tactics/match-plan-api.md#findmatchplanusesmessage)，单列赛前报名和待确认调整。A01 为 S01 提供位置评分，M08 复用 S01 选人。玩家在一线队锁定和采纳，比赛中心向后端请求对手名单。见[页面操作](frontend/frontend.md#阵容深度与排阵建议)和[后端规则](backend/scala-backend.md#阵容深度与排阵建议)。
3. **P2 已接入轮换与出场。** 一线队可查看近期用人和搭档时间，查询逐场报名、队籍与体能。[更衣室](overview/dressing-room.md)复用队籍、体能和逐场数据核对出场诉求。玩家可以明确答复，比赛结算会核验承诺并改变球员对教练的关系分。球队会议可以集中处理个人出场诉求。赛前态度可查看计算依据，尚未接入 GRF。
4. **后续玩法候选。** 保留姆伯莫过早出球诊断、保级开局的完整玩法评审、指定接球人与空间条件和训练熟练度。下面的历史案例提供复现线索，不要求重录视频或立即重构引擎。

### 课程思想与统计口径

用户强调，类型表达世界的基本概念，API 表达能对这些概念执行的操作。先用两个理应得到不同结果的足球局面检验类型能否区分，再追踪数据如何参与模拟、规则、查询和玩家决策。操作少可能提示类型拆分过细或业务操作缺失，也可能已有跨服务复用。不要为每个字段或枚举分支建接口。

- [战术 API 设计稿](tactics/tactics-api-design.md#接口规模怎么算)记录课堂提过 2～3 倍。`rules.txt` 未给出明确倍数、统计范围或评分算法。复审以比例定位疑点，不按比例分派数量。战术目录的 71 项现含 10 个公开消息、1 个页面操作、35 项扩展、25 项研究候选。
- 审计基线为 126 个非 DTO 顶层类型、52 个顶层 DTO、113 个消息文件。61 个内部消息含 12 个初始化消息。52 条公开路由均有同服务前端调用器，其中 44 个在生产源码找到直接实例化。报告第 1 节列分服务口径，第 4 节解释另外 8 项，第 6 节附只读复算脚本。公开接口适用课程第 33、48、49 条，内部消息不必暴露给浏览器。
- 会议接入后共有 128 个非 DTO 顶层类型、69 个顶层 DTO、132 个业务消息，其中 66 个内部、66 个公开。66 个前端调用器中有 59 个已在生产源码直接实例化。见[最新复算](course-api-plan.md#6-验证记录)。

### 复审后保留的设计判断

| 领域 | 已核实的事实与边界 |
| --- | --- |
| 球员 | `AthleteAttributes` 的 22 项键经 Scala、Python、C++ 全部传入 GRF。当前分支场上代码按枚举名直接调用 `GetStat` 命中 17 项，未命中头球、韧性、进攻站位、防守站位和视野。门将改动 `22aa5ea` 移除了旧公式中后两项的直接读取。间接筛选和场外用途另算，能力页星号说明待核对。`AthleteTrait` 四种个人习惯尚未传入，教练指令另走 `directives`。 |
| 更衣室 | 同队每个方向只保存一个 −100 至 +100 的分数。低体能且对同训队友评分低的球员可能早退。来信答复、承诺结果和长期未回应会改变球员对教练的评分。自由私聊保留原文，不自动改分。传球选择尚未接入。 |
| 比赛 | 用户确认保留 [GRF 统计分工](statistics/grf-cpp-statistics.md)。C++ 计算，Python 传输，Scala 校验正式赛果、事件和报名并保存 JSON 明细，前端分析。单场直塞和传球筛选已可用。若以后生涯规则消费统计，再为所需字段建模。 |
| 训练 | `GetTrainingSessions` 返回计划和实际结算记录，[训练历史](../frontend/src/pages/training/components/TrainingHistory.tsx#L52)已展示前四条体能变化。三类战术课基础消耗相同可以成立。人员集合和位置集合不足以证明谁练过哪个位置，专项熟练度属于新需求。 |

### 版本与验证记录

- 主仓库功能基线 `27e6421`，GRF 子模块 `a5670d4`。2026-12-30 只读核对 GitHub `origin/main` 仍为 `27e6421`。审计初稿 `45cd88c` 和复审 `964df05` 已在本地 `main` 提交。此前自动审批拒绝向默认分支发布报告，理由是需要针对这份报告的明确发布授权。后续推送会包含这些本地提交，接手时复核授权与远端状态。
- 工作区已有用户修改，涉及 `.gitignore`、球员与导入源码、前端和文档等。先核对 `git status`、暂存区和子模块，按路径提交自己的修改。录屏、配音、成片、数据库和凭据留在本地。
- 审计时前端 67 项测试及两组 TypeScript 检查通过。复审另核对 GRF 源码、报告链接和统计脚本，未重跑 Scala 编译、完整回归、浏览器联调或 GRF 仿真。后续改代码再按本文末尾的验证步骤执行。

## 已完成的课程 Demo

本机成片为 `demo/比赛录制/边线——足球教练模拟器.mp4`，时长 3 分 46.1 秒，配套字幕为同目录 `足球教练模拟器 - 比赛与赛后复盘 - 配音更新版.srt`。内容包括左路进攻布置、更衣室与姆伯莫的两轮私聊、水晶宫对曼联比赛和赛后复盘。比赛画面从 02:30.2 到 02:56.4，铺垫从约 02:24 的更衣室静音段开始。[三分钟分镜](overview/demo-3min.md)与下文站位是历史参考。

### 曼联转换进攻的候选起点

录制准备时的曼联战术第 4 版有两组指令。第一组是「进攻转换时，B 费多尝试直塞」。第二组是「当 B 费持球时，库尼亚积极前插打身后，中锋回撤接应，右边锋拉开宽度」。换边后先检查「拉开宽度」绑定的槽位。此版绑定 `s9`，该槽位已移到左侧。若要展示右边锋拉宽，先在草稿中核对实际执行人，再重新试跑。

- 在一线队核对人选。离线试跑按 `s0` 到 `s10` 依次使用拉门斯、利桑德罗·马丁内斯、马奎尔、约罗、海文、B 费、阿马德、芒特、姆伯莫、库尼亚、舍什科。首发和战术版本分别管理。
- 在「战术设置 → 战术演练」选平局、转换进攻，点「还原站位」。从静止起点只移动两人，让 8 号 B 费在中圈偏左的本方半场持球，10 号库尼亚在刚过中线的左肋。以己方底线向前、左边线向右各计 0–100，坐标分别为 `(41, 41)`、`(54, 28)`。其余球员和陪练保持原位。可用方向键微调，按住 Shift 每次移动 5 格。
- **历史离线参考。** 用开局能力、上述第 4 版战术和种子 42 在独立 GRF 环境各跑两次。当前战术下 B 费约 0.37 秒出球，库尼亚约 1.5 秒控球。第 6 秒库尼亚相对起点前移 26.5 米，关掉个人指令后为 0.3 米。这个数值是球员的纵向位移。起点稍变就可能换一条球路，复测时以页面实测为准。
- **键盘备用起点。** 若鼠标难以对齐，从第 4 版还原站位。按住 Shift，用方向键将 B 费向上两次、向左一次，库尼亚向上三次、向右三次，分别到 `(39, 45)`、`(54.5, 27)`。确认 B 费持球。离线试跑第 3 秒，库尼亚在当前战术下前移 4.5 米，无个人指令时回退 4.2 米。

## 生涯日历

[操作说明](frontend/frontend.md#游戏时间与继续)。私聊每轮 3 分钟，成功演练 5 分钟，预算申请 15 分钟，询价或报价每轮 20 分钟。到本队开球时先完成比赛。聊天记录显示这轮开始的游戏时间，旧记录不改写。

## 战术演练已接入 GRF

战术板、演练与比赛回放已缩小球员圆点，保留较大的拖动范围。[一线队号码](frontend/frontend.md#一线队号码)跟随球员，曼联 B 费 8 号、库尼亚 10 号、芒特 7 号、姆伯莫 19 号。名单中的星号表示游戏分配的号码。

「战术设置 → 战术演练」支持当前版本和未保存草稿。T43 为教练指令找一个起点，也可从「局面推演」带入条件。点「运行演练」后，T71 通过比赛服务在独立的 GRF 实例中推演最多 8 秒的运动战。球员自主跑动，传球可能被拦截。前端播放 22 人和球的采样帧，可暂停、拖动双方球员并重新指定持球人。演练接口不调用模型，不保存试排。页面在成功试跑后单独推进生涯日历，重播不再计时。

建议先试 B 费持球的转换进攻，再切到「无个人指令」用同一站位和种子对照锋线纵向移动。回撤只想用于阵地战时，在指令里写明阶段。演练沿用正式比赛的指令语义。参见[操作和录制示例](frontend/frontend.md#战术演练)、[接口契约](tactics/tactics-api-design.md#战术演练接口)和[独立演练环境](backend/scala-backend.md#战术演练环境)。本机演练用 touchline-grf-rehearsal，已有比赛沿用 touchline-grf-behind。

## 共享 AI 服务已就绪

[调用示例、配置与事务边界](backend/ai-service.md)。后端 ai 模块提供 GenerateTextMessage 和 GenerateStructuredMessage，未注册通用 HTTP 路由。战术助教将玩家原话翻译成战术类型，翻译和复核默认使用 `gpt-6.3-astra`，可用 `FOOTBALL_AI_TACTICS_MODEL` 覆盖。董事会追加预算、卖方谈判等通用任务默认使用 `gpt-6-luna`，可用 `FOOTBALL_AI_MODEL` 覆盖。模型设置在服务首次调用时读取。以上请求通过 DeferredRoute 在两次短事务之间推理。用户指定 Astra 用于游戏内战术翻译和复核，项目开发由当前助手直接完成。

### 战术助教分项采纳

T51 从 Scala 类型生成[九种动作的能力说明](tactics/coach-tactics.md#助教怎样判断一项要求能否表达)。可用「中锋回撤接应」验证无球跑位，再用「防守时回撤保护中卫」验证防守落位的边界。

T51 仍用 `POST /api/translatecoachtactic`，前后端须一起更新。响应为 `{at, items}`，每项含原话和对应结果，详见[翻译契约与自动复核](tactics/coach-tactics.md#codex-的职责)。错误和疑似误拒最多集中复核一次。教练可以只勾选部分提案，未采纳的原话留在输入框。对照[曼联多项指令示例](tactics/natural-language-to-match.md#为什么一条翻译请求能表达多条指令)演示。局面推演、检查草稿与采纳都不写入生涯，存档与引擎协议保持不变。

## 功能现状与后续候选

参见[原始功能计划](overview/football-club-feature-plan.md)和[前端现状与运行方式](frontend/frontend.md)。转会中心、战术板、自然语言助教与 GRF 演练均已接入。下面按功能分组列出可用能力和后续候选，开发顺序见文首。

### 页面与功能清单

| 导航分组 | 已有能力 | 待补展示 |
| --- | --- | --- |
| 教练办公室 | 注册、选队、存档、目标、近期战绩、赛程和积分 | 工作台、新闻与收件箱、保级分差、下一步可操作的任务 |
| 球队管理 · 一线队 | 球衣号、首发、替补、位置、体能、22 项能力、阵容深度、锁定首发、排阵建议、轮换与共同在场时间 | 球员档案、能力雷达图、同位置对比 |
| 球队管理 · 战术板 | 拖动摆阵、位置职责、4-3-3 和 4-2-3-1 预设、Codex 分项提案与确认、局面推演、GRF 演练对照、保存与本场预览。后端和 GRF 支持 16 项参数、9 种行为 | 逐条收藏、评价与复用 |
| 球队管理 · 训练与更衣室 | 安排训练、恢复、每课体能变化、Codex 私聊、谈话记录、球员来信、出场承诺、关系分、球员动态、会议纪要和赛前态度 | 展开每课完整明细、战术合练覆盖、场上投入反馈。个人专项熟练度尚未建模 |
| 转会中心 | 本队阵容深度、五大联赛市场搜索、按联赛、球队与位置筛选、能力和参考身价排序、董事会追加预算、卖方询价和还价、收支流水、关注名单、对比、签入及转出 | 球探推荐、动态估值、合同谈判待做 |
| 比赛中心 | 后端推荐对手名单、双方报名、GRF 二维直播与回放、分段推进、临场换人与改阵、进球球网反馈、赛后球队和球员统计、直塞目标与结果、射门与传球箭头、热力图 | 突出临场决策、关键事件跳转、进球回看与集锦、球员评分、全场最佳、赛后新闻 |
| 联赛中心 | 已有赛程、赛果与积分查询 | 完整积分榜、各队赛果、射手榜和助攻榜。先核对简赛与详赛的个人数据，缺失项标注覆盖范围 |
| 长期生涯 | 已有赛季与历史版本基础，后端有跨赛季测试 | 赛季回顾和历史记录入口。合同、续约、青训、成长和复杂赛季交接待后续评审 |

### 财务与转会

**财务系统已接入。** 见[数据来源和预算规则](overview/club-finances.md)。20 队已导入营收、员工成本、税前损益与夏窗收支。转会中心可看拨款、筛选预算内球员、预览成交余额、查流水。曼联开局可用 €76,557,800。无参考身价球员按基准价 €1m 计算。卖方 80% 可再投资，后端校验买方预算。旧转会不追溯。每队每预算年度可申请一次追加资金，回信和协商结果随版本保存。

**五大联赛转会市场。** 当前 GRF22 英超开局含 96 支球队、2,991 名球员。新增 76 队仅参与转会，无额外赛程。现有该开局的存档首次启动新版后端时自动增加 MarketExpanded 版本，刷新页面即可。原有版本保留旧名单。新生涯从版本 0 即含五大联赛球员。详见[数据与预算](overview/club-finances.md)。

**转会中心已接入。** [页面](../frontend/src/pages/transfers/index.tsx)位于 `#/transfers`。按同一生涯版本读取球队和报名名单，批量读取球员。关注名单以生涯和球队为单位保存在浏览器。确认后直接变更归属，名单变化会重置首发草稿。比赛中禁止转会，前端和[后端](../backend/src/main/scala/services/squad/api/TransferAthleteMessage.scala#L44)均限制原队至少保留 11 人。当前没有转会窗口日期限制。

**参考身价** 来自 minmaxer 的 [Transfermarkt Player Market Values (Nov 2026)](https://www.kaggle.com/datasets/minmaxer/transfermarkt-player-market-values-2026-11) v1，按 [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/) 署名。2026-11-19 快照覆盖五大联赛，按开局球队及规范化姓名或别名匹配，保留 Transfermarkt ID、欧元金额和单人估值日期。全市场 2394/2991，英超 522/625，曼联 27/33。未匹配或无身价的球员显示“暂无估值”。页面按稳定球员 ID 查表，转会后仍可显示。签入按协议价结算，转出按参考价结算。

重建时将上述 Kaggle 原始压缩包存为 `backend/data/import/transfermarkt-2026-11.zip`，同目录准备 `individual-opening.json`，在项目根目录执行 `python3 backend/tools/build_market_values.py`。生成的 [映射表](../frontend/src/pages/transfers/marketValues.json) 随前端提交。更新赛季时重核球队、别名和映射，避免将不同球员合并。

独立英超测试库中用曼联签入阿森纳的 B. Saka，核对原队移除、刷新后可排首发、再转回原队。接入身价后复测 D. Rice 签入和转出，核对身价与估值日期，前端 27 项测试与生产构建通过。后续可沿用[能力名称](../frontend/src/ui/career/abilityLabels.ts)与转会对比完善一线队球员档案。

### 战术版本与比赛应用

战术页参考[实际使用 GRF 条件指令](tactics/grf-directives.md)。完整保存时保留已有 entries 和 16 项参数。个人指令跟球员，位置指令由接替者继承。保存方案后还要应用到比赛，临场需等窗口确认。讲解用的回放画线、摆棋与正式改阵分开。

## 后续玩法候选　姆伯莫前方有空当却过早出球

用户观察到 B 费给库尼亚的线路受阻后改传姆伯莫。改传合理，待查的是姆伯莫前方开阔却立即传向中路，随后丢失球权。原演练没有保存完整起点和逐候选评分。相近站位下复现了一脚向内传球，增加「多尝试盘带」后轨迹相同，但队友接到了球。原回合丢球的原因仍未确定。

**排查线索。** 第 4 版无球配合以 B 费持球为条件，未给姆伯莫单独配置接球后的持球动作。GRF 在预计距接球不足 1 秒时就可能选动作，教练持球偏好要等引擎确认控球人。原生位置评分只向前检查约 4 米处半径 5 米的空间，边路球员接近球门的权重为 5，前方空间为 0.4。参见 GRF 子模块 `third_party/gfootball_engine/src/onthepitch` 下的 [Player::_CalculateTacticalSituation](https://github.com/mengguangxuan/football/blob/fe3fba91bf0d3b7a77c99f0f5d49e60ef8e51a0e/third_party/gfootball_engine/src/onthepitch/player/player.cpp#L507-L535) 和 [GetOnTheBallCommands](https://github.com/mengguangxuan/football/blob/fe3fba91bf0d3b7a77c99f0f5d49e60ef8e51a0e/third_party/gfootball_engine/src/onthepitch/player/controller/elizacontroller.cpp#L842-L1057)。

- [ ] 先用[独立演练入口](../backend/tools/grf_rehearsal.py)固定双方位置、速度、首发、指令和种子。记录预计接球、确认控球、盘带偏好生效、传球指令进入队列与实际触球的时刻，以及候选对象、拦截风险和传球阈值，区分过早决策与评分偏差。
- [ ] 对照前方开阔、迎面受压、中路队友明显占优三种局面，分别开关盘带偏好。评估带球推进数秒后的空间收益和接球前决策时机。验收时观察推进距离、出球时机与丢球风险，保留合理的一脚传球和受阻时的其他选择。

## 后续玩法候选　评审游戏性与核心玩法循环

- [ ] 以曼联保级开局走完赛前、比赛、中场、赛后到下一轮，记录玩家每一步的目标、取舍、反馈，以及继续下一轮的理由。优先评估保级分差与关键赛程、中场调整依据、赛后新闻和更衣室反应。用已有积分、比赛和用人记录验证反馈，再换争冠队检查是否通用。

## 后续玩法候选　用传球和空间关系表达战术

- [ ] 重构 Rule 和 Instruction 前，先列出教练原话与反例，区分执行人、当前持球人和希望找到的接球人。验证作用对象与动作的合法组合，保留个人、具体阵型位置和位置类别的不同继承方式。
- [ ] 区分阵型职责、球员实时位置与预计接球落点。尝试用传球起点、接球对象和相对球门、防线、球或队友的空间条件组合表达传中、转移、直塞和倒三角。允许多个条件同时成立，区分接球人起跑时的位置与球的落点。验证同一套条件能否复用于跑位和防守。
- [ ] Scala 编译偏好，GRF 按候选接球人与落点调整评分，自行选择短传、长传或高球。保留风险、越位和替代传球判断。用「后卫优先找 B 费」和「B 费给库尼亚传身后」做有无偏好的对照。另行评估「后场断球后的第一脚」所需的事件记忆。
- [ ] 重构时同步评估旧方案和比赛快照、预览、引擎协议和回放证据。复用已加入的[翻译回归测试](../backend/src/test/scala/services/tactics/TranslationTest.scala)，检查分组采纳、阵地战传中和防守回撤的能力边界。

## 当前进展　独立战术服务

2026-12-25 新增[战术 API 总体设计](tactics/tactics-api-design.md)和[逐项消息目录](tactics/tactics-api-catalog.md)。首期四条战术查询与一条比赛查询已接入「战术设置 → 战术助教」。加入[版本历史](frontend/frontend.md#战术版本历史)后，战术服务有 10 条前端路由与 2 条内部消息。演示和报告参见[自然语言到赛场的数据通路](tactics/natural-language-to-match.md)。

后续接口评审参考[战术方案的保存与预览](tactics/tactics-api.md)和[本场预览与应用](tactics/match-plan-api.md)。[教练战术工作流](tactics/coach-tactics.md)补充逐条翻译、多条共用、赛后收藏和评价。保存接口已改为传 proposal，完整草稿必须包含 16 项球队参数及 entries。版本由后端分配，旧存档读取格式不变。翻译通过共享 AI 服务生成只读候选，须教练确认后采纳。T30 的 engineVerified 当前为 false。逐条收藏和评价仍待实现。

新增 [GRF 指令协议](tactics/grf-directive-protocol.md)、[球员决策与多人跑动分配](tactics/grf-directive-execution.md)、[固定局面与续跑验收](tactics/grf-directive-checks.md)。[实际调用与诊断](tactics/grf-directives.md)覆盖协议 15、快照 12、九种动作。本机 WSL 下正式比赛和演练的解释器分别位于 `~/touchline-grf-behind/venv/bin/python` 和 `~/touchline-grf-rehearsal/venv/bin/python`。旧在途比赛继续用原构建。

经理协议 15。[tactics](../backend/src/main/scala/services/tactics) 负责默认阵型、规则类型、校验和版本存储。战术服务的公开消息由 [TacticRoutes](../backend/src/main/scala/services/tactics/routes/TacticRoutes.scala) 注册，路径不变，Tactic 新增 entries。比赛和训练用 GetTacticMessage 读取指定版本，比赛服务保留报名、临场确认和 GRF 执行。[战术字段与调用方式](backend/scala-backend.md#战术数据)覆盖 16 项 GRF 参数。前端仍只编辑两项。运行前按[引擎说明](grf/grf-manager-status.md)重建。后续设计与支持范围见[教练战术系统设计概述](tactics/tactics-system.md)。已完成 [CLang 两端解析与表达能力审查](tactics/clang-tactics-audit.md)。[Scala 战术类型审查](tactics/tactics-type-design.md)汇总 HELIOS、RoboTeam Twente、B-Human 和 Open Football 的设计取舍与跨场景反例。

[课程版战术类型](tactics/tactics-v1-types.md)已独立实现，入口为 [TacticalDirectives](../backend/src/main/scala/services/tactics/objects/directives/TacticalDirectives.scala)。阵型、比赛报名、在场状态和战术训练已统一使用 FormationPositionId，JSON 仍为字符串。条件指令和跑动人数上限已接入 Tactic、API、存档和 GRF，[战术板](../frontend/src/pages/tactics/components/SlotEditor.tsx)支持拖动、职责选择、切换阵型和还原。新增条目统一从战术助教输入自然语言，旧双人配合作为普通条目保留，可移除。[局面推演](frontend/frontend.md#局面推演)可切换比分、球权、攻防阶段、持球状态和球区，逐人填写离球距离，场上显示有效倾向，列表解释每条规则。保存后能按本场名单预览执行人。通用条目编辑器尚未实现。

## 上一阶段　全队动态站位与防守回收

引擎更新至 `f63ee4f`。十名外场球员按原角色分配站位，限制无球接应和第二人逼抢，失球权后分层回收。见[阵型对照与测试范围](grf/grf-manager-status.md)。需重建引擎并让后端使用新构建开新比赛。旧存档中的曼联 0:6 考文垂不变，同种子从开球重跑，单改门将球路时为 2:2，加入阵型修改后为 0:1。下一步应覆盖不同阵型、实力差及少打一人时的防线和进攻空间。

## 上一阶段　门将球路预测已修正

引擎已更新至 `c99b955`。查看[球路与扑救对照](grf/grf-manager-status.md)了解独立来球验证、七场统计和快照限制。原场次从开球重跑为 2:2，旧档 0:6 保持不变。分别保留起脚前局面进行诊断，第四、第五球均可扑出。后续重点是未决射门、实际扑救归类、远射和争顶样本。旧报告、旧在途比赛和新开比赛注意区分构建。下方原始复现步骤可用于查旧构建。

## 历史基线　曼联 0:6 考文垂

**进球落点采集和赛后展示已完成，尚未改动门将 AI、碰撞或射门数值。** 用户关注曼联对考文垂 0:6 是否暴露门将问题，以及比赛中球员扎堆、阵型松散。若用户让继续，优先复查第 4、5 个失球的扑救过程。现有证据不足以认定穿模或门将失误。

- 主仓库 `main` 的功能基线为 [7f3dda7](https://github.com/mengguangxuan/Football_club/commit/7f3dda74c8035df44388e18243152662ee57f94e)，GRF Fork `master` 为 [2b6389b](https://github.com/mengguangxuan/football/commit/2b6389b73e1de18c78574c10328f2280784c31f7)，均已推送并核对。协议 13、快照 11、报告结构 9、规则 11。旧在途比赛需用原程序和构建续跑。旧报告没有落点，页面不补造。
- 用户习惯简短中文回复，打开前端用脚本和默认浏览器，不用 Computer Use。保留已有的 `.gitignore`、`backend/src/main/scala/services/athlete/objects/athlete/Athlete.scala` 修改及未跟踪的 `picture/`。新上下文先检查两个仓库状态。
- 这轮 GRF 测试 32 项、前端测试 22 项、前端构建、Scala 编译、`GrfWireTest` 和 `FootballBackendSmoke` 均通过。用实际报告渲染验证了六个进球和球员姓名。

### 如何复现

1. 本机[赛后速览](http://127.0.0.1:15323/demo.html)已打开，后端端口 18323。选中进球可看落点和门将位置，页面可导出 JSON。服务或会话过期后链接可能失效。独立测试库为 `backend/target/goals-demo-xE88a6/test.sqlite3`，场次 `pl-man-utd-coventry`，种子 `185973781`，开球版本 4，完赛版本 6。库里有多个生涯，同场次查询须同时匹配 world_id、match_id 和 revision。
2. 本机从项目根目录运行 `node backend/target/goals-demo.mjs` 可在端口空闲时重新生成演示。它依赖已有前后端构建及 `backend/target/frontend-refactor-48392.sqlite3`，运行后等待日志出现 5400000 毫秒，再执行 `Start-Process 'http://127.0.0.1:15323/demo.html'`。这些 target 文件是本机临时产物，未提交。如缺失，参照[引擎构建与运行说明](grf/grf-manager-status.md)、[后端说明](backend/scala-backend.md)及[前端说明](frontend/frontend.md)新开测试生涯，无法保证重现同一比分。
3. 本机 WSL 发行版为 `Ubuntu-24.04`，`FOOTBALL_GRF_PYTHON=/home/mengguangxuan/touchline-grf-goals/venv/bin/python`。重建时可用 `GRF_DEPENDENCY_PYTHON=$HOME/touchline-grf/venv/bin/python` 复用已有依赖。Windows 上 sbt 未加入 PATH，可从 backend 用 JDK 21 和 `target/relationship-check/sbt-launch-1.12.2.jar`。相关本地诊断脚本在 `backend/target/`，包括 `seedcheck.py`、`goaltrace.py` 和 `goals.py`，内含旧演示库路径，用前核对。

### 已核实的事实

这场用旧测试存档，双方首发对应位置 22 项能力逐项相同。新开局库 `backend/data/football-grf22.sqlite3` 已接入[个人初始能力估算](overview/initial-player-ratings.md)。先用旧档控制变量，再用新档查强弱队差异。原种子复现 0:6，曼联 16 射 2 正，考文垂 17 射 7 正。加入采集后 33 次射门明细和原有双方统计保持一致。

另用种子 1～12 重跑相同配置，曼联 6 胜 3 平 3 负，双方 431 射、98 次记录为射正、73 球，场均 6.08 球。射正转化率约 74.5%，但报告的射正与扑救覆盖为 partial。先核对未决射门、门将触球与扑救归类，不能把这个比例直接解释为门将真实漏扑率。

| 进球时钟 | 进球球员 | 球门横向偏移 | 球心过线高度 | 最近水平距离 | 最近时球高 |
|---|---|---:|---:|---:|---:|
| 10:06 | F. Onyeka | −3.56 | 0.96 | 1.35 | 0.95 |
| 25:15 | V. Torp | −2.57 | 1.93 | 0.61 | 1.64 |
| 37:40 | S. Cherif | −3.36 | 1.17 | 1.25 | 1.15 |
| **50:58** | **E. Simms** | **+0.75** | **1.74** | **0.29** | **1.62** |
| **51:34** | **S. Cherif** | **+2.41** | **1.60** | **0.29** | **1.57** |
| 66:37 | V. Torp | −2.19 | 2.10 | 1.85 | 2.10 |

单位均为米，进攻方正对球门，左负右正。球门宽 7.4 米、高 2.5 米。过线位置取球心穿过引擎判定面时的交点。另按每 10 毫秒物理步采集球与门将位置的最小水平距离及当时球高。两个时刻不同，水平距离也不代表球到手套或躯干表面的距离。

### 若继续排查旧场次

- 第 4 球从物理步 107954 到 108010，第 5 球从 109238 到 109294。可拿同场约 24 分钟 Torp 被拨出的射门（起脚步 50810）作对照。检查门将何时决定扑救、选中哪个动画、预定触球帧、实际身体部位与球的位置、碰撞是否被过滤。先加诊断并保持固定种子结果，再决定是否修改规则。
- GRF 源码根为 `backend/football/third_party/gfootball_engine/src/`。从 `onthepitch/player/controller/strategies/offtheball/goalie_default.cpp`、`onthepitch/player/humanoid/humanoid.cpp` 的 `e_FunctionType_Deflect` 和 `onthepitch/match.cpp` 的 `CheckBallCollisions` 查起。进球数据走 `CheckForGoal → RecordGoal`，`manager.cpp` 中的 `SampleKeeper` 记录最近距离，`manager_shots.hpp` 保存续跑状态，`manager_bindings.hpp` 导出 `statistics.goalCrossings`。前端见 [readReport.ts](../frontend/src/pages/matchAnalysis/functions/readReport.ts) 和 [GoalMap.tsx](../frontend/src/pages/matchAnalysis/components/GoalMap.tsx)。
- 另一条待查线是位置纪律。开球坐标与动态阵型纵深已分开（主仓库 `8a840fc`），但第 2 分钟马奎尔仍前插到禁区附近，两中卫纵向一度相差约 46 米。检查 `TeamAIController::CalculateDynamicRoles` 的距离分配、接应与补位。尚未证明某一机制是主因。用户希望以短期执教和团队训练为主，训练配合尚未实现，暂未进入长期球员成长设计。

## 项目概况

玩家扮演足球俱乐部主教练，负责选队、阵容、训练、战术、临场指挥、赛后复盘和更衣室。引援、合同及多赛季经营是长期方向。详见[功能计划](overview/football-club-feature-plan.md)和[世界类型设计](overview/football-world-types.md)，其中包含尚未实现的目标。

| 层次 | 当前实现与入口 |
| --- | --- |
| 后端 | Scala 3、Cats Effect、Circe、SQLite。11 个面向浏览器的服务和内部 AI 服务同进程运行，`system` 负责路由、事务和基础设施。[总入口](../backend/src/main/scala/services/system/Main.scala) · [后端重构记录](backend/backend-refactor-status.md) |
| 前端 | React、TypeScript、Tailwind、Vite。[路由](../frontend/src/router.tsx)组织 11 个页面（含转会中心），共用[生涯布局](../frontend/src/layouts/CareerLayout.tsx)。[运行说明](frontend/frontend.md) |
| 比赛引擎 | GRF 的 C++ 经理模式负责模拟和统计，Python 负责通信，Scala 负责比赛编排与持久化。[GRF 状态及复测](grf/grf-manager-status.md) |

### 服务和时间轴

- `accounts` 管账号、会话和选队，`career` 管开局和生涯创建，`timeline` 管版本与事件，`competition` 管赛季和积分。
- `athlete` 管球员身份、22 项能力和身体状态，`squad` 管球队、教练任职及球员归属，`finance` 管预算和转会流水，`tactics` 管战术版本，`matches` 管比赛和战术生效记录，`training` 管训练，`dressingroom` 管谈话、关系和行动规则。
- `ai` 提供通用文本和结构化输出，供战术助教、私聊和财务谈判使用，不开放浏览器通用 AI 接口。
- 各服务保存自己负责的事实和历史。跨服务调用所属服务的 API 消息及 `plan(connection)`，同一业务共用连接和事务。课程允许公开 Table，项目约定更严格，Table 只在所属服务内部复用。不要恢复聚合全世界的 `CareerState` 或 `GetWorld`。
- 前端用 `ReadAt` 固定读取坐标，写入携带 `expectedRevision` 和 `operationId`，以回执版本刷新。结果不明时重试原请求，冲突时重新读取。世界日历与比赛内部时钟分开。[写入处理](../frontend/src/layouts/useWorldWrite.ts) · [日历推进](../frontend/src/layouts/advanceCalendar.ts)

### 比赛、回放与统计

- 已接通双方报名、赛前调整、死球窗口、中场、通用换人和断点续跑。阶段以引擎返回为准，待执行计划与实际出场分开。前端可编辑站位、防守宽度和进攻纵深，保存版本后可在比赛中心应用。
- **回放与统计独立。** 回放默认关闭，只记录渲染所需的时钟、球和球员位置等信息。关掉回放仍可得到详赛报告。简赛只有结果。
- GRF 在 C++ 侧检查统计内部一致性。Scala 只保留一个 [MatchReport](../backend/src/main/scala/services/matches/objects/apiTypes/MatchReport.scala) 承载报告。复盘按同一版本读取比赛和报告，按冻结报名表的 `side + squadIndex` 定位球员，区分未上场和零毫秒出场。当前报告结构 9、规则 11。关键传球、助攻等已有部分覆盖，具体看 `statistics.coverage`。[前端解析](../frontend/src/pages/matchAnalysis/functions/readReport.ts) · [统计分工](statistics/grf-cpp-statistics.md)
- 引擎源码在子模块 `backend/football`，当前主仓库指针为 `a5670d4`。改 C++ 时先在 [GRF Fork](https://github.com/mengguangxuan/football) 验证并推送 `origin/master`，随后更新主仓库子模块指针。Google 上游仅供参考。

## 前端重构和课程规范

以下 1、2 两项数字记录重构当时的规模。会议接入后有 11 个前端服务目录、66 个 API 调用器、134 个对象文件和 103 个 TSX 文件。历史基线见[课程审计](course-code-audit.md)。

1. [58c43b2](https://github.com/mengguangxuan/Football_club/commit/58c43b2) 完成服务和对象对齐。[apis](../frontend/src/apis) 和 [objects](../frontend/src/objects) 平级，按九个服务划分，41 个浏览器调用器、88 个同名对象文件。请求、令牌等通用逻辑归 [system](../frontend/src/system)。
2. [f730340](https://github.com/mengguangxuan/Football_club/commit/f730340) 完成组件拆分。登录、注册、选队、总览、一线队、战术、训练、更衣室、比赛中心和复盘均在 [pages](../frontend/src/pages) 下。复查全部 58 个 TSX 文件，最长 98 行。用户希望每个组件尽量不超过 100 行。按职责把页面骨架、组件、状态、纯函数和局部类型分开，共享目录只放确实复用的内容。
3. [前端审计与重构方案](frontend/frontend-refactor-audit.md) 记录设计理由和统计口径，其中旧路径和迁移前问题属于历史基线。当前功能以源码和[前端说明](frontend/frontend.md)为准。

### 为什么 athlete 后端有 13 个 API，前端只有 2 个

课程第 20、33、48、49 条区分服务间消息和浏览器接口。**第 49 条明确规定，仅供后端使用且未注册到 routes 的内部 API 无需前端调用文件。** 示例中的 user 和 books 分别有 5、9 个消息，都注册了路由。图书服务也会调用用户服务的权限检查消息。同一消息可有两类调用方。

[球员路由](../backend/src/main/scala/services/athlete/routes/AthleteRoutes.scala)公开 `GetAthletes` 和 `GetConditionHistory`。其余 11 个消息用于初始化、注册、校验、可用性、位置评分、训练效果和比赛疲劳等后端工作。球员的公开发言由更衣室规则产生，前端通过 [timeline/GetAthleteActionsApi](../frontend/src/apis/timeline/GetAthleteActionsApi.ts) 查询。教练发起的私聊已接入 Codex，球员主动反应仍用本地规则。

### 转会的实际通路

[TransferAthleteApi.ts](../frontend/src/apis/squad/TransferAthleteApi.ts) → [SquadRoutes.scala](../backend/src/main/scala/services/squad/routes/SquadRoutes.scala) → [TransferAthleteMessage.scala](../backend/src/main/scala/services/squad/api/TransferAthleteMessage.scala)。

- 前端请求为 `write、athleteId、teamId`，其中 `teamId` 是目标球队。后端检查球员、目标队、进行中的比赛和归属冲突，结束旧归属、建立新 `SquadMembership`，写入 `AthleteTransferred` 事件。归属变化由 `squad` 管理，球员 ID 保持稳定。
- **签入和转出均已从转会中心调用。** 前后端均限制交易必须涉及玩家执教球队。财务服务负责转会费结算。签入前通过 finance 的 NegotiateTransferMessage 先询价再报价，按卖方接受的最新协议价结算。转出仍按参考身价结算。合同待做。

### 哪些调用器还没有界面引用

球员来信接入后对 `frontend/src` 排除 `apis/` 再检索，以下 7 个调用器未发现直接实例化。这个清单用于定位待核实的入口，部分功能可能已由其他业务路径间接完成。

| 服务 | 调用器 |
| --- | --- |
| career | `CreateWorldApi` |
| competition | `AddSeasonApi`、`GetSeasonApi` |
| matches | `GetMatchPlayersApi`、`ScheduleMatchApi` |
| squad | `AppointCoachApi` |
| timeline | `GetRevisionPageApi` |

[审计报告](course-code-audit.md)第 4 节逐项记录替代路径和候选用途。[版本对比](../frontend/src/pages/tactics/components/TacticComparison.tsx)已直接使用 `GetTacticApi` 读取具体版本。仅在玩家确实需要直接操作时增加页面入口。

## 本地运行与验证

- 先看[前端运行说明](frontend/frontend.md)、[后端说明](backend/scala-backend.md)和 [GRF 环境记录](grf/grf-manager-status.md)。默认前端端口 5173，后端 8080，Vite 通过 `FOOTBALL_API_TARGET` 指定代理目标。测试用 `FOOTBALL_DB_PATH` 指向独立库，避免污染现有生涯。
- 本机旧英超开局 JSON 曾因六维属性无法导入。请用 [开局生成工具](../backend/tools/build_premier_league_opening.py) 生成 `grf22-v1` 开局，导入与启动服务分别运行。上一轮独立测试库使用 20 队、625 人、250 场剩余比赛。临时测试库和构建缓存不属于仓库。
- **从小到大测试。** 先用固定输入测纯规则和编码，再测组件、服务协作，最后做真实流程。前端从 `frontend/` 执行 `npm test`、`npm run build`，涉及交互时联调本机后端。后端从 `backend/` 执行 `sbt compile` 和 `sbt "Test / runMain services.system.FootballBackendSmoke"`。仅改文档时检查内容、链接和 `git diff --check`。
- 早期前端重构时 18 项测试、生产构建和十页浏览器联调通过。新比赛验证了推进、提交及撤销换人，复盘使用已有完赛记录。前一轮另跑过完整详赛、中场换人和报告导出。不要把这些历史结果写成下一次修改后的验证结果。
- 按 [AGENTS.md](../AGENTS.md) 检查差异和暂存范围，只提交本次改动。主仓库推送到 [origin/main](https://github.com/mengguangxuan/Football_club)，核对远端提交号。用户偏好直接完成授权范围内的工作。

## 比赛射门反馈

[GrfEventMapper](../backend/src/main/scala/services/matches/utils/grf/GrfEventMapper.scala) 将 GRF 的 Shot 写入比赛时间轴，记录球队与射手。Goal 单独计分。旧场次在前端按比赛时钟和报名身份合并报告中的射门。见[射门与进球](frontend/frontend.md#射门与进球)。复盘在比赛中心选择已完场的详赛后重新进入。直塞目标和实际接球人分开统计，球队图只画射门与传球，失权保留文字。
