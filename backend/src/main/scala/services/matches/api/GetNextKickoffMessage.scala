package services.matches.api

import cats.effect.IO
import java.sql.Connection
import java.time.Instant
import services.matches.tables.MatchVersionTable.MatchVersionTable
import services.system.api.APIMessage
import services.timeline.objects.ReadAt

final case class GetNextKickoffMessage(at: ReadAt, through: Instant) extends APIMessage[Option[Instant]]:
  def plan(connection: Connection): IO[Option[Instant]] = MatchVersionTable.nextKickoff(connection, at, through)
