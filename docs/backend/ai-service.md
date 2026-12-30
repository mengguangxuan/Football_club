# 后端共享 AI 服务

[Scala 模块](../../backend/src/main/scala/services/ai)提供两个内部消息。球员私聊、董事会预算、卖方谈判与战术助教共用进程内限流器，首次调用模型时初始化。无需建表、启动常驻模型服务或向浏览器提供通用模型接口。

## 调用方式

业务模块用自己的固定指令构造 AIRequest。input 放玩家原话，context 放允许当前角色知道的事实，history 放同一生涯、同一角色、同一谈判或话题的历史。每次运行独立的临时 Codex 会话，不自动加载上一次对话。只传与当前任务有关的数据。传入的内容会送到模型服务，不要包含账号、令牌、完整存档或角色不应知道的事实。

[任务类型](../../backend/src/main/scala/services/ai/objects/AITask.scala)由后端调用方指定。战术助教 T51 使用 `TacticTranslation`，首次翻译、格式修正与分项复核均默认使用 `gpt-6.3-astra`。董事会和卖方谈判等其余请求使用 `General`，默认是 `gpt-6-luna`。[共享服务](../../backend/src/main/scala/services/ai/api/AIService.scala)在每次请求中选择模型，两类任务共用并发和排队限制。前端和教练原话均无法指定模型。

```scala
import cats.effect.IO
import io.circe.Json
import java.sql.Connection
import services.ai.api.GenerateTextMessage
import services.ai.objects.{AIError, AIRequest, DialogueTurn}

val request = AIRequest(
  instructions = "你是球队助理教练，用一句话解释当前预算。禁止承诺拨款。",
  input = "我们还可以买人吗？",
  context = Json.obj("availableEur" -> Json.fromLong(1200000L)),
  history = Vector(DialogueTurn("先不买门将。", "好的。"))
)
def prepare(connection: Connection): IO[IO[Either[AIError, String]]] =
  GenerateTextMessage(request).plan(connection)
```

文本消息的外层 IO 只准备任务，内层 IO 在连接释放后执行。结构化输出使用 `GenerateStructuredMessage[A](request, schema).plan(connection)`，业务模块提供 Circe `Decoder[A]`。外层 IO 校验 schema 并返回 `Turn[A]`。首轮使用 `turn(JsonObject.empty)` 得到 `IO[Either[AIError, A]]`。战术复核可在同一任务上追加 `retry` 或 `review`，不能覆盖原始上下文中的字段。两轮均无需 JDBC 连接。见[可执行示例](../../backend/src/test/scala/services/ai/CodexLiveSmoke.scala)。

模型接收 JSON Schema，Scala 再检查结构和字段类型，最后执行解码。业务模块仍须复核金额、球员归属、合法动作及权限。

支持根对象、嵌套对象、数组、字符串及字符串枚举、布尔、数字、Long 范围整数和 null。对象须列出所有必填字段并设 additionalProperties 为 false。最多 8 层，schema 最大 32 KiB，超出支持范围返回 InvalidRequest。提示词含历史最多 64 KiB、32 轮，回复最多 64 KiB。

## 事务边界

两个内部消息都继承 `APIMessage`，只通过 `plan(connection)` 准备任务。四个业务入口通过 [DeferredRoute](../../backend/src/main/scala/services/system/api/DeferredRoute.scala) 和 [RouteAccess.deferred](../../backend/src/main/scala/services/system/RouteAccess.scala) 分三步执行。不要在路由事务内等待推理。

1. 短事务鉴权并读取指定版本，构造只含必要数据的请求，调用 AI 消息的 `plan(connection)`，把任务交给路由后释放连接。
2. 执行模型调用。用户可取消 IO。Disabled、Busy、Timeout、Unavailable、Authentication、RateLimited、Transient、InvalidRequest、InvalidOutput 或 Failed 均不会自动写入生涯。保留手动操作入口。
3. 重新鉴权。战术提案只在当前版本与读取版本一致时返回。写入由所属服务复核操作 ID 和版本，重放已提交的操作或提交新结果。注销后返回 401，过期的新操作或提案返回 409。

[财务决策](../../backend/src/main/scala/services/finance/utils/DecisionOptions.scala)只允许模型从后端给出的选项中选择，并附上简短解释。董事会获得球队资料、排名、预算和申请，卖方获得两队名称、球员姓名、首次询价时的能力特点、身价、队内身价更高的人数、本轮报价及加价幅度、该球员最近四轮记录及两家俱乐部之间最近三条卖方回复（用于避免重复）。玩家填写的理由和留言也会发送。财务服务等待上限为 22 秒，模型不可用或没有合法选择时采用首个规则选项。卖方措辞不合适时保留合法的价格决定，由本地短句表达。回复中的【价】由后端替换为所选转会费。存档记录回复来源，页面以俱乐部或董事会署名。重放已提交的操作不会再次调用模型。

