package services.system.api

import cats.effect.IO
import io.circe.parser.decode
import io.circe.syntax.*
import java.sql.Connection
import java.util.Locale
import scala.reflect.ClassTag
import services.career.objects.CareerError
import services.timeline.api.TimelineWrite

/** Prepare under authentication. Only immutable server decisions cross the transaction gap. */
object DeferredRoute:
  type Prepare = (String, Connection) => IO[Either[(Int, io.circe.Json), IO[APIRoute]]]
  type Request = APIMessage[Either[CareerError, IO[TimelineWrite]]]

  def apply[M <: Request : ClassTag : io.circe.Decoder]: APIRoute =
    val name = summon[ClassTag[M]].runtimeClass.getSimpleName.stripSuffix("Message").toLowerCase(Locale.ROOT)
    def prepare(body: String, connection: Connection): IO[Either[(Int, io.circe.Json), IO[APIRoute]]] =
      decode[M](body) match
        case Left(e) => IO.pure(Left(400 -> APIRoute.errorBody("InvalidRequest", e.getMessage)))
        case Right(message) => message.plan(connection).map(_.left.map(APIRoute.failure).map { job =>
          job.map { commit =>
            APIRoute(name, (_, c) => commit.plan(c).map(_.left.map(APIRoute.failure).map(_.asJson)))
          }
        })
    APIRoute(name, (_, _) => IO.pure(Left(409 -> APIRoute.errorBody("InvalidState", "需要分阶段执行"))),
      Some(prepare))
