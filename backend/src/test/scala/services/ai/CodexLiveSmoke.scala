package services.ai

import cats.effect.{IO, IOApp, Resource}
import io.circe.{Decoder, Json, JsonObject}
import io.circe.generic.semiauto.deriveDecoder
import io.circe.parser.parse
import java.sql.DriverManager
import services.ai.api.{GenerateStructuredMessage, GenerateTextMessage}
import services.ai.objects.AIRequest

/** Explicit opt-in only. Sends two synthetic requests to the local Codex login. */
object CodexLiveSmoke extends IOApp.Simple:
  final case class Reply(action: String, fee: Long)
  given Decoder[Reply] = deriveDecoder
  val schema = parse("""{"type":"object","additionalProperties":false,
    "properties":{"action":{"type":"string","enum":["offer","decline"]},"fee":{"type":"integer"}},
    "required":["action","fee"]}""").toOption.get
  private[ai] val connection = Resource.fromAutoCloseable(IO.blocking {
    Class.forName("org.sqlite.JDBC")
    DriverManager.getConnection("jdbc:sqlite::memory:")
  })

  def run: IO[Unit] =
    for
      job <- connection.use(GenerateTextMessage(AIRequest("只原样回复输入的两个汉字。", "开球")).plan)
      text <- job
      _ <- IO(assert(text.contains("开球"), text.left.toOption))
      req = AIRequest("将报价转换成给定格式。金额单位为欧元。", "报价 120 万欧元。", Json.obj())
      generate <- connection.use(GenerateStructuredMessage[Reply](req, schema).plan)
      answer <- generate(JsonObject.empty)
      _ <- IO(assert(answer.contains(Reply("offer", 1200000L)), answer.left.toOption))
      _ <- IO.println("Live Codex text and structured output passed")
    yield ()
