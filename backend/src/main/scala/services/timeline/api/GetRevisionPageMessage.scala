package services.timeline.api

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import cats.effect.IO
import java.sql.Connection
import services.career.objects.CareerError
import services.career.objects.CareerError.*
import services.system.api.APIMessage
import services.career.objects.CareerId
import services.timeline.objects.apiTypes.{RevisionEntry, RevisionPage}
import services.timeline.tables.RevisionTable.RevisionTable
import services.timeline.tables.TimelineEventTable.TimelineEventTable

final case class GetRevisionPageMessage(worldId: CareerId, after: Long, limit: Int, throughRevision: Option[Long] = None)
    extends APIMessage[Either[CareerError, RevisionPage]]:
  def plan(connection: Connection): IO[Either[CareerError, RevisionPage]] =
    if limit < 1 || limit > 100 || after < -1 then IO.pure(Left(InvalidInput("Invalid page")))
    else ResolveRevisionMessage(worldId, throughRevision).plan(connection).flatMap {
      case Left(error) => IO.pure(Left(error))
      case Right(end) if after > end.revision => IO.pure(Left(InvalidInput("Invalid cursor")))
      case Right(end) =>
        for
          revisions <- RevisionTable.page(connection, worldId, after, end.revision, limit)
          last = revisions.lastOption.fold(after)(_._1.revision)
          records <- TimelineEventTable.list(connection, worldId, after, last)
        yield
          val events = records.groupMap(_._1)(_._2)
          val entries = revisions.map { (at, _) =>
            RevisionEntry(at.revision, at.instant, events(at.revision))
          }
          Right(RevisionPage(worldId, end.revision, entries, Option.when(last < end.revision)(last)))
    }

object GetRevisionPageMessage:
  given Encoder[GetRevisionPageMessage] = deriveEncoder
  given Decoder[GetRevisionPageMessage] = deriveDecoder
