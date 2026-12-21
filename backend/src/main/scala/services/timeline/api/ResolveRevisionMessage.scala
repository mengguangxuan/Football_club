package services.timeline.api

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import cats.effect.IO
import java.sql.Connection
import services.career.objects.CareerError
import services.career.objects.CareerError.*
import services.system.api.APIMessage
import java.time.Instant
import services.career.objects.CareerId
import services.timeline.objects.ReadAt
import services.timeline.tables.RevisionTable.RevisionTable
import services.timeline.tables.TimelineHeadTable.TimelineHeadTable

final case class ResolveRevisionMessage(worldId: CareerId, revision: Option[Long] = None, time: Option[Instant] = None)
    extends APIMessage[Either[CareerError, ReadAt]]:
  def plan(connection: Connection): IO[Either[CareerError, ReadAt]] =
    val missing = Missing("Unknown timeline revision")
    TimelineHeadTable.current(connection, worldId).flatMap {
      case None => IO.pure(Left(missing))
      case Some(head) if time.isDefined && revision.isDefined =>
        IO.pure(Left(InvalidInput("Select a time or a revision")))
      case Some(head) if time.exists(_.isAfter(head.instant)) =>
        IO.pure(Left(InvalidInput("Requested time has not been simulated")))
      case Some(head) if revision.exists(r => r < 0 || r > head.revision) => IO.pure(Left(missing))
      case Some(head) => (revision, time) match
        case (Some(r), _) if r != head.revision =>
          RevisionTable.page(connection, worldId, r - 1, r, 1).map(_.headOption.map(_._1).toRight(missing))
        case (_, Some(t)) => RevisionTable.atTime(connection, worldId, t).map(_.toRight(missing))
        case _ => IO.pure(Right(head))
    }

object ResolveRevisionMessage:
  given Encoder[ResolveRevisionMessage] = deriveEncoder
  given Decoder[ResolveRevisionMessage] = deriveDecoder
