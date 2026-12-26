package services.ai.api

import cats.effect.IO
import io.circe.{Decoder, Json}
import io.circe.parser.parse
import services.ai.objects.{AIError, AIRequest}
import services.ai.utils.OutputSchema

final case class GenerateStructuredMessage[A: Decoder](request: AIRequest, schema: Json, retryTransient: Boolean = true):
  def plan(): IO[Either[AIError, A]] = AIService.shared.flatMap(planWith)

  private[ai] def planWith(service: AIService): IO[Either[AIError, A]] =
    if !OutputSchema.valid(schema) then IO.pure(Left(AIError.InvalidRequest))
    else service.execute[A](request, Some(schema), retryTransient) { text =>
      for
        json <- parse(text).left.map(_ => AIError.InvalidOutput)
        _ <- Either.cond(OutputSchema.matches(schema, json), (), AIError.InvalidOutput)
        value <- json.as[A].left.map(_ => AIError.InvalidOutput)
      yield value
    }
