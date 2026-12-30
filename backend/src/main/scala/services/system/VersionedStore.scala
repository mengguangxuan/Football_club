package services.system

import cats.effect.IO
import java.sql.Connection
import services.athlete.api.InitializeAthleteMessage
import services.career.api.InitializeCareerMessage
import services.competition.api.InitializeCompetitionMessage
import services.matches.api.InitializeMatchesMessage
import services.tactics.api.InitializeTacticsMessage
import services.squad.api.InitializeSquadMessage
import services.finance.api.InitializeFinanceMessage
import services.timeline.api.InitializeTimelineMessage
import services.training.api.InitializeTrainingMessage
import services.dressingroom.api.InitializeDressingRoomMessage

private[system] object VersionedStore:
  def initialize(c: Connection): IO[Unit] =
    InitializeCareerMessage().plan(c) *> InitializeTimelineMessage().plan(c) *>
      InitializeAthleteMessage().plan(c) *> InitializeSquadMessage().plan(c) *>
      InitializeCompetitionMessage().plan(c) *> InitializeTacticsMessage().plan(c) *>
      InitializeMatchesMessage().plan(c) *> InitializeFinanceMessage().plan(c) *>
      InitializeTrainingMessage().plan(c) *> InitializeDressingRoomMessage().plan(c)
