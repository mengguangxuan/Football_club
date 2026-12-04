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

注册或登录后，首次进入的玩家从英超、西甲、意甲、德甲、法甲各四家俱乐部中选队。俱乐部名称是真实资料，球员、赛程、积分和董事会目标为原创开局。选择确认后，通过 API 创建本联赛的四队试玩存档和初始战术，并结算已踢完的前两轮。再次登录直接读取该账号的 SQLite 存档。先前未关联账号的演示存档仍保留在数据库中。

俱乐部名单参考各联赛的官方目录。[英超](https://www.premierleague.com/en/news/4365156) · [西甲](https://www.laliga.com/en-GB/laliga-easports/clubs) · [意甲](https://en.legaseriea.it/serie-a/standings?lang=en) · [德甲](https://www.bundesliga.com/en/bundesliga/clubs) · [法甲](https://ligue1.com/en/calendar/ligue1)

| 页面 | 可用操作 |
| --- | --- |
| 教练总览 | 查看董事会主席与球队目标、下一场、积分榜、球队体能和待完成训练，推进至比赛日。 |
| 比赛中心 | 确认开球、推进比赛、换人、查看事件和二维回放。 |
| 一线队 | 编辑首发和替补草案，开球时提交给后端。 |
| 战术板 | 分别编辑有球与无球站位和职责、传球方式、推进方向、逼抢和转换。比赛中可以保存并应用新版本。 |
| 训练日程 | 选择基础或战术训练、时段和参与球员，推进日历并查看结算记录。 |
| 更衣室 | 保存教练与球员的谈话原文，回查既往记录。 |

目前在浏览器内手动记录对话，AI 球员反应、转会谈判及合同财务属于后续功能。阵容草案在本次页面会话中编辑，最终提交的比赛方案和已保存的战术、训练、谈话存入后端。
