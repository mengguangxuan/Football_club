package services.dressingroom.api

import cats.effect.IO
import java.sql.Connection
import services.system.api.NoRequestMessage
import services.dressingroom.tables.TeamMeetingTable.TeamMeetingTableInitializer
import services.dressingroom.tables.ConversationTable.ConversationTableInitializer
import services.dressingroom.tables.PlayerRequestTable.PlayerRequestTableInitializer
import services.dressingroom.tables.RelationshipTable.RelationshipTableInitializer

final case class InitializeDressingRoomMessage() extends NoRequestMessage[Unit]:
  def plan(c: Connection): IO[Unit] =
    ConversationTableInitializer.initialize(c) *> RelationshipTableInitializer.initialize(c) *>
      PlayerRequestTableInitializer.initialize(c) *> TeamMeetingTableInitializer.initialize(c)
