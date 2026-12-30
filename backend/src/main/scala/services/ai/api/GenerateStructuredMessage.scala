package services.ai.api

import cats.effect.IO
import io.circe.{Decoder, Json, JsonObject}
import io.circe.parser.parse
import java.sql.Connection
import services.ai.objects.{AIError, AIRequest}
import services.ai.utils.OutputSchema
import services.system.api.APIMessage

final case class GenerateStructuredMessage[A: Decoder](request: AIRequest, schema: Json, retryTransient: Boolean = true)
    extends APIMessage[GenerateStructuredMessage.Turn[A]]:
  def plan(connection: Connection): IO[GenerateStructuredMessage.Turn[A]] =
    planWith(AIService.shared)

  private[ai] def planWith(service: IO[AIService]): IO[GenerateStructuredMessage.Turn[A]] = IO {
    if !OutputSchema.valid(schema) then _ => IO.pure(Left(AIError.InvalidRequest))
    else feedback =>
      val context = request.context.mapObject { base =>
        feedback.toIterable.foldLeft(base) { case (facts, (key, value)) =>
          if facts.contains(key) then facts else facts.add(key, value)
        }
      }
      service.flatMap(_.execute[A](request.copy(context = context), Some(schema), retryTransient) { text =>
        for
          json <- parse(text).left.map(_ => AIError.InvalidOutput)
          _ <- Either.cond(OutputSchema.matches(schema, json), (), AIError.InvalidOutput)
          value <- json.as[A].left.map(_ => AIError.InvalidOutput)
        yield value
      })
  }

object GenerateStructuredMessage:
  /** Empty feedback for the first turn. Subsequent validation feedback cannot replace the original facts. */
  type Turn[A] = JsonObject => IO[Either[AIError, A]]
