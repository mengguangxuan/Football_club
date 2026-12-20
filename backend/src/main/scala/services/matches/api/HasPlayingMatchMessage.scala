package services.matches.api

import cats.effect.IO
import java.sql.Connection
import services.matches.tables.MatchVersionTable.MatchVersionTable
import services.system.api.APIMessage
import services.timeline.objects.ReadAt

final case class HasPlayingMatchMessage(at: ReadAt) extends APIMessage[Boolean]:
  def plan(connection: Connection): IO[Boolean] = MatchVersionTable.hasPlaying(connection, at)
