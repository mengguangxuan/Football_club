package services.squad.api

import cats.effect.IO
import java.sql.Connection
import services.system.api.APIMessage
import services.squad.tables.RecruitmentClubTable.RecruitmentClubTableInitializer
import services.squad.tables.RecruitmentRosterTable.RecruitmentRosterTableInitializer

case object InitializeRecruitmentMessage extends APIMessage[Unit]:
  def plan(connection: Connection): IO[Unit] =
    RecruitmentClubTableInitializer.initialize(connection) *>
    RecruitmentRosterTableInitializer.initialize(connection)
