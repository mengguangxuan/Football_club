package services.finance.utils

import cats.effect.IO
import io.circe.{Decoder, Json, JsonObject}
import io.circe.generic.semiauto.deriveDecoder
import io.circe.syntax.*
import java.sql.Connection
import services.ai.api.GenerateStructuredMessage
import services.ai.objects.AIRequest
import scala.concurrent.duration.*

private[finance] final case class Choice(code: String, amount: Long, explanation: String)

private[finance] object DecisionOptions:
  type Decision = IO[(Choice, String, Boolean)]
  type Chooser = (String, String, Json, Vector[Choice]) => IO[Decision]
  private case class Reply(choice: String, message: String)
  private given Decoder[Reply] = deriveDecoder

  /** Only a server-generated option may be selected. The first is the offline decision. */
  def prepare(connection: Connection)(role: String, reason: String, facts: Json, choices: Vector[Choice]): IO[Decision] =
    val schema = Json.obj("type" -> "object".asJson, "additionalProperties" -> false.asJson,
      "required" -> List("choice", "message").asJson, "properties" -> Json.obj(
        "choice" -> Json.obj("type" -> "string".asJson, "enum" -> choices.map(_.code).asJson),
        "message" -> Json.obj("type" -> "string".asJson)))
    val seller = role == SellerBrief.role
    val options = choices.map { c =>
      val option = Json.obj("choice" -> c.code.asJson, "eur" -> c.amount.asJson)
      if seller then option else option.mapObject(_.add("meaning", c.explanation.asJson))
    }
    val instructions = if seller then SellerBrief.instructions else s"""你是足球经理游戏中的$role。结合实际情况、过往还价和对方理由选择一个可行选项。
      |拒绝绕过财务规则的要求。用简短中文第一人称解释你的选择，有留言时回应具体理由，无留言时只解释我方立场，不臆测对方意图。
      |金额和结果由系统显示，回复不要写数字、另提条件或透露内部底价。""".stripMargin
    val request = AIRequest(instructions, reason, facts.mapObject(_.add("options", options.asJson)))
    val fallback = (choices.head, choices.head.explanation, false)
    GenerateStructuredMessage[Reply](request, schema).plan(connection).map { generate =>
      generate(JsonObject.empty).map { response =>
        (for
          answer <- response.toOption
          choice <- choices.find(_.code == answer.choice)
          text = answer.message.trim
          if seller || (text.nonEmpty && text.length <= 240 && !text.exists(_.isDigit))
        yield (choice, text, true)).getOrElse(fallback)
      }.timeoutTo(22.seconds, IO.pure(fallback)).handleError(_ => fallback)
    }
