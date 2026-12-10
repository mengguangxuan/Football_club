# 边线｜足球俱乐部前端

用两个终端启动 Scala 服务和前端。

```shell
cd backend
sbt run
```

```shell
cd frontend
npm ci
npm run dev
```

在浏览器打开 Vite 输出的本机地址，默认是 `http://127.0.0.1:5173/`。Vite 将同源的 `/api/` 请求转发到 `http://127.0.0.1:8080`。后端使用其他端口时，可在启动 Vite 前设置环境变量 `FOOTBALL_API_TARGET`。前端使用 React、TypeScript 和 Tailwind，运行 `npm run build` 可以检查类型并生成静态构建产物。

`src/apis/` 按后端服务分为 `accounts`、`career`、`matches`、`training`、`dressingroom` 和 `squad`。调用器放在所属服务目录，接口用到的类型放在该服务的 `objects/` 下。页面自己的状态类型仍由页面管理。`ApiMessage.ts` 和 `session.ts` 提供各服务共用的请求与会话处理。

注册或登录后，首次进入的玩家从英超、西甲、意甲、德甲、法甲各四家俱乐部中选队。试玩开局会创建本联赛的四队存档、初始战术和模拟结果。再次登录直接读取该账号的 SQLite 存档。先前未关联账号的演示存档仍保留在数据库中。

本机导入真实英超数据后，英超新存档优先使用导入的 20 队开局。已有生涯继续使用创建时的数据。其他联赛以及尚未导入真实数据的部署使用试玩开局。

俱乐部名单参考各联赛的官方目录。[英超](https://www.premierleague.com/en/news/4365156) · [西甲](https://www.laliga.com/en-GB/laliga-easports/clubs) · [意甲](https://en.legaseriea.it/serie-a/standings?lang=en) · [德甲](https://www.bundesliga.com/en/bundesliga/clubs) · [法甲](https://ligue1.com/en/calendar/ligue1)

| 页面 | 可用操作 |
| --- | --- |
| 教练总览 | 查看董事会主席与球队目标、下一场、积分榜、球队体能和待完成训练，推进至比赛日。 |
| 比赛中心 | 确认开球、推进比赛、换人、查看事件和二维回放。 |
| 一线队 | 编辑首发和替补草案，开球时提交给后端。 |
| 战术板 | 编辑和保存球队方案。GRF 比赛读取开球布阵和位置角色。临场编辑可保存供下场使用，临场换人在比赛中心操作。 |
| 训练日程 | 选择基础或战术训练、时段和参与球员，推进日历并查看结算记录。 |
| 更衣室 | 选择球员，主动发消息并查看模拟回复。可补录已有谈话，也可回查按球员归档的记录。更衣室动态展示当前关系和时间轴中的近期球员行动，可筛选公开发言并查看发布渠道和原文。 |

更衣室的回复目前由本地规则生成，会参考当前体能、出场记录和谈话主题。Codex 球员反应、转会谈判及合同财务属于后续功能。阵容草案在本次页面会话中编辑，最终提交的比赛方案和已保存的战术、训练、谈话存入后端。
