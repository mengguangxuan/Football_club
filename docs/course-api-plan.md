# 课程验收 API 开发计划

2026-12-31 · [项目交接](handoff.md) · [课程审计](course-code-audit.md) · [服务约定](../AGENTS.md) · [战术操作目录](tactics/tactics-api-catalog.md)

## 1. 验收顺序与统计

**当前共 132 个后端消息，128 个非 DTO 顶层类型，距两倍参考值 256 还差 124 个。** [轮换与出场](#第一批怎样验收)、[球员来信和承诺](frontend/frontend.md#球员来信与承诺)和[球队会议与赛前态度](#更衣室-dressingroom)已接入。下一批做[训练排期与时间推进预览](#训练-training)。[八个阶段](#3-p2-扩展计划)共 142 项，其中已完成 14 项，另有 11 项备选。

| 范围 | 状态 | 查阅入口 |
| --- | --- | --- |
| P0 书面规范 | 已完成 | [整改范围](#书面规范整改) · [验证记录](#6-验证记录) |
| P1 版本追溯与排阵 | 已新增 5 个消息 | [战术版本](#战术版本与比赛生效) · [阵容与推荐](#阵容与推荐) |
| P2 扩展 | 14 / 142，另有 11 项备选 | [顺序和依赖](#3-p2-扩展计划) · [按服务查候选](#按服务查候选) · [数据与取舍](#4-复用现有能力与延期范围) |

### 统计口径

课堂提出的 2～3 倍作为设计参考。本计划取下限，按全项目后端消息数估算。课程 `rules.txt` 未明确规定倍数、统计分母、是否含内部消息或是否逐服务评分。[早期战术设计](tactics/tactics-api-design.md#接口规模怎么算)还讨论过同一服务的公开接口口径，两者分开报告。

| 里程碑 | 公开 | 内部（含初始化） | 合计 | 消息 ÷ 领域类型 | 距当时的两倍 |
| --- | ---: | ---: | ---: | ---: | ---: |
| [审计基线](course-code-audit.md#1-各服务有多少类型和操作) | 52 | 61 | 113 | 0.90 | 139 |
| [P1 完成](https://github.com/mengguangxuan/Football_club/commit/f249f0205b3813fc9130a224b156f31d5c99fbce) | 56 | 62 | 118 | 0.94 | 134 |
| 仅完成原 P2 的 17 项，假设都独立实现 | 72 | 63 | 135 | 1.07 | 117 |
| P2 第一阶段完成 | 61 | 64 | 125 | 0.99 | 127 |
| P2 球员来信与承诺完成，领域类型增至 129 | 63 | 66 | 129 | 1.00 | 129 |
| P2 更衣室改为单向评分，移除两个枚举 | 63 | 66 | 129 | 1.02 | 125 |
| P2 球队会议与赛前态度 | 66 | 66 | 132 | 1.03 | 124 |
| P2 的 142 项全部独立实现，按现有 128 个类型估算 | 175 | 85 | 260 | 2.03 | 0 |

- 以 [Scala 服务目录](../backend/src/main/scala/services) 为准，排除 `system`。分母取 `objects/` 中排除 `apiTypes/` 的顶层类型，当前 128 个，另有 69 个 DTO。一个独立消息文件计一次，路由、TS 调用器、Table 方法、私有函数、枚举分支和 GRF 指标不重复计数。
- 当前 66 个内部消息含 12 个初始化消息。从 P1 末起算，P2 计划新增 116 个公开读、5 个公开写和 21 个内部消息。若排除初始化，全部落地后有 248 个。若只看公开接口则为 175 个，距 256 仍差 81 个。各服务分别列数，不要求每个服务都达到两倍。
- **每批重算缺口**。设当前非 DTO 类型为 D、实际消息为 M，距两倍还差 `max(0, 2 × D − M)`。若新增 2 个领域类型且有 3 项合并，全部主计划做完将是 257 / 130，仍差 3 个消息。备选也要有真实调用者才能进入开发。
- 原 134 项主计划加上体能历史依赖的 V05、从备选转入的 D02、来信与会议等 D07–D11 和离队或换帅时终止承诺的 D12，共 142 项。T、M、L 沿用[战术目录](tactics/tactics-api-catalog.md)编号。M03 已在 P1 实现，T06 仍是页面比较。新旧清单和交叉引用只计一次。

### 按服务查候选

| 服务 | 当前类型 | P1 末消息 | 其中公开 | P2 公开 | P2 内部 | P2 合计 | 完成后消息 | 另备 |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| [球员 athlete](#球员-athlete) | 11 | 12 | 1 | 7 | 4 | 11 | 23 | 0 |
| [阵容 squad](#阵容-squad) | 10 | 15 | 7 | 12 | 1 | 13 | 28 | 0 |
| [比赛 matches](#比赛-matches) | 28 | 24 | 13 | 26 | 5 | 31 | 55 | 1 |
| [战术 tactics](#战术-tactics) | 31 | 12 | 10 | 29 | 3 | 32 | 44 | 8 |
| [训练 training](#训练-training) | 7 | 5 | 2 | 10 | 2 | 12 | 17 | 2 |
| [赛事 competition](#赛事-competition) | 4 | 8 | 4 | 13 | 1 | 14 | 22 | 0 |
| [财务 finance](#财务-finance) | 5 | 5 | 3 | 9 | 1 | 10 | 15 | 0 |
| [更衣室 dressingroom](#更衣室-dressingroom) | 13 | 8 | 4 | 10 | 2 | 12 | 20 | 0 |
| [时间轴 timeline](#时间轴-timeline) | 4 | 10 | 4 | 3 | 2 | 5 | 15 | 0 |
| [生涯 career](#生涯-career) | 6 | 9 | 2 | 2 | 0 | 2 | 11 | 0 |
| 账号 accounts | 5 | 8 | 6 | 0 | 0 | 0 | 8 | 0 |
| 模型调用 ai | 4 | 2 | 0 | 0 | 0 | 0 | 2 | 0 |
| **合计** | **128** | **118** | **56** | **121** | **21** | **142** | **260** | **11** |

账号和模型调用沿用现有认证、会话与生成入口。没有新的身份或推理需求时不拆分接口。比赛和战术合计安排 63 项，优先围绕已保存的战术版本、名单和正式比赛事实设计，不扩写 GRF。

### 书面规范整改

| 批次 | 完成标准 | 状态 |
| --- | --- | --- |
| P0.1　无请求消息 | 第 25、26 条。公开的 ListClubs 和 14 个内部消息统一用无参消息类。前端仍发 `{}`，启动、导入、选队与市场扩充保持原行为 | [已验证](#6-验证记录) |
| P0.2　AI 调用 | 第 20、21 条。文本和结构化生成遵循统一消息入口，数据库事务内只准备任务，释放连接后才推理。返回时重新检查身份和版本，测试超时、失败和过期 | [已验证](#6-验证记录) |
| P0.3　数据访问 | 第 36、38 条。按[六个表的清单](course-code-audit.md#52-表sql-和事务)处理 8 处内联 SQL，核对 SQL 与方法顺序、参数绑定、提交和回滚 | [已验证](#6-验证记录) |
| P0.4　其余明确偏差 | 第 16、22、24 条。整理局部导入、显式读取时钟和财务资源、为按场分组的出场记录命名。按[审计第 5 节](course-code-audit.md#5-书面规范逐条核对)跟踪其余复核项 | [已验证](#6-验证记录) |

## 2. P1 首批业务操作

### 战术版本与比赛生效

| 编号及操作 | 服务与入口 | 输入 → 输出 | 复用与验收 | 状态 |
| --- | --- | --- | --- | --- |
| T05 `GetTacticHistory` | tactics 公开读 | 球队、战术 ID、分页 → 版本号、提交版本、教练、下一页 | 版本选择器读 [TacticTable](../backend/src/main/scala/services/tactics/tables/TacticTable/TacticTable.scala)。同一日历时刻可有多版，翻页不混入后续提交，错队不可见 | [已验证](#6-验证记录) |
| T06 `CompareTactics` | tactics 页面纯函数，暂不计消息 | 两份 Tactic → 阵型、参数、条目、倾向和人数上限差异 | 用已有 GetTactic 读取两版。单纯改名或重排要与有效规则改变分开。出现跨服务调用需求再提升为消息 | [已验证](#6-验证记录) |
| M03 `FindMatchPlanUses` | matches 公开读 | 球队、战术版本集合、时段 → 场次及已生效区间、待确认计划 | 复盘读取 [DetailedMatch](../backend/src/main/scala/services/matches/objects/matchplay/DetailedMatch.scala) 的开场方案和正式调整，按 MatchClock 排序。pending 单列，简赛标明无详情 | [已验证](#6-验证记录) |

**演示**　赛前保存 v2、v3，用 v2 开场。中场提交 v3 后先查询一次，确认调整后再查一次。应能看见两版的差异及准确的生效分界。仅保存的版本、未确认的调整都不算上场。

### 阵容与推荐

| 编号及操作 | 服务与入口 | 输入 → 输出 | 复用与验收 | 状态 |
| --- | --- | --- | --- | --- |
| A01 `EvaluatePositionSuitability` | athlete 内部读 | 已读球员、位置集合 → 每人各位置适应程度、相关能力与缺项 | S01、M08 批量复用 AthleteProfile 和 AthleteAttributes。区分未记录与明确为零，列明评分依据，避免重复查库 | [已验证](#6-验证记录) |
| S01 `GetSquadDepth` | squad 公开读 | 球队、阵型、时点 → 各槽位可用人选、同时可覆盖的席位、空缺 | 一线队与转会中心复用 GetRegisteredSquad 读取的球员和 A01。两席只有同一名合适球员时最多覆盖一席 | [已验证](#6-验证记录) |
| M08 `RecommendLineup` | matches 公开读 | 球队、比赛、战术版本、锁定的 LineupAssignment → 首发、替补、缺口和理由 | 复用 S01 的候选与适配结果。全队共同分配，保留锁定人选，排除不可用球员，最多 12 名替补，其中至多一名门将。人数不足时不伪造完整阵容 | [已验证](#6-验证记录) |

**演示**　甲能踢中场和边锋，乙只能踢中场。即使甲排在名单首位，也应推荐乙踢中场、甲踢边锋。倒置输入顺序结果稳定。锁定甲踢中场时保留选择并提示边锋缺口。对手自动采用推荐，玩家主动采纳才替换草稿。开赛仍由 [StartMatch](../backend/src/main/scala/services/matches/api/StartMatchMessage.scala) 校验双方名单，推荐不写生涯。

## 3. P2 扩展计划

### 阶段与交付顺序

编号保持稳定，阶段决定先后。表中斜线分隔可以独立联调、回归和提交的功能模块。阶段内先打通一个模块再做下一个。累计数假设各项都成为独立消息，实际进度只更新到[验证记录](#6-验证记录)。

| 阶段 | 场景 | 建议顺序 | 新增 | 预计累计 | 验收时应能演示 |
| --- | --- | --- | ---: | ---: | --- |
| 1 | 轮换与出场 | V05、A03、S02、M09、M11、M12、S03 | 7 | 125 | 已完成。一线队能解释最近谁踢得多、谁共同踢了多久 |
| 2 | 更衣室、训练与体能 | D02、D07、D08、D12 / D09–D11 / A04、L07–L09、L04、V01 / L05、L06、L11 / L01、L12–L14、A06 / A05、A11、L10、S04、S05 | 26 | 151 | 答复来信和会议承诺影响后续关系，赛前能解释投入差异。改期后旧时间不扣体能，取消后推进无结算，预览和实际差异有依据 |
| 3 | 赛程与保级 | M27、C01–C04、M10 / M28、M29、C09–C12 / C05–C08 | 16 | 167 | 一场补赛能改变安全线。假设比分不写回积分，正式积分不漏开局基数 |
| 4 | 战术选人与换人 | A07、T19–T24、T52 / T11、T16、T12、S06、S07 / T25–T27、M38 | 17 | 184 | 同样能踢边锋的两人中，仅一人达到配合门槛。替换后解释哪些任务随人离场 |
| 5 | 比赛与战术复盘 | M13–M18 / M19–M22 / M06、M23–M26 | 15 | 199 | 换位不换人也能分段。中途改阵、换人和比分变化按各自发生时刻统计 |
| 6 | 引援与预算 | A02、A08–A10、A12、S09 / F03、F01、F02、F04、S11 / F05、F06、S08、S10、T28、T29 / F07–F10 | 21 | 220 | 能对比买一个多面手和买两人的覆盖与资金差异，试算不写账，成交重新校验 |
| 7 | 跨场报告与生涯 | M30、M37、M31–M36、C13 / V02、V03、D01、D03–D06 / S12–S14、V04、C14、W01、W02 | 23 | 243 | 有详赛和简赛的赛季能说明样本范围。换帅后履历和谈话按任职与可见范围隔离 |
| 8 | 战术编辑与推演 | T07–T10 / T31–T35、T37 / T38、T39、T44–T46、T48、T49 | 17 | 260 | 教练能解释一条规则从哪里来、为何冲突、换一个局面时谁的任务发生变化 |

### 第一批怎样验收

**目标**　教练为周末的比赛选人时，能在一线队看到前几场谁真正上过场、两人共同踢了多久，以及当前的伤停依据。仍由玩家决定是否调整名单。第一批已交付 5 个公开读和 2 个内部读，消息数从 118 增至 125。

1. **读取事实**　M09 从已结束的比赛读取报名与实际在场区间。沿用 [Player](../backend/src/main/scala/services/matches/objects/apiTypes/Player.scala) 的出场口径。M09 支持一批球员和历史时段，保留原 [GetRecentMatchPlayers](../backend/src/main/scala/services/matches/api/GetRecentMatchPlayersMessage.scala) 服务于更衣室的连续任期语义。
2. **解释缺席**　M09 通过 S02 核对开球时的队籍。A03 通过 V05 批量还原体能和伤停变化的时间。S03 在同一 `ReadAt` 下组合 A03、M09 与当前注册名单。先核对队籍和场次覆盖，再区分未报名、替补未上、实际出场。不能从未上场反推受伤。
3. **比较搭档**　M12 批量读取一次 M09，交给 M11 按场计算多人共同在场区间。共同出场时间按毫秒聚合后再显示分钟。
4. **接入页面**　[一线队](../frontend/src/pages/squad/index.tsx)先读 S03，每人按需展开 A03、S02 和 M09，选中多人再查 M12。先验证固定样例，再用临时生涯沿真实 HTTP 路由验收。

| 固定样例 | 应得结果 |
| --- | --- |
| 甲首发并在第 60 分钟下场，乙第 45 分钟上场并踢到第 90 分钟 | 甲 60 分钟、乙 45 分钟，共同 15 分钟 |
| 乙改在第 60 分钟换下甲 | 两人都有出场记录，共同 0 分钟 |
| 丙替补未上，丁终场时登场 | 丙无登场时刻，丁登场时长为零，出场次数不同 |
| 戊在第二场后转入，第三场为简赛，第四场详赛未报名 | 前两场未在队，第三场缺个人证据，仅第四场计在队未报名 |
| 伤停截止时刻恰好等于查询时刻，之后又记录新伤停 | 截止时刻可用，查旧版本不受后来记录影响 |

### 怎样读清单

每行是一个拟独立回答的问题。操作名省略 `Message`。**读**、**写**表示拟公开的 HTTP 消息，**内**仅供后端调用。**备**表示暂缓，不计入八个阶段。输入省略通用的生涯、权限、读取版本、写入回执和分页参数。第一阶段和第二阶段的 D02、D07–D12 已接入，其余为规划。按[验收约定](#5-完成一项怎样验收)记录状态、调用者和证据。各服务的源码入口在标题下方。

### 球员 athlete

[现有消息](../backend/src/main/scala/services/athlete/api) · 主计划 11 项

| 编号与操作 | 阶段 | 入口 | 输入 → 输出 | 调用场景与边界 |
| --- | --- | --- | --- | --- |
| A02 `CompareAthletes` | 6 | 读 | 球员组、目标位置 → 能力差与 A01 适配依据 | 一线队比较同一位置，显式区分零分和未知 |
| A03 `GetConditionHistory` | 1 | 读 | 球员组、时段 → 期初体能、伤停与后续变化点 | 轮换页按版本排序，同一时刻多次变动仍保留，不包含 GRF 场内体能 |
| A04 `FindAvailabilityWindows` | 2 | 内 | 球员组、已知伤停、候选时刻 → 逐人可用窗口 | S04、L09 评估报名与参训，恰好到期可用，未来仅按已知事实推算 |
| A05 `ProjectFitnessSequence` | 2 | 内 | 初始体能、按时序排列的训练及出场假设 → 逐步体能和截断量 | L10、S05 共用，先恢复再扣减与逆序的结果可不同 |
| A06 `ExplainFitnessChanges` | 2 | 读 | 球员、版本段 → 体能变化与同版本结算依据 | 球员档案对齐 A03、训练与比赛扣减，多来源不能唯一归因时保留差额 |
| A07 `MatchAttributeRequirements` | 4 | 内 | 球员集、成组能力门槛 → 逐人命中与不足项 | T23、S09 调用，一组要求须由同一人满足，等于下限算达标 |
| A08 `FindSimilarAthletes` | 6 | 读 | 参照球员、候选集、能力权重 → 相近人选和主要差异 | 转会中心找替身，排除本人，拒绝全零权重 |
| A09 `GetAttributePercentiles` | 6 | 读 | 球员、参照群体、指标 → 分位、并列人数与样本数 | 球探比较限定可见人选，空样本无分位 |
| A10 `FindRoleTradeoffs` | 6 | 内 | 人选组、多个目标位置 → 各位置最优值与无法同时改进的候选 | S10 比较多面手，不能用一个位置的高分补齐未知位置 |
| A11 `CompareFitnessScenarios` | 2 | 读 | 一名球员、两套出场及训练假设 → 各时点差额与首次低于阈值的时刻 | 训练页共用 A05，双方必须从同一版本开始 |
| A12 `CompareMatchAttributes` | 6 | 读 | 球员、比赛集、参考版本 → 各场冻结能力与档案差异 | 球员档案识别能力快照差异，未报名或简赛标缺，不推断成长原因 |

### 阵容 squad

[现有消息](../backend/src/main/scala/services/squad/api) · 主计划 13 项

| 编号与操作 | 阶段 | 入口 | 输入 → 输出 | 调用场景与边界 |
| --- | --- | --- | --- | --- |
| S02 `GetAthleteClubHistory` | 1 | 读 | 球员组、时段 → 历次球队归属与有效期 | 筛选与时段相交的归属，保留原始起止，转回原队保留两段 |
| S03 `GetRotationOverview` | 1 | 读 | 球队、时段 → 当前可用性和体能、首发与替补次数、已知时长和缺证场次 | 一线队组合 A03、S02、M09，转入前与未登场分开 |
| S04 `ForecastSquadAvailability` | 2 | 读 | 球队、赛程 → 每场可报名球员和已知伤停缺口 | 赛程页组合归属与 A04，未来转会和伤停只列已知限制 |
| S05 `PreviewRotationPlan` | 2 | 读 | 多场假设名单、训练安排 → 体能路径和不可用席位 | 轮换页组合 S04、L10、A05，低体能提示和伤停禁用分开 |
| S06 `FindDepthBottlenecks` | 4 | 读 | 球队、阵型、锁定项 → 争用同一批候选的最小槽位组 | 一线队解释 S01 的缺口，三席共两人也能定位 |
| S07 `PreviewAbsences` | 4 | 读 | 球队、阵型、假设缺席组 → 覆盖变化与必须改派的槽位 | 排阵页同时移除两人，不能相加各自缺阵的影响 |
| S08 `PreviewRosterMoves` | 6 | 读 | 阵型、拟转入转出名单 → 交易前后覆盖、空缺和替补变化 | 转会页模拟先卖后买，外队球员须可见，预览不改变归属 |
| S09 `SearchRecruitmentPool` | 6 | 读 | 市场范围、预算上限、位置和能力组 → 带依据的分页候选 | 市场组合 A07 和已有参考价，未知价单列，翻页固定版本 |
| S10 `FindComplementarySignings` | 6 | 读 | 空缺组、候选池、人数与预算上限 → 可共同补位的引援组合 | 转会中心用 A10 缩小搜索，按 S08 复核一人一席，限定搜索规模 |
| S11 `CheckTransferEligibility` | 6 | 内 | 买卖双方、球员、拟生效时刻 → 归属、任职与比赛阻碍 | S08 和成交时都检查卖方至少留 11 人，财务仍归 finance |
| S12 `GetCoachingSpells` | 7 | 读 | 教练或球队、时段 → 历次任职、控制方式和空档 | 执教履历保留同队二次上任，不能按姓名合并 |
| S13 `CompareSquadVersions` | 7 | 读 | 球队、两个版本 → 归属进出、球衣号和教练变动 | 赛季回顾区分换号和离队，比较两端快照，期间往返见 S02 |
| S14 `FindFormerTeammates` | 7 | 读 | 球员、球队范围、时段 → 有重合归属的队友与日期 | 履历页排除首尾相接的两段，共队与共同上场分别用 S14、M12 |

### 比赛 matches

[现有消息](../backend/src/main/scala/services/matches/api) · 主计划 31 项 · 备选 1 项

| 编号与操作 | 阶段 | 入口 | 输入 → 输出 | 调用场景与边界 |
| --- | --- | --- | --- | --- |
| M02 `GetMatchTacticUses` | 备 | 读 | 单场、球队 → 开场及历次调整中各条目生效段 | 复盘按条目追溯，若 M03 加 GetMatch 可直接回答就合并 |
| M06 `GetTacticEventWindow` | 5 | 读 | 生效引用、时段、事件类别 → 实际事件与可回放性 | 复盘截取 M03 区间，传球须有报告时间证据，不能据同时发生认定因果 |
| M09 `GetPlayerAppearanceHistory` | 1 | 读 | 球员组、球队、时段 → 逐场报名、首发、出场起止与时长 | 轮换页和 S03 批量读取，未登场、登场零毫秒和简赛缺记录分列 |
| M10 `GetHeadToHead` | 3 | 读 | 两队、时段 → 历次交锋及战绩 | 赛前资料统一到指定球队视角，主客对调后胜负正确 |
| M11 `BuildAppearanceIntervals` | 1 | 内 | 已读逐场出场记录、球员组 → 共同在场的正时长区间 | M12 使用，红牌或换下截断区间，终场登场保留在 M09 |
| M12 `GetSharedPlayingTime` | 1 | 读 | 球队、2 至 11 名球员、时段 → 共同在场区间、总毫秒和样本范围 | 搭档页两人同场报名但先后被换下换上，共同分钟为零 |
| M13 `BuildAssignmentIntervals` | 5 | 内 | 开场方案、确认事件、M11 → 每人各槽位及位置生效段 | M14、M15 复用，换位不必伴随换人，排除 pending |
| M14 `GetPositionUsage` | 5 | 读 | 球员、时段 → 各位置场次、分钟及换位路径 | 档案按 M13 分摊同场分钟，不把全场都记在首发位置 |
| M15 `ComparePlayerRoles` | 5 | 读 | 球员、位置组、时段 → 各位置在场期间个人进球、射门和样本时长 | 复盘把事件落到 M13 区间，缺射门时间时不能按分钟平摊 |
| M16 `CompareWithAndWithoutPlayer` | 5 | 读 | 球队、球员、时段 → 出场、在队未出场和未知组的战绩 | 球队分析用 S02、M09 去掉尚未加盟场次，区别未报名与伤停 |
| M17 `CompareStartingLineups` | 5 | 读 | 两场、同一球队 → 连续首发、人员更替、换位与阵型差异 | 赛前对照开场名单，缺席原因未知时只标人员变化 |
| M18 `GetLineupContinuity` | 5 | 读 | 球队、连续赛程 → 连续首发人数、固定组合及中断点 | 轮换页换帅不倒填名单，简赛中断可验证连续段 |
| M19 `BuildScoreIntervals` | 5 | 内 | 已读详赛、球队视角 → 领先、平局、落后区间和比分转换 | M20、M21 共用，同毫秒用事件序号，乌龙计入得分队 |
| M20 `GetComebackRecord` | 5 | 读 | 球队、赛季 → 曾经落后或领先各场的终局、追回或丢掉的积分 | 赛季复盘使用赛季积分规则，反复反超时每组每场只计一次 |
| M21 `GetScoreStatePerformance` | 5 | 读 | 球队、时段 → 各比分状态下的时长、射门和失球 | 教练复盘按入球前状态归类进球，零时长无每分钟比率 |
| M22 `GetGoalTiming` | 5 | 读 | 球队、时段、分段边界 → 进失球分布与未知场次 | 复盘用实际半场标记处理补时，边界事件只计一次 |
| M23 `GetSubstitutionPatterns` | 5 | 读 | 球队、时段 → 换人批次、人数、比分背景和常用窗口 | 临场准备识别一次换三人，禁止按两个向量的次序臆造对位 |
| M24 `CompareSubstitutionWindows` | 5 | 读 | 比赛集、换人批次、前后跨度 → 双方射门、进球和有效观察时长 | 换人复盘遇下一次调整标注重叠，前后差异不归因给单人 |
| M25 `GetFormationRecord` | 5 | 读 | 球队、阵型匹配条件、时段 → 开场阵型战绩与中途变阵时长 | 阵型页按位置结构比较不同战术 ID，同场胜利只归入一个开场组 |
| M26 `CompareTacticStints` | 5 | 读 | 战术版本组、球队、时段 → 实际生效分钟及段内得失球 | 版本历史组合 M03 与 M19，切回旧版合计多段，未采用版本无样本 |
| M27 `GetSeasonFixtureIndex` | 3 | 内 | 赛季、时间上界 → 去重赛程、开球顺序、状态与正式赛果引用 | C01、C02、C05 共用，补赛按实际时间，不重复汇总主客两份赛程 |
| M28 `FindCongestedFixtures` | 3 | 读 | 球队、时段、最小休息间隔 → 连续密集赛程和实际开球间隔 | 日历向前多读一场，首场间隔未知与无限休息分开 |
| M29 `CompareRestBeforeMatch` | 3 | 读 | 比赛、参赛双方 → 两队上场、间隔差及相邻赛程 | 赛前页只看开球前已知赛程，开球间隔不等于实际休息时长 |
| M30 `SelectComparableReports` | 7 | 内 | 比赛集、指标要求 → 可比报告、缺失原因与有效场数 | M31、M32、M37 等复用，检查规则版本、coverage 和冻结报名表，不能读回放代替报告 |
| M31 `GetPassingNetwork` | 7 | 读 | 球队、比赛集、最低样本 → 跨场有向传球联系与同场分钟 | 搭档分析用 M12 和 M30，接球人未知不记作指定队友 |
| M32 `AnalyseShotSelection` | 7 | 读 | 球员组、比赛集、区域 → 起脚位置分布、转化率与可用样本 | 射门复盘统一进攻方向，未知坐标单列，零次起脚不报零命中率 |
| M33 `CompareOpponentPatterns` | 7 | 读 | 对手、比赛集、参照球队 → 两队在可比场次的进攻路线差异 | 赛前分析只用可见报告，缺少对手详赛时返回覆盖不足 |
| M34 `GetDisciplineRecord` | 7 | 读 | 球员或球队、赛季 → 犯规、牌和下场事件链 | 球员档案按真实判罚去重，不能凭黄牌推断下场或停赛 |
| M35 `GetGoalContributions` | 7 | 读 | 球员组、赛事、时段 → 进球、可确认助攻及证据场次 | 榜单分开乌龙、未知得分者和助攻缺失，禁止从最后一脚传球补助攻 |
| M36 `AnalyseTurnoverConsequences` | 7 | 读 | 球队、比赛集、阈值 → 丢权后形成射门的回合及占比 | 防守复盘只用有回合证据的报告，缺覆盖不当零丢权 |
| M37 `GetMatchEvidenceCoverage` | 7 | 读 | 赛季、参赛队、分析项目 → 可分析场次、排除理由和样本偏向 | 联赛榜单用 M30，区分只有赛果、缺报告、指标部分覆盖和缺回放 |
| M38 `PreviewSubstitutionOptions` | 4 | 读 | 本场、拟换下者、必须保留的职责 → 合法换人方案与任务缺口 | 比赛中心组合 T26 与 M01，替补资格、已离场和待确认窗口要重验 |

### 战术 tactics

[现有消息](../backend/src/main/scala/services/tactics/api) · 主计划 32 项 · 备选 8 项 · [战术输入、输出与样例](tactics/tactics-api-catalog.md)

| 编号与操作 | 阶段 | 入口 | 输入 → 输出 | 调用场景与边界 |
| --- | --- | --- | --- | --- |
| T07 `GetEntryHistory` | 8 | 读 | 战术、条目、页 → 新增、变更、移除和重现版本 | 版本页略过只改其他条目的版本，不跨方案猜同源 |
| T08 `RebaseTacticDraft` | 8 | 读 | 基版、本地草稿、已存最新版 → 可合并项和冲突 | 保存遇到版本冲突时恢复编辑，改删冲突待人选择 |
| T09 `FindTacticVersions` | 8 | 读 | 人选、配合条件、页 → 历史命中与引用 | 方案检索区分同一条目内匹配与整套方案匹配 |
| T10 `GetTacticDependencies` | 8 | 读 | 战术版本 → 已排训练、待确认方案和实际采用记录 | 版本页组合 L01、M03，待确认不能算已生效 |
| T11 `CheckFormation` | 4 | 内 | 阵型、可选基版 → 结构违规与顺序变化 | T12、S01 共用，分别报告重复槽位、门将数和坐标越界 |
| T12 `PreviewFormationChange` | 4 | 读 | 草稿、新阵型 → 受影响的人选、规则和限额组 | 改阵预览识别同 ID 变更位置或侧别 |
| T13 `AnalyseFormationShape` | 备 | 读 | 阵型、指定分线 → 宽度、纵深、重心、线距 | 战术板单人线宽度为零，仅单页使用就保留本地计算 |
| T14 `FindIsolatedSlots` | 备 | 读 | 阵型、半径、邻居下限 → 孤立槽位及最近圈外邻居 | 与 T13 评估是否合并，几何接近不能证明传球畅通 |
| T15 `FindFormationOverloads` | 备 | 读 | 双方可见阵型、分区 → 同向坐标下各区人数差 | 对手准备先镜像，缺对方阵型时只允许手摆假设 |
| T16 `MapFormationSlots` | 4 | 读 | 两套阵型、锁定槽位对 → 一对一映射候选与歧义 | 复制方案保留门将身份，冲突锁定拒绝，映射并列待确认 |
| T19 `ResolveTarget` | 4 | 内 | 战术板、目标 → 槽位、人选、空位与失效引用 | 供 T20、T21、T24 批量解析，换位后个人与槽位目标可分离 |
| T20 `CompareTargets` | 4 | 读 | 战术板、两项目标 → 交集、差集与各自选择依据 | 战术板对比当前同一人、换位后不同人的两种选法 |
| T21 `GetPlayerInstructions` | 4 | 读 | 战术板、球员 → 个人任务、条件角色、上限与来源 | 赛前交代区分直接执行者、持球条件和限额成员 |
| T22 `GetInstructionCoverage` | 4 | 读 | 战术板 → 无人执行、部分缺位和未分配人选 | 整队检查将仅作持球条件的球员单列 |
| T23 `GetQualifiedCarriers` | 4 | 读 | 战术板、持球条件 → 达标者和逐项不足 | 战术板调用 A07，检查目标范围和全部门槛 |
| T24 `FindSupportPairs` | 4 | 读 | 战术板、接应规则 → 有方向的持球人与接应者组合 | 搭档页排除自己接应自己，返回无组合的原因 |
| T25 `PreviewBoardChange` | 4 | 读 | 战术板、试排名单 → 任务继承、失效配合和限额变化 | 换位预览同时调整多人，原人离场后保留槽位任务 |
| T26 `FindTacticalReplacements` | 4 | 读 | 战术板、槽位、必保规则 → 替代人选和失效条件 | 轮换页复用 S01、T21、T25，能踢该位置仍可能达不到持球门槛 |
| T27 `FindFragilePartnerships` | 4 | 读 | 战术板、缺席范围 → 单人离队即失去全部搭档的规则 | 用 T24 查唯一支点，另有有效搭档时不报警 |
| T28 `AssessRecruitFit` | 6 | 读 | 战术板、槽位、市场人选 → 各自能接手的任务与门槛差距 | 引援试排使用可见能力，无权读取按未知处理 |
| T29 `AuditSquadChange` | 6 | 读 | 方案组、前后版本 → 离队引用、新增达标人与未解决缺口 | 转会复查固定方案，只改变名单时点 |
| T31 `CheckCoachTactic` | 8 | 内 | 阵型、单条战术 → 引用错误与内部矛盾 | 导入和 T32 共用，尚无整套方案时也可检查 |
| T32 `ComposeCoachTactics` | 8 | 读 | 草稿、拟并入条目 → 新增、去重、冲突与限额收紧 | 方案拼合先报告 ID 碰撞，不自动覆盖 |
| T33 `PreviewEntryRemoval` | 8 | 读 | 草稿、拟移除条目 → 消失、仍保留及放宽的偏好和限额 | 批量移除时保留其他条目仍提供的约束 |
| T34 `TraceDirectiveSources` | 8 | 读 | 版本、归一化指令 → 原始条目与决定上限的来源 | 战术解释列出相同限制的所有来源，含被压低的值 |
| T35 `FindRuleOverlaps` | 8 | 读 | 战术板、动作 → 同时命中的规则对、条件与示例 | 冲突检查识别目标不同但落到同一人的情形 |
| T36 `FindRedundantRules` | 备 | 读 | 战术板、检验范围 → 疑似冗余规则与覆盖依据 | 编辑页证明不足保留未知，禁止自动删除 |
| T37 `ExplainRuleConflict` | 8 | 读 | 草稿、两个规则引用 → 共同条件、冲突字段与修订建议 | 助教解释一对相反偏好，建议须再过整套校验 |
| T38 `GetRunConstraints` | 8 | 读 | 战术板、跑动类别 → 重叠限额组、成员与来源 | 战术板区分零上限和未受限 |
| T39 `CheckRunRequests` | 8 | 读 | 战术板、在跑人员、拟加入者 → 超额组和违规人数 | 局面试验同时检查所有重叠组及同一人重复申请 |
| T40 `FindRunAlternatives` | 备 | 读 | 战术板、在跑人员、候选组 → 不能再加人的合法组合 | 小规模轮换试验按 T39 核验，限制枚举人数 |
| T41 `CheckTacticEquivalence` | 备 | 读 | 两个版本、试排 → 规范化等价、当前相同、反例或未知 | T06 只比较结构，此处须能解释规则意义，不承诺比赛结果相同 |
| T44 `CompareSituations` | 8 | 读 | 同一战术板、前后局面 → 逐人偏好与来源变化 | 助教复用 T42，区分不再满足和被更高优先级覆盖 |
| T45 `FindTriggerBoundaries` | 8 | 读 | 战术板、局面、球员 → 实际改变倾向的距离区间 | 距离试验核对端点等号，屏蔽被覆盖的阈值 |
| T46 `GetScorePlan` | 8 | 读 | 固定其他条件的局面 → 领先、平局、落后时变化的职责 | 临场交代只列由比分条件改变的任务 |
| T47 `FindCounterexample` | 备 | 读 | 战术板、有限命题、范围 → 反例或范围内结论 | 规则试验超出枚举范围保留未知 |
| T48 `CompareBoardPlans` | 8 | 读 | 两板、同一组局面 → 规则结果差异与不可比项 | 方案选择按球员或已确认的槽位映射对齐 |
| T49 `GetBallSidePlan` | 8 | 读 | 固定其他条件的局面 → 球在左中右时的接应切换 | 边路推演对中路不擅定强弱侧，与 T46 共用局面求值 |
| T50 `FindUncoveredSituations` | 备 | 读 | 战术板、指定动作、场景集 → 无人收到偏好的最小示例 | 战术自查验证有限场景，未布置仍允许原生行为 |
| T52 `ResolveCoachReferences` | 4 | 读 | 阵型、名单、教练用语中的指代 → 球员或槽位候选 | 助教遇到重名、代词不清时交给玩家消歧 |

### 训练 training

[现有消息](../backend/src/main/scala/services/training/api) · 主计划 12 项 · 备选 2 项

| 编号与操作 | 阶段 | 入口 | 输入 → 输出 | 调用场景与边界 |
| --- | --- | --- | --- | --- |
| L01 `FindTacticSessions` | 2 | 读 | 战术版本集、时段 → 相关课次、位置、计划和实际参与者 | 战术历史反查多版本，改版前的课仍归原版 |
| L02 `PreviewTacticalExercise` | 备 | 读 | 版本、专项、槽位、名单 → 可练范围和不支持的行为 | 训练页先确认现有三类专项能否给出独立结论 |
| L03 `GetTacticPracticeCoverage` | 备 | 读 | 版本、时段 → 各位置涉及的完成课次和参训人群 | 单页可从 L01 得到时就合并，禁止推断人位配对或熟练度 |
| L04 `PreviewTrainingEffects` | 2 | 读 | 课程、名单 → 预计体能与假设 | 训练页复用 TrainingRules，恢复封顶 100，不提前生成早退 |
| L05 `CancelTraining` | 2 | 写 | 训练 ID → 取消回执和历史事件 | 日历仅取消未开始的课，推进不再扣体能，旧版本仍可查 |
| L06 `RescheduleTraining` | 2 | 写 | 训练 ID、新时段 → 改期回执 | 日历复检新时段，忽略本课旧排期，冲突保留原计划 |
| L07 `FindTrainingConflicts` | 2 | 内 | 候选课程组、排除 ID 集 → 冲突时段、重叠人员和比赛阻碍 | 排课、L06 与 L09 共用，首尾相接不算时间重叠 |
| L08 `ResolveTrainingEligibility` | 2 | 内 | 课次、开始可用名单、结束归属 → 可结算名单和排除依据 | L04 和到期结算复用，开课伤停与课中转出分开 |
| L09 `FindTrainingWindows` | 2 | 读 | 球队、球员组、时段、最短时长 → 全员可参加的连续空档 | 日历组合 L07、A04 与赛程，短空档不能拼接 |
| L10 `PreviewTrainingWeek` | 2 | 读 | 多课计划、名单、已有排期 → 逐课体能和冲突 | 周计划页按结束时刻和稳定 ID 排序，复用 L04、A05，未提交不结算 |
| L11 `ReplaceTrainingParticipants` | 2 | 写 | 训练 ID、新名单 → 调整回执 | 名单调整重验 L07、队籍和开课时间，空名单拒绝 |
| L12 `GetTrainingLoadHistory` | 2 | 读 | 球员组、跨队时段 → 逐课实际消耗、恢复与缺记录 | 体能页只累计已结算效果，早退按实扣，转会后不漏原队 |
| L13 `ExplainTrainingAttendance` | 2 | 读 | 课次、参与人范围 → 计划与实际差集及能证明的原因 | 课后页按历史归属和行动查证，缺效果记录不等于旷训 |
| L14 `FindSharedPractice` | 2 | 读 | 球员组、跨队时段、项目 → 实际共同训练课次和中断 | 搭档页要求每人都有结算记录，标明早退，不能推定配合加成 |

### 赛事 competition

[现有消息](../backend/src/main/scala/services/competition/api) · 主计划 14 项

| 编号与操作 | 阶段 | 入口 | 输入 → 输出 | 调用场景与边界 |
| --- | --- | --- | --- | --- |
| C01 `GetRecentForm` | 3 | 读 | 赛季、球队、场数 → 近期战绩及主客场拆分 | 积分页仅取正式赛果，场次不足按实际返回 |
| C02 `GetRelegationSituation` | 3 | 读 | 赛季、球队、降级名额 → 安全线、分差和余赛 | 办公室组合积分和 M27，同分时列排名依据，不改开局预算 |
| C03 `GetStandingHistory` | 3 | 读 | 赛季、球队组、版本段 → 名次和积分变化点 | 积分曲线保留初始积分，同一时刻多场结算按版本显示 |
| C04 `ExplainStandingOrder` | 3 | 读 | 赛季、两队 → 决定先后的比较项及数值 | 积分页沿用 CalculateStandings，最终按 ID 排列时标明系统排序 |
| C05 `BuildStandingsScenario` | 3 | 内 | 赛季、正式赛果、假设赛果集 → 试算积分榜与差额 | C06、C07 共用，复用 CalculateStandings，拒绝覆盖已结束场次 |
| C06 `PreviewFixtureOutcomes` | 3 | 读 | 赛季、比赛、候选比分 → 各结果的名次与安全线变化 | 赛前推演用 C05，胜负相同但净胜球不同可有不同排名 |
| C07 `PreviewRunIn` | 3 | 读 | 赛季、剩余多场假设 → 逐轮积分和关键排名变化 | 保级推演同一开球时刻的结果一并试算，未指定赛果保持未赛 |
| C08 `GetReachablePoints` | 3 | 读 | 赛季、球队组 → 各队确定积分与独立上下界 | 联赛页按自定义积分制计算，各队最高分未必能同时达到 |
| C09 `FindDirectRivalFixtures` | 3 | 读 | 赛季、目标名次、积分带 → 竞争对手的直接交锋和涉及球队 | 日历按当前榜单固定对手集，每场只出现一次 |
| C10 `CompareRemainingSchedules` | 3 | 读 | 赛季、球队组 → 余赛主客分布、共同对手及当前对手名次 | 赛程比较统一积分时点，少赛一轮不能补造比赛 |
| C11 `GetResultStreaks` | 3 | 读 | 球队、赛季、时段 → 连胜、不败、连续未进球的起止场次 | 赛季回顾按正式赛果排序，开局已有积分不推导此前连胜 |
| C12 `GetMiniTable` | 3 | 读 | 赛季、球队集合、时段 → 相互交锋积分榜和样本数 | 联赛分析只取组内已赛场次，剔除全联赛初始积分 |
| C13 `GetSeasonLeaderboards` | 7 | 读 | 赛季、榜项、最低样本 → 个人排名、并列和可统计场数 | 联赛中心组合 M09、M35、M37，缺详赛时注明样本榜 |
| C14 `CompareSeasonProgress` | 7 | 读 | 球队、多个赛季、已赛场数 → 同阶段积分、名次和进失球 | 赛季回顾按相同场数对齐，导入前阶段缺失不能倒推 |

### 财务 finance

[现有消息](../backend/src/main/scala/services/finance/api) · 主计划 10 项

| 编号与操作 | 阶段 | 入口 | 输入 → 输出 | 调用场景与边界 |
| --- | --- | --- | --- | --- |
| F01 `PreviewTransferBudget` | 6 | 读 | 买卖双方、拟成交价 → 双方新余额与卖方可再投入额 | 报价预览复用结算舍入规则，成交重验最新余额 |
| F02 `GetTransferHistory` | 6 | 读 | 球队或球员、时段 → 已支付交易、净支出与可再投入额 | 账本跨预算年度查询，谈判未成交不计 |
| F03 `ResolveTransferTerms` | 6 | 内 | 买家、卖家、球员、交易方向 → 有效协议或估值、依据与阻碍 | F01 和正式结算共用，旧卖方的接受记录不能沿用 |
| F04 `GetNegotiationHistory` | 6 | 读 | 双方、球员、时段 → 询价、还价、接受和实际付款对应记录 | 谈判页区分同一球员多次转手，接受报价不等于付款 |
| F05 `PreviewTransferSequence` | 6 | 读 | 依次拟定的买卖 → 每步余额和首次资金缺口 | 转会计划逐步复用 F01，先买后卖可能失败，不提前支用卖价 |
| F06 `FindAffordablePackages` | 6 | 读 | 候选报价、必选项、保留余额 → 可支付组合与排除项 | S10 用金额约束筛小规模组合，同一球员不能重复买入 |
| F07 `ExplainBudgetChange` | 6 | 读 | 球队、前后版本 → 预算变动按拨款、付款、返还与年度切换分解 | 董事会页逐项对账，跨年重置单列，保留未解释差额 |
| F08 `GetBoardRequestHistory` | 6 | 读 | 球队、年度范围 → 申请、实批、条件和年内使用情况 | 办公室按预算年度回顾，零拨款也保留决策记录 |
| F09 `CheckFundingRequest` | 6 | 读 | 球队、申请额、理由、当前版本 → 申请资格、约束及本年已用机会 | 申请前检查沿用 RequestBudget 资格规则，不模拟董事会批准 |
| F10 `GetResaleBalance` | 6 | 读 | 球员、球队、归属段 → 可配对的买卖价差和预算实际净流入 | 球员资产页结合 S02、F02，缺买入价不能当作零成本 |

### 更衣室 dressingroom

[现有消息](../backend/src/main/scala/services/dressingroom/api) · 主计划 12 项

按[更衣室设计](overview/dressing-room.md)，第二阶段已接入来信、答复、承诺核验、会议和赛前态度。复用 `ReviewMatchParticipation` 在终场核验个人约定，重复结算不重复计分。实际传球选择和无球跑动留待 GRF 改造。

| 编号与操作 | 阶段 | 入口 | 输入 → 输出 | 调用场景与边界 |
| --- | --- | --- | --- | --- |
| D01 `GetRelationshipChanges` | 7 | 读 | 球队、人物、版本段 → 有方向的关系增减与变化版本 | 更衣室对比甲对乙和乙对甲，同期对话不自动视为原因 |
| D02 `EvaluateConversationImpact` | 2 | 内 | 同一诉求的前后状态、旧分 → 限幅后的分数变化 | D08 和终场核验共同使用。许诺当下不加分 |
| D03 `GetConversationContext` | 7 | 读 | 教练任期、球员、谈话引用 → 谈话前可见的出场、行动与既往交流 | 私聊页按原版本取证，排除事后事件与其他任期私聊 |
| D04 `GetPlayingTimeConcerns` | 7 | 读 | 任期、球员组、时段 → 出场诉求、引用场次与后续用人 | 办公室组合行动和 M09，后来登场不能证明诉求已消除 |
| D05 `FindTrainingDisputes` | 7 | 读 | 球队、时段 → 训练冲突行动及可核实的参训记录 | 更衣室对照 L13，有早退不等于有冲突，缺关联 ID 单列 |
| D06 `GetPublicReactionHistory` | 7 | 读 | 球队、人物或场次、时段 → 公开发言、立场和明确提及的对象 | 新闻页按公开行动关联对象，排除私聊，不从文字猜测未标注的比赛 |
| D07 `GetPlayerRequests` | 2 | 读 | 球队 → 当前玩家任期的球员来信、证据场次、答复与承诺进度 | 办公室和更衣室共用待办。按任期隔离，持续追问沿用原诉求 |
| D08 `RespondToPlayerRequest` | 2 | 写 | 球队、来信 ID、答复选项 → 生涯回执与状态变化 | 记录教练选择，兑现或到期才结算承诺。无可靠出场证据时不判失约 |
| D09 `HoldTeamMeeting` | 2 | 写 | 参会人、议题、发言与确认结果 → 纪要、个人约定及关系变化 | 在队资格、任期和时间冲突统一校验，会议和个人处理一起提交，旁听不加分 |
| D10 `GetTeamMeetings` | 2 | 读 | 任期、参会人、时段 → 可见纪要及未结事项 | 更衣室回看会议，私聊原文不自动转入，后来加入者不能查阅原会议 |
| D11 `GetMatchMotivation` | 2 | 读 | 球队、比赛、候选名单 → 每人投入修正与依据 | 赛前按关系、近期用人和未结诉求解释差异，缺样本不扣分 |
| D12 `ClosePlayerRequests` | 2 | 内 | 球队、可选的离队球员 → 终止记录与事件 | 转会只撤销本人待办，换帅终止全队待办。原承诺不计失约，转回不恢复 |

### 时间轴 timeline

[现有消息](../backend/src/main/scala/services/timeline/api) · 主计划 5 项

| 编号与操作 | 阶段 | 入口 | 输入 → 输出 | 调用场景与边界 |
| --- | --- | --- | --- | --- |
| V01 `PreviewWorldAdvance` | 2 | 读 | 目标时刻 → 到期训练顺序、停点和阻碍 | 日历共用 AdvanceWorld 时间限制，恰到开球允许，越过未结比赛拒绝 |
| V02 `FindCareerEvents` | 7 | 读 | 事件类别、对象引用、版本范围、页 → 命中的事件与稳定位置 | 履历搜索在服务端跨页筛选，同版本多事件不能漏项 |
| V03 `ResolveEventContext` | 7 | 内 | 生涯、事件引用组 → 当次与前一版本的读取位置 | D03、W01 批量取证，创档前无版本，同一提交内无独立状态快照 |
| V04 `GetCareerDay` | 7 | 读 | 日历日、时区、球队 → 当日已发生事件与后续日程 | 办公室整合训练和比赛，计划与已结算分栏，跨日课程避免重复 |
| V05 `GetRevisionTimes` | 1 | 内 | 读取版本、版本号集合 → 各版本的生涯时刻 | A03 批量定位变化，限制到同一生涯和读取版本，不合并同时刻的多次记录 |

### 生涯 career

[现有消息](../backend/src/main/scala/services/career/api) · 主计划 2 项

| 编号与操作 | 阶段 | 入口 | 输入 → 输出 | 调用场景与边界 |
| --- | --- | --- | --- | --- |
| W01 `GetManagerRecord` | 7 | 读 | 教练、时段 → 按任期分组的战绩、转会和训练摘要 | 执教履历组合 S12、M27、F02、V03 和训练列表，任期边缘以可核实身份为准 |
| W02 `GetSeasonReview` | 7 | 读 | 球队、赛季 → 名次变化、人员更迭、用人和预算回顾 | 赛季交接组合 C03、S13、M09、F07，赛季边界与预算年度分别裁剪 |

## 4. 复用现有能力与延期范围

### 先核对现有证据

| 已有数据 | 可直接支持 | 实现前要核实的边界 |
| --- | --- | --- |
| [详赛、报名与事件](../backend/src/main/scala/services/matches/objects/matchplay) | M09、M11、M12 的在场事实，M13、M19 的分段 | 以 `MatchClock` 的毫秒和序号排序，确认调整才改变职责。简赛只有正式赛果，缺失个人数据不能补零 |
| [官方报告](../backend/src/main/scala/services/matches/objects/apiTypes/MatchReport.scala) | 单场传球、直塞、射门继续用 GetMatchReport。跨场分析由 M30 统一筛选 | 在阶段 7 先逐项核对 `statistics.coverage`、规则版本和样本。按冻结的阵营、报名序号还原球员。缺少事件时间或定义不一致时降级或移出计划 |
| [训练结算](../backend/src/main/scala/services/training/api/CompleteDueTrainingMessage.scala) | 单队课表沿用 GetTrainingSessions。L12、L14 处理转会前后的跨队经历 | 计划名单、开始时可用、结束时仍在队、有实际效果的四组人可能不同。L05、L06、L11 需补齐状态或事件、版本读写、取消后的排期及幂等处理 |
| [比赛疲劳](../backend/src/main/scala/services/athlete/api/CalculateMatchFatigueMessage.scala)与[训练规则](../backend/src/main/scala/services/training/utils/TrainingRules.scala) | A05 依次应用已有结算规则，L04、L10 解释假设 | 现有比赛扣减按首发和替补区分，不能假设按分钟线性变化。生涯体能与场内体能分开，预览不改 GRF |
| [积分](../backend/src/main/scala/services/competition/api/CalculateStandingsMessage.scala)与[预算](../backend/src/main/scala/services/finance/api/GetClubFinancesMessage.scala) | C05 和 F01 复用正式算法，按指定版本只读试算 | 导入前积分不含逐场历史。开局保级资金按原始基线核算。成交费与可再投入额分开，不能混用原始英镑财报和欧元预算 |

### 什么情况下合并或暂缓

- **合并**　已有消息能一次返回所需事实，且差异只在单页筛选或展示时，保留页面计算。T46、T49 若仅改变 T42 的输入就一起做局面对比。M11、M13、M19 等若只承担服务内算法且无独立业务调用需求，就放回该服务的 `utils/`，更新实际数量。不能把 HTTP 路由、同名调用器、单项指标或纯转发包装重复计数。
- **备选**　T13–T15 先验证阵型几何查询能否复用，T36、T40、T41、T47、T50 先限定可判定的规则范围。M02 先确认 M03 之外是否仍需按条目追溯，L02、L03 先验证训练记录精度。每次转入都写明调用者、验收样例和取代的条目或新增理由。
- **假期再做**　指定接球人和空间、跨事件配合、更多防守行为、专项熟练度、关系影响传球、生涯体能进入 GRF 和指令执行证据 M04、M05 均不列入本轮。合同、租借和复杂赛季交接另议。

## 5. 完成一项怎样验收

1. **先确定业务问题。** 写出调用方、已有接口为何不足、两组应有不同结果的输入和一组缺证或边界样例。跨服务只通过消息的 `plan(connection)` 组合。同一查询批量读取并复用事实，避免对每个球员、每一场逐项重读。
2. **验收读写边界。** 公开读统一到 `ReadAt`，范围按起含止不含处理，翻页固定结束版本。检查权限、空结果、历史一致性与编解码。写操作使用 `WorldWrite` 和可信身份，在同一事务内完成校验、写入、事件和回执，验证失败回滚与重复操作。多字段响应放在所属服务的 `objects/apiTypes/`，新增有独立意义的事实仍计入领域类型。
3. **确认真实入口。** 公开消息提供路由、同名调用器和实际页面。内部消息由调用它的业务流程验证，不注册 HTTP。验证顺序为「待开发 → 后端通过 → 页面接入 → 已验证」，内部消息跳过页面步骤。合并或延期保留编号及原因，取消其独立计数。
4. **按模块回归。** 遵循[项目约定](../AGENTS.md#五验证提交与推送)，逐项跑针对性测试，复用 sbt 会话。每个功能模块集中做一次相关完整回归、联调、提交和推送。按[审计脚本](course-code-audit.md#6-验证记录与复算)复算，保留原基线。把编号、实际调用路径、覆盖样例、提交、当前类型和消息总数及剩余缺口写入下节。

## 6. 验证记录

### P0.1 · 2026-12-30

15 个无输入操作均为 `final case class XxxMessage() extends NoRequestMessage[Response]`。12 个初始化消息、GetOpeningTeamIds 和 ExpandMarkets 只供后端调用。复算得到 113 个业务服务消息文件、52 条公开路由、52 个前端调用器，与基线一致。

| 验证层次 | 证据 |
| --- | --- |
| 单元与 HTTP | [ListClubsTest](../backend/src/test/scala/services/accounts/ListClubsTest.scala) 检查空对象往返与唯一公开路由。[账号集成测试](../backend/src/test/scala/services/system/AccountBackendSmoke.scala) 连续执行两次正式初始化，核对 20 家俱乐部、无开局时全部不可选、导入测试开局后仅对应两队可选 |
| 本地导入 | 在临时库运行 ImportRatedOpening，核对 2,991 条初始能力和 76 家引援俱乐部。用 ImportPremierLeague 再读同一开局，仍只有一条记录。在另一临时库单独运行 ImportRecruitmentSquads，导入 76 家俱乐部 |
| 后端回归 | `sbt compile` 和 [FootballBackendSmoke](../backend/src/test/scala/services/system/FootballBackendSmoke.scala) 通过，覆盖服务边界、临时库集成、GRF 演练和完整生涯。启动测试在空库执行市场扩充检查，未另行构造待扩充的旧存档 |
| 前端 | [请求测试](../frontend/tests/requests.test.mjs) 按实际调用方式省略 ListClubsApi 构造参数，检查 POST 路径与 `{}` 请求体。67 项测试及生产构建通过 |

### P0.2 · 2026-12-30

[文本生成](../backend/src/main/scala/services/ai/api/GenerateTextMessage.scala)与[结构化生成](../backend/src/main/scala/services/ai/api/GenerateStructuredMessage.scala)都通过 `plan(connection)` 准备任务。私聊、预算、转会和战术助教沿用[分阶段执行](backend/ai-service.md#事务边界)。复算仍有 113 个业务消息、52 条公开路由和 52 个前端调用器。逐个检查编译后的类，113 个均为实现或继承 `APIMessage` 的 final 类，并提供返回 IO 的 `plan(Connection)`。

| 验证层次 | 证据 |
| --- | --- |
| 生成和复核 | [AIRegression](../backend/src/test/scala/services/ai/AIRegression.scala) 和 [TranslationTest](../backend/src/test/scala/services/tactics/TranslationTest.scala) 检查准备时未发送请求、超时、异常、非法输出与分项复核。第二轮可追加校验反馈，原始上下文保持不变 |
| 身份与版本 | [DeferredReadRegression](../backend/src/test/scala/services/system/DeferredReadRegression.scala) 在任务开始时检查准备连接已经关闭，核对成功、超时 504、版本过期 409 和返回前注销 401 |
| 业务写入 | [OfflineAIRegression](../backend/src/test/scala/services/system/OfflineAIRegression.scala) 先准备私聊和询价，提交询价后再提交原私聊，确认旧回复未写入。战术翻译报告停用，财务按本地规则处理。重放预算申请沿用同一回执，询价与申请合计只推进 35 分钟 |
| 后端回归 | `sbt compile`、AIRegression、OfflineAIRegression 和 [FootballBackendSmoke](../backend/src/test/scala/services/system/FootballBackendSmoke.scala) 均通过，包括 GRF 演练与完整生涯。Python 适配层 3 项测试通过。另用本地模拟程序验证文本和结构化输出的跨进程调用，未访问真实模型 |

### P0.3 · 2026-12-31

[审计清单](course-code-audit.md#52-表sql-和事务)中 6 张表的 8 条 SQL 已提取为方法前的私有常量。对照 `ddb4041`，忽略排版空白后这 8 条语句和原来的参数绑定顺序一致。另将比赛报告的读写语句分别放到对应方法前，拆开快照的保存与删除，并为按球队、按球员及全部归属查询分别固定参数位置。复查 29 个 `*Table.scala` 文件，82 处 `prepareStatement` 均直接使用紧邻执行方法的私有 `...Sql` 值。

| 验证层次 | 证据 |
| --- | --- |
| 比赛存储 | [快照测试](../backend/src/test/scala/services/matches/MatchEngineStateTableTest.scala) 检查覆盖、删除后回滚、重复删除与不同生涯和场次的隔离。[比赛报告测试](../backend/src/test/scala/services/matches/ManagerReportTableTest.scala) 核对历史可见性与不兼容数据。[赛程测试](../backend/src/test/scala/services/matches/PlayingMatchTest.scala) 检查空库、首次写入与另一生涯 |
| 归属与财务 | [VersionedCareerSmoke](../backend/src/test/scala/services/system/VersionedCareerSmoke.scala) 核对两次转会前后的历史阵容及市场名单。[FinanceRegression](../backend/src/test/scala/services/system/FinanceRegression.scala) 核对谈判、预算、交易回滚、重复提交和买卖双方余额 |
| 本地开局 | 通过 ImportRatedOpening 导入临时库。在副本中移除一名市场球员的能力记录，HTTP 开局返回 409，生涯、球员版本、赛程和归属表均为空。补回记录后开局成功，2,991 名球员中有 76 家引援俱乐部的 2,366 人。重复列入两队的球员只归属 Racing，重启后名单与版本不变 |
| 后端回归 | `sbt compile`、MatchEngineStateTableTest 和 [FootballBackendSmoke](../backend/src/test/scala/services/system/FootballBackendSmoke.scala) 通过。完整回归使用 `FOOTBALL_AI_ENABLED=0`，包括 GRF 演练与完整生涯 |

### P0.4 · 2026-12-31

业务服务内的局部导入已移到文件顶部。会话签发与校验在 IO 执行时读取时钟。财务资源首次读取后复用同一份不可变数据。按场分组的出场记录改用 [MatchAppearances](../backend/src/main/scala/services/matches/objects/apiTypes/MatchAppearances.scala)，供更衣室查询使用。复算有 53 个 DTO，业务消息仍为 113 个，公开路由和前端调用器各 52 个。

[BoardPolicyTest](../backend/src/test/scala/services/finance/BoardPolicyTest.scala) 验证重复读取、赛季切换、预算和转会估价。[PlayingMatchTest](../backend/src/test/scala/services/matches/PlayingMatchTest.scala) 验证分组、序列化和终场时刻替补上场，区分未登场与出场零毫秒。`sbt compile` 和 [FootballBackendSmoke](../backend/src/test/scala/services/system/FootballBackendSmoke.scala) 通过，覆盖账号会话、财务、更衣室、GRF 演练与完整生涯。

### P1 · T05 与 T06 · 2026-12-31

[战术版本历史](../frontend/src/pages/tactics/components/TacticHistory.tsx)接入新增的 [GetTacticHistory](../backend/src/main/scala/services/tactics/api/GetTacticHistoryMessage.scala)，复用 GetTactic 读取旧版详情。T06 在[页面内计算](../frontend/src/pages/tactics/functions/compareTactics.ts)，不增加消息。复算得到 126 个非 DTO 顶层类型、55 个顶层 DTO、114 个业务消息，其中 61 个内部、53 个公开。53 个调用器中有 46 个在生产源码直接实例化。

| 验证层次 | 证据 |
| --- | --- |
| 后端 | [TacticHistoryTest](../backend/src/test/scala/services/system/TacticHistoryTest.scala) 在同一日历时刻穿插另一套战术的保存，核对战术 V2、V3 分别对应生涯版本 1、3。保存 V4 后，原查询翻页仍只读到开局 V1。另测错队、独立生涯、非法游标和空页。[账号集成测试](../backend/src/test/scala/services/system/AccountBackendSmoke.scala) 覆盖跨账号 403、伪造 at 和指定历史版本。编译、独立测试与 FootballBackendSmoke 通过，包含 GRF 演练和完整生涯 |
| 前端 | [对比测试](../frontend/tests/tacticHistory.test.mjs) 区分改名、重排、条件、倾向、阵型和参数变化。去除重复规则，按组和跑动类型取最严格的人数上限。71 项测试、契约检查和生产构建通过。Vite 提示主包经最小化后仍超过 500 kB |
| 本机联调 | 使用临时开局库、Scala 后端与 Chromium。单版时未请求旧版详情。桌面端比较 V6 与 V7 的防守宽度、条目改名、传中倾向及套边人数上限。另一个请求保存 V8 后，原页面跨页比较 V1 与 V2，返回第一页仍以 V7 为最新。390 像素宽下可操作。草稿保留，查询未提交生涯。另核对 12 小时会话及过期后的 401 |

### P1 · M03 · 2026-12-31

[FindMatchPlanUses](tactics/match-plan-api.md#findmatchplanusesmessage) 已接入「战术设置 → 版本历史 → 比赛使用记录」。按原脚本复算有 126 个非 DTO 顶层类型、59 个顶层 DTO、115 个业务消息，其中 61 个内部、54 个公开。54 个前端调用器中有 47 个在生产源码直接实例化。

| 验证层次 | 证据 |
| --- | --- |
| 区间与权限 | [MatchPlanHistoryTest](../backend/src/test/scala/services/matches/MatchPlanHistoryTest.scala) 覆盖同毫秒事件排序、同版换人、切回旧版、对手隔离、简赛和序列化。[账号集成测试](../backend/src/test/scala/services/system/AccountBackendSmoke.scala) 核对跨账号 403、空版本集合与无效时间范围 400、开球时间上下界和历史可见性 |
| GRF | [VersionedTacticsSmoke](../backend/src/test/scala/services/system/VersionedTacticsSmoke.scala) 在真实确认窗口检查事务回滚、重复提交、仅保存与待确认。终场后读取旧版本仍可还原确认前的状态。`sbt compile`、独立测试及 FootballBackendSmoke 通过 |
| 本机验收 | 临时生涯中曼联对考文垂，开场采用 V2，中场提交 V3。确认前 V3 只有待确认记录。确认后分界为 2,700,000 毫秒、第 23 个事件。终场查询得到 V2 从 00:00 到 45:00，V3 从 45:00 到 90:00，两版合查计一场。未采用的 V1 无生效记录 |
| 前端 | [页面测试](../frontend/tests/matchPlanUses.test.mjs) 覆盖上海日期边界、缺少证据、场次计数和时钟精度。74 项前端测试、契约检查和生产构建通过。Vite 提示主包经最小化后仍超过 500 kB。Chromium 联调使用四个时点的测试库副本，核对报名、待确认、确认后和终场，以及日期筛选和 390 像素宽显示 |

### P1 · A01、S01、M08 · 2026-12-31

[阵容深度与排阵建议](frontend/frontend.md#阵容深度与排阵建议)已接入一线队、转会中心和比赛中心。[评分与分配规则](backend/scala-backend.md#阵容深度与排阵建议)在后端统一计算。按原口径复算，现有 126 个非 DTO 顶层类型、63 个顶层 DTO、118 个消息，其中 62 个内部消息含 12 个初始化消息，56 个公开消息均有前端调用器，49 个调用器在生产源码直接实例化。

| 验证层次 | 证据 |
| --- | --- |
| 位置与覆盖 | [PositionSuitabilityTest](../backend/src/test/scala/services/athlete/PositionSuitabilityTest.scala) 区分零分与未记录，核对能力变化和编解码。[DepthRulesTest](../backend/src/test/scala/services/squad/DepthRulesTest.scala) 检查一人多位、顺序稳定、锁定后缺口和总分最优 |
| 名单与报名 | [LineupRecommendationTest](../backend/src/test/scala/services/system/LineupRecommendationTest.scala) 在临时库验证伤停、人数不足、跨位补缺、非法锁定、历史版本、正式报名和只读性。三个消息共用一次后端编译和 FootballBackendSmoke，均通过 |
| 页面与联调 | [页面测试](../frontend/tests/lineupAdvice.test.mjs) 与其余测试共 77 项通过，生产构建通过，Vite 提示主包超过 500 kB。Chromium 联调验证草稿保留、锁定与主动采纳、390 像素宽转会页面、双方报名和跨账号访问控制 |
| 修正复测 | 曼联开局首次联调出现三名替补门将。限制为至多一名后，[LineupBenchTest](../backend/src/test/scala/services/matches/LineupBenchTest.scala)、名单集成测试和浏览器联调再次通过。实测 11 名首发、12 名替补，其中一名替补门将 |

### P2 · 轮换与出场 · 2026-12-31

第一阶段交付 A03、S02、S03、M09、M12 五个公开查询以及 M11、V05 两个内部消息。V05 解决球员版本只有版本号、时间由时间轴维护的问题。复算得到 126 个非 DTO 顶层类型、68 个 DTO、125 个消息，其中 64 个内部消息含 12 个初始化消息。61 个公开消息均有前端调用器，54 个调用器在生产源码直接实例化。按两倍估算还差 127 个消息。

| 验证层次 | 证据 |
| --- | --- |
| 规则与存储 | [RotationTest](../backend/src/test/scala/services/system/RotationTest.scala) 在临时库验证 45 分钟上场与 60 分钟红牌共同 15 分钟、三人无交集、转入前场次、简赛、替补未上、终场登场、恢复训练和旧版本读取 |
| 后端回归 | `sbt compile`、RotationTest 和 FootballBackendSmoke 通过，包含 GRF 演练和完整生涯。未修改比赛执行逻辑 |
| HTTP 与页面 | 用曼联对考文垂的临时完赛库联调[轮换与出场](frontend/frontend.md#轮换与出场)。11 名首发，两名所选球员共同 90 分钟。切回赛前版本无该场出场记录。五个查询均拒绝跨账号读取，核对无效时段、人数、未知版本及查询后版本不变。桌面和 390 像素宽度均已检查 |
| 前端 | [轮换测试](../frontend/tests/rotation.test.mjs)与其他测试共 80 项通过，生产构建通过，Vite 提示主脚本超过 500 kB |

### P2 · 球员来信与出场承诺 · 2026-12-31

[教练办公室和更衣室](frontend/frontend.md#球员来信与承诺)接入 D07 查询与 D08 答复。D02 计算关系分变化。为在转出和换帅时一并终止待办，增加内部消息 D12。新增 `PlayerRequest`、`RequestStatus` 和 `RequestReply` 三个领域类型。复算得到 129 个非 DTO 顶层类型、68 个 DTO、129 个消息，其中 66 个内部消息含 12 个初始化消息。63 个公开消息均有调用器，生产源码直接使用 56 个，按两倍估算还差 129 个消息。

| 验证层次 | 证据 |
| --- | --- |
| 规则与存储 | [PlayerRequestTest](../backend/src/test/scala/services/system/PlayerRequestTest.scala) 用两组临时生涯验证未报名、伤停、终场登场、追加追问、三种答复、越权、回滚、重试、换帅与旧版本。单场恰好 30 分钟兑现，两场各踢 1,799,999 和 1 毫秒仍然失约 |
| HTTP 与页面 | 在完赛库副本中预置三封待回复来信，用真实后端核对办公室跳转、答复写入私聊、关系分、刷新、历史版本、错误参数、跨账号拒绝和 390 像素宽度。三次答复推进 9 分钟，重复提交不多耗时。另核对卖出一人只终止其本人的承诺，重放交易返回相同回执 |
| 前端 | [来信测试](../frontend/tests/playerRequests.test.mjs)和其他测试共 82 项通过，接口类型检查与生产构建通过。Vite 提示主脚本超过 500 kB |
| 后端回归 | `sbt compile`、PlayerRequestTest、FootballBackendSmoke 通过，覆盖服务边界、事务、GRF 演练与完整生涯。球员来信的计分尚未传入引擎 |

### 更衣室关系简化

同队同方向只保留一个关系分。删除两个关系枚举，复算有 127 个非 DTO 类型、68 个 DTO 和 129 个业务消息。公开接口与前端调用器仍各 63 个，本次没有新增 API。

[关系分测试](../backend/src/test/scala/services/dressingroom/RelationshipScoreTest.scala)核对旧版本迁移和分值约束。[来信测试](../backend/src/test/scala/services/system/PlayerRequestTest.scala)覆盖连续六场未出场、重放和换帅。前端 82 项测试和构建通过。使用完赛库副本联调真实后端，核对三种回复、刷新后的正负分、历史状态及手机宽度。

### 球队会议与赛前态度

[更衣室](frontend/frontend.md#球队会议与赛前态度)调用 D09–D11。新增会议事实 TeamMeeting 和查询结果 MatchMotivation。当前共 128 个非 DTO 类型、69 个 DTO 和 132 个消息。公开消息和前端调用器各 66 个，直接使用 59 个。内部消息 66 个，含初始化 12 个。

[专项测试](../backend/src/test/scala/services/system/TeamMeetingTest.scala)覆盖会前与会后评分、兑现、开球冲突、换帅、筛选、回滚和重放。真实后端联调时在完赛库副本中同时处理三封来信，核对 15 分钟耗时、历史版本、私聊隔离、手机宽度和评分明细。赛前态度仅作预估。
