package services.system

import cats.effect.IO
import java.sql.Connection
import services.athlete.api.InitializeAthleteMessage
import services.career.api.InitializeCareerRegistryMessage
import services.matches.api.InitializeMatchVersionsMessage
import services.squad.api.InitializeSquadMessage
import services.timeline.api.InitializeTimelineMessage

/** Isolated B1/B2 store. It has no dependency on legacy snapshots or replay tables. */
private[system] object VersionedStore:
  def initialize(c: Connection): IO[Unit] =
    InitializeCareerRegistryMessage.plan(c) *> InitializeTimelineMessage.plan(c) *>
      InitializeAthleteMessage.plan(c) *> InitializeSquadMessage.plan(c) *> InitializeMatchVersionsMessage.plan(c)
