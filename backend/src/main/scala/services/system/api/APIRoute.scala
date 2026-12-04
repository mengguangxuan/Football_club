package services.system.api

import cats.effect.IO
import io.circe.{Decoder, Encoder, Json}
import io.circe.parser.decode
import io.circe.syntax.*
import java.sql.Connection
import java.util.Locale
import scala.reflect.ClassTag
import services.football.objects.CareerError

final case class APIRoute(
  name: String,
  run: (String, Connection) => IO[(Int, Json)]
)

object APIRoute:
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
        case Left(error) => IO.pure(400 -> errorBody("InvalidRequest", error.getMessage))
        case Right(message) => message.plan(connection).map {
          case Right(value) => 200 -> value.asJson
          case Left(error) => failure(error)
        }
    )

  def errorBody(code: String, message: String): Json =
    Json.obj("code" -> Json.fromString(code), "message" -> Json.fromString(message))
