# 个人初始能力

2026–27 名单按 API-Football 的稳定球员 ID 匹配 2024–25 赛季数据。来源见[球员统计接口](https://www.api-football.com/documentation-v3#tag/Players)及[套餐限制](https://www.api-football.com/pricing)。本机免费账号在 2026-12-23 实测可用赛季为 2022 到 2024，单次查询最多三页。初次下载优先英超开局球队，其余联赛覆盖不完整。免费额度恢复后可以重新运行下载命令继续补充。

## 本机首批覆盖

| 范围 | 比赛统计 | 仅身体和名单资料 | 仅名单 | 合计 |
| --- | ---: | ---: | ---: | ---: |
| 英超开局 | 310 | 35 | 280 | 625 |
| 其他四个联赛引援库 | 298 | 68 | 2000 | 2366 |
| 全部 | 608 | 103 | 2280 | 2991 |

一名球员在引援名单中出现两次，按同一 ID 保存一份能力。全部 2,991 人共有 795 种能力组合，其中英超 408 种。后续补充数据后以新开局对应的统计为准。

## 解释能力值

[估算公式](../../backend/tools/player_ratings.py)使用 GRF 的 22 个键。模型 grf22-estimate-v1 是供游戏平衡测试的启发式模型，未做真实能力标定。每个人保留独立记录，不添加随机扰动。同位置、同年龄且缺少更多资料时，估值会相同。

- MatchStats 使用该赛季已下载记录中出场分钟最多的一条赛事记录。按 ID 匹配，同一人可能转队或被多页收录，避免叠加重复统计。比赛样本保留赛事 ID 和分钟数。此处分钟数不代表所有赛事的合计。
- BodyProfile 无正出场分钟，仅用可用身高、体重和名单资料。Roster 仅使用位置与已知年龄，缺年龄按 26 岁中性值处理。
- 位置基准预留提升空间。按 90 分钟比较射门、关键传球、过人、抢断、拦截和扑救等频率，按公式 `分钟数 / (分钟数 + 720)`降低小样本权重。射正、过人、对抗的成功率另按尝试次数收缩。缺失字段不按零次处理。未将 passes.accuracy 直接解释为百分比。
- 速度、加速度、射门力量、头球、凌空射门和心理等缺乏直接测量，使用年龄、身体数据或相关行为作弱推断。最终存储范围为 0.1 到 0.99。赛季和联赛环境不同会引入偏差。能力与生涯体能独立，训练及赛后成长不在本次范围内。

## 生成与导入

从 backend 目录运行。名单、积分表、赛程及四个引援联赛快照沿用[开局准备流程](../backend/scala-backend.md)。预算是本次最多请求数，已有缓存不重复下载。只重算时跳过第一条。

```powershell
python tools/download_player_stats.py --season 2024 --key-file ../API_football.md --budget 90
python tools/build_player_ratings.py --recruitment data/import/recruitment-2026-2026-12-11/squads.json --season 2024 --output data/import/grf-ratings.json
python tools/build_premier_league_opening.py --ratings data/import/grf-ratings.json --cutoff 2026-12-04 --standings data/import/standings-2026-12-03.csv --fixtures data/import/openfootball.json --output data/import/individual-opening.json
$env:FOOTBALL_DB_PATH = "data/football-grf22.sqlite3"
sbt "runMain services.system.ImportRatedOpening data/import/individual-opening.json data/import/recruitment-2026-2026-12-11/squads.json data/import/grf-ratings.json"
sbt run
```

本机已导入时，只需在启动后端的进程设置 FOOTBALL_DB_PATH 并按[引擎说明](../grf/grf-manager-status.md)配置新引擎。数据文件、下载缓存和密钥均不进 Git。重复导入相同开局 ID 会拒绝写入，重新估算后内容变化会生成新 ID。完整导入在同一事务内写入开局、引援名单和 athlete 服务私有的 athlete_initial_ratings。每条初值由 opening_id 和 athlete_id 唯一定位。已有生涯及其报名快照继续沿用原值。

英超新生涯从已验证开局创建 athlete_versions。其余俱乐部只建立引援资料，不会自动加入英超生涯。个人资料不通过全局可写表共享。测试运行 python -B tools/test_player_ratings.py。
