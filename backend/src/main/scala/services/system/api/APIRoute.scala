package services.system.api

import services.career.objects.CareerError
import services.matches.objects.DetailedMatch
import cats.effect.IO
import io.circe.{Decoder, Encoder, Json}
import io.circe.parser.decode
import io.circe.syntax.*
import java.sql.Connection
import java.util.Locale
import scala.reflect.ClassTag

final case class APIRoute(
  name: String,
  run: (String, Connection) => IO[APIRoute.Result]
)

object APIRoute:
  type Result = Either[(Int, Json), Json]

  def apply[Message <: APIMessage[Either[CareerError, Response]]: ClassTag: Decoder, Response: Encoder]: APIRoute =
    withErrors[Message, Response, CareerError] {
      case CareerError.InvalidInput(text) => 400 -> errorBody("InvalidInput", text)
      case CareerError.InvalidState(text) => 409 -> errorBody("InvalidState", text)
      case CareerError.Conflict(text) => 409 -> errorBody("Conflict", text)
      case CareerError.Missing(text) => 404 -> errorBody("Missing", text)
    }

  def withErrors[Message <: APIMessage[Either[Failure, Response]]: ClassTag: Decoder, Response: Encoder, Failure](
    failure: Failure => (Int, Json)
  ): APIRoute =
    val name = summon[ClassTag[Message]].runtimeClass.getSimpleName.stripSuffix("Message").toLowerCase(Locale.ROOT)
    APIRoute(name, (body, connection) =>
      decode[Message](body) match
        case Left(error) => IO.pure(Left(400 -> errorBody("InvalidRequest", error.getMessage)))
        case Right(message) => message.plan(connection).map(_.left.map(failure).map(_.asJson)).recover {
          case error: io.circe.DecodingFailure if error.message == DetailedMatch.incompatible =>
            Left(409 -> errorBody("InvalidState", DetailedMatch.incompatible))
        }
    )

  def errorBody(code: String, message: String): Json =
    Json.obj("code" -> Json.fromString(code), "message" -> Json.fromString(message))
