package services.matches.api

import cats.effect.IO
import java.sql.Connection
import java.time.Instant
import services.matches.objects.Match
import services.matches.tables.MatchVersionTable.MatchVersionTable
import services.system.api.APIMessage
import services.timeline.objects.ReadAt

final case class GetScheduledBeforeMessage(at: ReadAt, until: Instant) extends APIMessage[Vector[Match]]:
  def plan(c: Connection): IO[Vector[Match]] = MatchVersionTable.scheduledBefore(c, at, until)
