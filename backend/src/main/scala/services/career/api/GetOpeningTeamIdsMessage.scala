package services.career.api

import cats.effect.IO
import java.sql.Connection
import services.career.tables.OpeningTable.OpeningTable
import services.squad.objects.TeamId
import services.system.api.NoRequestMessage

final case class GetOpeningTeamIdsMessage() extends NoRequestMessage[Set[TeamId]]:
  def plan(connection: Connection): IO[Set[TeamId]] =
    OpeningTable.latestPremierLeague(connection).map(_.fold(Set.empty[TeamId])(_.season.teams))
