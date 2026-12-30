package services.system

import cats.effect.IO
import io.circe.{Decoder, Json}
import io.circe.generic.semiauto.deriveDecoder
import io.circe.syntax.*
import java.sql.Connection
import services.accounts.objects.apiTypes.AccountSession
import services.ai.objects.AIError
import services.career.objects.CareerError
import services.system.api.{DeferredRead, DeferredRoute}
import services.timeline.objects.ReadAt

private[system] object DeferredReadRegression:
  /** Use the same authenticated read path as the assistant without contacting the model. */
  private final case class ProbeMessage(at: ReadAt, timeout: Boolean) extends DeferredRead[String]:
    def plan(connection: Connection): IO[Either[CareerError, IO[Either[AIError, String]]]] =
      IO.pure(Right(IO.blocking {
        assert(connection.isClosed, "AI job started before the preparation connection closed")
        if timeout then Left(AIError.Timeout) else Right("proposal")
      }))
  private given Decoder[ProbeMessage] = deriveDecoder

  def check(db: Database, session: AccountSession, current: ReadAt, logout: IO[Unit]): IO[Unit] =
    val route = DeferredRoute.read[ProbeMessage, String]
    def call(revision: Long, timeout: Boolean = false, during: IO[Unit] = IO.unit) =
      val body = Json.obj("worldId" -> current.worldId.asJson, "revision" -> revision.asJson,
        "timeout" -> timeout.asJson).noSpaces
      RouteAccess.deferred(route, body, Some(session.token), db, (trusted, c) =>
        route.prepare.get(trusted, c).map(_.map(job => job.flatTap(_ => during))))
    for
      ok <- call(current.revision)
      timed <- call(current.revision, timeout = true)
      stale <- call(current.revision - 1)
      expired <- call(current.revision, during = logout)
      _ <- IO {
        assert(ok == (200 -> "proposal".asJson))
        assert(timed._1 == 504 && stale._1 == 409 && expired._1 == 401)
      }
    yield ()
