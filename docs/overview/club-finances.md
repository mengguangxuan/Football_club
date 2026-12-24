# 俱乐部财务和转会结算

2026-12-24 · 英超 2026/27 现实开局

在转会中心展开「董事会预算说明与转会流水」，查看拨款依据和每笔交易。勾选「仅看预算内」按协议价筛选，尚未达成协议时按参考价估算。转出时选择接收队，可以看到买方预算和本队能拿到的金额。

## 五大联赛市场

英超 20 队继续参加比赛。西甲、意甲各 20 队，德甲、法甲各 18 队，仅参与转会。新增球队的年度游戏预算取 [Transfermarkt 快照阵容总身价](../../backend/src/main/resources/market-squads.json) 的 10%，最低 €5m，最高 €150m。这些模拟额度不代表俱乐部公开财报。成交后沿用相同的扣款和返还规则。

当前英超 GRF22 开局使用 2026-12-11 的 API-Football 招募名单和已导入的 [22 项能力估算](initial-player-ratings.md)。André Almeida 在两队同时出现，按身价快照归属桑坦德竞技。四个联赛共 2,366 名独立球员。俱乐部 ID 使用 market- 加 API-Football 球队编号。球员转会时保留原有 ID 和能力。

[生成脚本](../../backend/tools/build_market_values.py)读取本地 individual-opening.json、recruitment-2026-2026-12-11/squads.json 和 transfermarkt-2026-11.zip，结合[俱乐部与别名映射](../../backend/tools/european_values.py)同时生成五大联赛球员参考价和 76 队阵容总身价。总身价按整队快照计算，包含未能与游戏球员一一匹配的条目。球员参考价匹配到 2,394 人，其余 597 人使用未估值基准价。

## 数据来源

[财务表](../../backend/src/main/resources/club-finances.json)覆盖开局 20 队，保留英镑整数。公开数据沿用来源精度。各俱乐部报表合并范围和员工成本口径有差异，员工成本包括球员以外的雇员。税前损益正数为利润，负数为亏损，仅供展示。

