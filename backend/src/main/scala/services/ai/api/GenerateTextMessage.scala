package services.ai.api

import cats.effect.IO
import services.ai.objects.{AIError, AIRequest}

/** Run after releasing the database connection. */
final case class GenerateTextMessage(request: AIRequest):
  def plan(): IO[Either[AIError, String]] =
    AIService.shared.flatMap(_.generate(request, None))
