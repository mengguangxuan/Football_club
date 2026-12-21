package services.matches.api

import cats.effect.IO
import java.sql.Connection
import java.time.Instant
import services.matches.objects.Match
import services.matches.tables.MatchVersionTable.MatchVersionTable
import services.squad.objects.TeamId
import services.system.api.APIMessage
import services.timeline.objects.ReadAt

/** Includes kickoff at from, excludes kickoff at until. */
final case class GetTeamFixturesMessage(at: ReadAt, team: TeamId, from: Instant, until: Instant)
    extends APIMessage[Vector[Match]]:
  def plan(connection: Connection): IO[Vector[Match]] = MatchVersionTable.teamFixtures(connection, at, team, from, until)
