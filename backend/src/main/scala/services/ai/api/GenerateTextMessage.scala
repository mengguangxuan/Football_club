package services.ai.api

import cats.effect.IO
import java.sql.Connection
import services.ai.objects.{AIError, AIRequest}
import services.system.api.APIMessage

/** Only the returned job may contact the model, after the transaction has closed. */
final case class GenerateTextMessage(request: AIRequest) extends APIMessage[IO[Either[AIError, String]]]:
  def plan(connection: Connection): IO[IO[Either[AIError, String]]] =
    IO.pure(AIService.shared.flatMap(_.generate(request, None)))
