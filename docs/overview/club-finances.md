# 俱乐部财务和转会结算

2026-12-24 · 英超 2026/27 现实开局

在转会中心展开「董事会预算说明与转会流水」，查看拨款依据和每笔交易。勾选「仅看预算内」可筛选能签入的球员。转出时选择接收队，可以看到买方预算和本队能拿到的金额。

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
5. 暂按[身价快照](../../frontend/src/pages/transfers/marketValues.json)全额成交。无估值球员统一费用 €1m。买方支付全款，卖方 80% 可继续引援，20% 留给董事会。暂未实现报价、工资合同、转会日期限制或银行现金流模拟。
6. 下一年度沿用财报参数，未花完的额度不结转。旧存档中上线前完成的转会不会补扣费用。修改基准财报或公式会改变既有存档的基础额度，发布新赛季数据时应分版本保留旧基准。

## 接口与事务

- POST /api/getclubfinances 接收 worldId 和可选 revision，按该版本的预算年度返回全队预算及当年流水。读取历史年度时指定当时的版本。
- POST /api/transferathlete 沿用 write、athleteId、teamId。交易须涉及玩家执教球队，原队至少保留 11 人，比赛进行中不可转会。成交金额由 Scala 从构建时打包的身价表读取。更新价格后需同时重建前后端。
- squad 校验双方与归属，调用 finance/SettleTransferMessage 校验买方余额并登记一条双方共用的流水，随后更新归属。账本、归属、事件、回执共用事务。失败回滚，重试沿用原操作 ID。
