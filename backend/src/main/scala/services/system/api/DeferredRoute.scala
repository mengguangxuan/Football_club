package services.system.api

import cats.effect.IO
import io.circe.parser.decode
import io.circe.syntax.*
import java.sql.Connection
import java.util.Locale
import scala.reflect.ClassTag
import services.career.objects.CareerError
import services.timeline.api.{ResolveRevisionMessage, TimelineWrite}
import services.ai.objects.AIError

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

  /** RouteAccess authenticates again after the job. No TimelineWrite or revision is reserved. */
  def read[M <: DeferredRead[A] : ClassTag : io.circe.Decoder, A: io.circe.Encoder]: APIRoute =
    query[M, AIError, A] {
      case AIError.Timeout => 504 -> APIRoute.errorBody("Timeout", "AI 请求超时，请重试")
      case AIError.InvalidOutput => 502 -> APIRoute.errorBody("InvalidOutput", "AI 返回内容未通过校验")
      case _ => 503 -> APIRoute.errorBody("Unavailable", "AI 服务暂时不可用")
    }

  def query[M <: DeferredQuery[E,A] : ClassTag : io.circe.Decoder, E, A: io.circe.Encoder](
      failure: E => (Int, io.circe.Json)): APIRoute =
    val name = summon[ClassTag[M]].runtimeClass.getSimpleName.stripSuffix("Message").toLowerCase(Locale.ROOT)
    def prepare: Prepare = (body, connection) => APIRoute.resolved[IO[APIRoute]](body, connection) { (trusted,c) =>
      decode[M](trusted) match
        case Left(e) => IO.pure(Left(400 -> APIRoute.errorBody("InvalidRequest", e.getMessage)))
        case Right(message) => message.plan(c).map(_.left.map(APIRoute.failure).map { job =>
          job.map { answer =>
            APIRoute(name, (_, check) =>
              ResolveRevisionMessage(message.at.worldId).plan(check).map {
                case Right(current) if current == message.at =>
                  answer.map(_.asJson).left.map(failure)
                case _ => Left(409 -> APIRoute.errorBody("Conflict", "生涯版本已改变，请刷新后重试"))
              })
          }
        })
    }
    APIRoute(name, (_, _) => IO.pure(Left(409 -> APIRoute.errorBody("InvalidState", "需要分阶段执行"))),
      Some(prepare))