[战术助教](../tactics/coach-tactics.md#一次请求内的复核)通过 `DeferredRoute.read` 在两次短事务之间生成并校验提案。一次玩家请求通常调用一次模型。格式、原话覆盖或规则校验出错，或模型判为不支持时，战术服务可集中复核一次。两轮结构化请求都传 `retryTransient = false`，避免叠加底层重试。超时、限流等服务故障不会触发纠错。其他业务沿用原有重试设置。

## 运行

从 backend 目录启动 JVM。需要 Python 3 和已登录的 Codex CLI，实测版本为 0.179.0。Windows JVM 使用 WSL 时，可沿用 GRF 的发行版配置。无发行版设置时使用本机 Python 和 Codex。WSL 中还会查找 ~/.local/bin/codex。首次调用时读取配置，改动后重启 JVM。

| 环境变量 | 默认行为 |
| --- | --- |
| FOOTBALL_AI_ENABLED | 默认启用，设为 0 可关闭 |
| FOOTBALL_AI_WSL_DISTRO | Windows 上默认沿用 FOOTBALL_GRF_WSL_DISTRO |
| FOOTBALL_AI_PYTHON | Linux 和 WSL 用 python3，原生 Windows 用 python |
| FOOTBALL_AI_CODEX | 可指定运行环境中的 Codex 可执行文件路径 |
| FOOTBALL_AI_MODEL | 通用任务默认 `gpt-6-luna`，仅影响 General |
| FOOTBALL_AI_TACTICS_MODEL | 自然语言战术翻译和复核默认 `gpt-6.3-astra`，独立于通用模型设置 |
| FOOTBALL_AI_PARALLELISM | 2 个并发，范围 1 到 8 |
| FOOTBALL_AI_WAITING | 允许另有 6 个等待，范围 0 到 64，超限直接返回 Busy |
| FOOTBALL_AI_TIMEOUT_SECONDS | 排队、生成和重试共 60 秒，范围 1 到 300。超时后另需清理进程 |
| FOOTBALL_AI_RETRIES | 仅对识别出的瞬时故障重试一次，范围 0 到 2 |

[Python 适配器](../../backend/tools/codex_bridge.py)通过标准输入接收请求，在临时目录运行 [Codex exec](https://learn.chatgpt.com/docs/non-interactive-mode)。使用只读沙箱、临时会话，禁用 shell、联网搜索、插件、应用、钩子及子代理。进程日志只返回分类错误。游戏请求显式传递 --model，失败时不会自动切换到其他模型。独立运行的开发用 Codex 继续使用自己的配置。Scala 日志记录任务、实际请求的模型、模式、状态和耗时，不记录请求正文和回复。CLI 故障分类按诊断文本识别，未知故障归 Failed。每次请求有进程启动成本。

## 验证

- 离线单元验证用 `sbt "Test / runMain services.ai.AIRegression"`。Linux 或 WSL 下运行 `FOOTBALL_AI_ENABLED=0 sbt "Test / runMain services.system.FootballBackendSmoke"` 会一并执行 [OfflineAIRegression](../../backend/src/test/scala/services/system/OfflineAIRegression.scala)，检查四个业务入口及过期写入。Python 适配层运行 `python3 -m unittest discover -s tools -p test_codex_bridge.py`。
- 实际调用用 `sbt "Test / runMain services.ai.CodexLiveSmoke"`。会用本机登录状态发送两条固定测试输入，消耗模型额度。日常回归不会执行此项。

## 更衣室私聊

[TalkToPlayerMessage](../../backend/src/main/scala/services/dressingroom/api/TalkToPlayerMessage.scala) 沿用 `POST /api/talktoplayer` 和原有写入回执。首次事务校验生涯版本、教练、球员归属与消息，已完成操作直接重放回执。事务外通过 General 模型生成文本，随后重新认证并按原操作 ID 和版本提交。过期结果不会写入新版本。

[PlayerReply](../../backend/src/main/scala/services/dressingroom/utils/PlayerReply.scala) 提供姓名、位置、体能、可用性、最近一场可核实的出场记录以及同一任职和球员最近六轮对话，每条历史发言最多取 500 字。聊天仅保存谈话并记录事件。新回复的 `aiGenerated` 为 true 表示 Codex，为 false 表示本地规则。停用、超时、服务报错、空白或超过 300 字等无效回复会采用本地规则。旧记录和手动补录没有来源标记。离线执行完整生涯测试时设置 `FOOTBALL_AI_ENABLED=0`。
