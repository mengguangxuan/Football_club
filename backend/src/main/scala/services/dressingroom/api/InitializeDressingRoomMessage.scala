package services.dressingroom.api

import cats.effect.IO
import java.sql.Connection
import services.system.api.APIMessage
import services.dressingroom.tables.ConversationTable.ConversationTableInitializer
import services.dressingroom.tables.RelationshipTable.RelationshipTableInitializer

case object InitializeDressingRoomMessage extends APIMessage[Unit]:
  def plan(c: Connection): IO[Unit] =
    ConversationTableInitializer.initialize(c) *> RelationshipTableInitializer.initialize(c)
