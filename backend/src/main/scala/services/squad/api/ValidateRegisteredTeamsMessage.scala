package services.squad.api

import cats.effect.IO
import java.sql.Connection
import services.career.objects.CareerError
import services.squad.objects.TeamId
import services.squad.tables.TeamVersionTable.TeamVersionTable
import services.system.api.APIMessage
import services.timeline.objects.ReadAt

final case class ValidateRegisteredTeamsMessage(at: ReadAt, teams: Set[TeamId])
    extends APIMessage[Either[CareerError, Unit]]:
  def plan(connection: Connection): IO[Either[CareerError, Unit]] =
    TeamVersionTable.registered(connection, at, teams).map(known =>
      Either.cond(known, (), CareerError.Missing("Unknown team in this revision")))
