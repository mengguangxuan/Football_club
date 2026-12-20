package services.squad.api

import cats.effect.IO
import java.sql.Connection
import services.system.api.APIMessage
import services.squad.tables.TeamVersionTable.TeamVersionTableInitializer
import services.squad.tables.CoachVersionTable.CoachVersionTableInitializer
import services.squad.tables.SquadMembershipTable.SquadMembershipTableInitializer
import services.squad.tables.CoachAppointmentTable.CoachAppointmentTableInitializer

case object InitializeSquadMessage extends APIMessage[Unit]:
  def plan(connection: Connection): IO[Unit] =
    TeamVersionTableInitializer.initialize(connection) *>
    CoachVersionTableInitializer.initialize(connection) *>
    SquadMembershipTableInitializer.initialize(connection) *>
    CoachAppointmentTableInitializer.initialize(connection)