| 范围 | 财年 | 营收、员工成本与税前损益 |
| --- | --- | --- |
| 曼联 | 2025/26 | [曼联全年业绩公告](https://www.sec.gov/Archives/edgar/data/1549107/000110465926109806/tm2625945d1_ex99-1.htm) |
| 利兹联 | 2024/25 | [PSRwatch 利兹联财报](https://psrwatch.com/insights/leeds-accounts-explained-2025) |
| 桑德兰、考文垂、赫尔城 | 2024/25 | [Salary Sport 俱乐部财报](https://salarysport.com/football/premier-league/finances/) |
| 其余 15 队 | 2024/25 | [Football Business News 汇总](https://www.footballbusinessnews.com/premier-league-wage-bills-2024-25-all-20-clubs-ranked/)和 [Matchday Finance 税前损益图](https://www.matchdayfinance.com/post/premier-league-financial-results-2024-25) |

夏窗支出和收入来自 [Squawka 引用的 Guardian 数据](https://www.squawka.com/en/news/premier-league/premier-league-net-spend-2026-27/)，统计截至 2026-09-03，未模拟分期付款。热刺税前损益采用分队图的亏损 £121m，与该页正文不同。

## 董事会模拟规则

[BoardPolicy](../../backend/src/main/scala/services/finance/utils/BoardPolicy.scala) 的参数由游戏设定，公开财报没有披露可用冬窗预算。

1. 上海时间 7 月 1 日开启新预算年度。按年营收的 22% 设额度。部分球队财报来自英冠，计入营收最低 £155m。员工成本超过计入营收的 80% 时用 18%。无财报的自定义球队暂用 €25m。
2. 仅 2026/27 扣除现实夏窗净支出。净卖出时增加预算。若剩余低于年度额度的四分之一，董事会补到四分之一。
3. 仅 2026/27 开局积分榜倒数三名且董事会目标为保级的球队追加 £20m。排名变化不会撤回或重复拨款。
4. 游戏内固定 £1 = €1.15。曼联的年度额度为 £149.072m，夏窗净支出 £102.5m，追加 £20m，可用 €76,557,800。
5. 签入按协议价成交，转出按[身价快照](../../frontend/src/pages/transfers/marketValues.json)全额成交。无估值球员基准价 €1m。买方支付全款，卖方 80% 可继续引援，20% 留给董事会。暂未实现工资合同、转会日期限制或银行现金流模拟。
6. 下一年度沿用财报参数，未花完的额度不结转。旧存档中上线前完成的转会不会补扣费用。修改基准财报或公式会改变既有存档的基础额度，发布新赛季数据时应分版本保留旧基准。

## 董事会和卖方谈判

每队每预算年度可向董事会申请一次，拒绝也计入。申请额为 €10,000 至 €100m，实际追加上限取年度额度的 20% 与 €30m 中较小值。董事会结合排名、球队财务和申请理由，可批准、部分批准、附条件批准或拒绝。附条件拨款在批准后累计卖人总价达到获批金额时一次到账，卖人返还另算。

选中目标球员后先询价，再按要价或更低金额报价。报价不能超过可用预算。按队内身价更高的人数分为 0–3、4–11、12 人以上三档，卖方底价分别为基准价的 115%、100%、90%。首次要价在底价上再加基准价的 15% 或 25%。低于底价四分之三的报价会被拒绝。按要价报价必定接受。其他报价可引发还价，低于底价不能成交。

「谈判助手」先建议按参考价试探，收到还价后取上次出价与最新要价的中间值，低于参考价时优先靠近参考价，且不超过要价。这是参考建议，不保证成交。若预算不足，助手会显示差额和按转出返还比例估算的卖人金额，不会自动花完预算。「帮我起草留言」仅在本机生成可编辑的草稿，点击询价或提交报价才会发送。

询价时卖方可解释球员特点，收到报价后只谈价格和买方提出的问题。转会中心用俱乐部中文名标明发言方。模型只能选择当前允许的结果，不会收到本地规则的示例台词。已保存的回复保持原文。

在「继续谈判」查看未谈妥的报价。卖方接受后，球员进入转会中心顶部的「待签入」，此时仍在原队，预算没有冻结或扣款。选择「办理签入」核对金额，点击「确认签入」才会付款并加入一线队。「暂不签入」保留协议。成交后可从回执直接查看一线队。确认签入时重新检查余额，球员归属变更或预算年度结束后协议失效。转出暂不与买方谈判。模型不可用时采用本地规则，详见[共享 AI 服务](../backend/ai-service.md)。

## 接口与事务

- POST /api/getmarketsquads 接收 worldId 和可选 revision，批量返回指定版本当前有效的球员归属。联赛筛选按当前所属球队计算。新增球队的 marketLeague 表示仅参加转会的联赛。推进日历时跳过这些球队。

- POST /api/requestbudget 接收 write、teamId、amountEur、reason。申请理由必填。
- POST /api/negotiatetransfer 接收 write、teamId、seller、athleteId、offerEur、reason。teamId 为玩家买方，首次询价 offerEur 为 null，随后填整数欧元，留言可为空。两类请求的 reason 最多 500 字。

- POST /api/getclubfinances 接收 worldId 和可选 revision，按该版本的预算年度返回全队预算、当年流水及决定记录 decisions（最新在前）。读取历史年度时指定当时的版本。
- POST /api/transferathlete 沿用 write、athleteId、teamId。交易须涉及玩家执教球队，原队至少保留 11 人，比赛进行中不可转会。签入须有双方就该球员达成的有效协议。基准价由 Scala 从构建时打包的身价表读取。更新价格后需同时重建前后端。
- squad 校验双方与归属，调用 finance/SettleTransferMessage 校验买方余额并登记一条双方共用的流水，随后更新归属。账本、归属、事件、回执共用事务。失败回滚，重试沿用原操作 ID。
