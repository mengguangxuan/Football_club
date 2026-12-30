package services.squad.api

import cats.effect.IO
import java.sql.Connection
import services.system.api.NoRequestMessage
import services.squad.tables.RecruitmentClubTable.RecruitmentClubTableInitializer
import services.squad.tables.RecruitmentRosterTable.RecruitmentRosterTableInitializer

final case class InitializeRecruitmentMessage() extends NoRequestMessage[Unit]:
  def plan(connection: Connection): IO[Unit] =
    RecruitmentClubTableInitializer.initialize(connection) *>
    RecruitmentRosterTableInitializer.initialize(connection)
