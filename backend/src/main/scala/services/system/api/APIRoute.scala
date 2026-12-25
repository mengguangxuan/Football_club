package services.system.api

import services.career.objects.CareerError
import services.matches.objects.DetailedMatch
import cats.effect.IO
import io.circe.{Decoder, Encoder, Json}
import io.circe.parser.{decode, parse}
import services.career.objects.CareerId
import services.timeline.api.ResolveRevisionMessage
import io.circe.syntax.*
import java.sql.Connection
import java.util.Locale
import scala.reflect.ClassTag

final case class APIRoute(
  name: String,
  run: (String, Connection) => IO[APIRoute.Result],
  prepare: Option[DeferredRoute.Prepare] = None
)

object APIRoute:
  type Result = Either[(Int, Json), Json]

  def apply[Message <: APIMessage[Either[CareerError, Response]]: ClassTag: Decoder, Response: Encoder]: APIRoute =
    withErrors[Message, Response, CareerError](failure)

  def failure(error: CareerError): (Int, Json) = error match
    case CareerError.InvalidInput(text) => 400 -> errorBody("InvalidInput", text)
    case CareerError.InvalidState(text) => 409 -> errorBody("InvalidState", text)
    case CareerError.Conflict(text) => 409 -> errorBody("Conflict", text)
    case CareerError.Missing(text) => 404 -> errorBody("Missing", text)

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

  /** Discard client-supplied read coordinates. Resolve the authorized world and exact revision. */
  def atRevision(route: APIRoute): APIRoute =
    route.copy(run = (body, c) => resolved(body, c)(route.run))

  private[api] def resolved[A](body: String, c: Connection)(
      run: (String, Connection) => IO[Either[(Int, Json), A]]): IO[Either[(Int, Json), A]] =
    val request = for
      json <- parse(body)
      world <- json.hcursor.get[CareerId]("worldId")
      revision <- json.hcursor.get[Option[Long]]("revision")
    yield (json, world, revision)
    request match
      case Left(e) => IO.pure(Left(400 -> errorBody("InvalidRequest", e.getMessage)))
      case Right((json, world, revision)) =>
        ResolveRevisionMessage(world, revision).plan(c).flatMap {
          case Left(_) => IO.pure(Left(404 -> errorBody("Missing", "Unknown timeline revision")))
          case Right(at) => run(json.mapObject(_.add("revision", at.revision.asJson)
            .add("at", at.asJson).add("effectiveAt", at.instant.asJson)).noSpaces, c)
        }

  def errorBody(code: String, message: String): Json =
    Json.obj("code" -> Json.fromString(code), "message" -> Json.fromString(message))
