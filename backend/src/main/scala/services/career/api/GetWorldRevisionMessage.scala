package services.career.api

import cats.effect.IO
import java.sql.Connection
import services.career.objects.{CareerError, CareerId}
import services.career.tables.WorldFrameTable.WorldFrameTable
import services.system.api.APIMessage
import services.matches.objects.DetailedMatch

/** Resolve the HTTP world's read boundary without decoding its career state. */
final case class GetWorldRevisionMessage(worldId: CareerId, revision: Option[Long])
    extends APIMessage[Either[CareerError, Long]]:
  def plan(connection: Connection): IO[Either[CareerError, Long]] =
    WorldFrameTable.revision(connection, worldId, revision).map {
      case None => Left(CareerError.Missing("World frame not found"))
      case Some((_, true)) => Left(CareerError.InvalidState(DetailedMatch.incompatible))
      case Some((value, false)) => Right(value)
    }
