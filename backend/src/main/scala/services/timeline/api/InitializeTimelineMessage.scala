package services.timeline.api

import cats.effect.IO
import java.sql.Connection
import services.system.api.APIMessage
import services.timeline.tables.TimelineHeadTable.TimelineHeadTableInitializer
import services.timeline.tables.OperationTable.OperationTableInitializer
import services.timeline.tables.RevisionTable.RevisionTableInitializer
import services.timeline.tables.TimelineEventTable.TimelineEventTableInitializer

case object InitializeTimelineMessage extends APIMessage[Unit]:
  def plan(connection: Connection): IO[Unit] =
    TimelineHeadTableInitializer.initialize(connection) *>
    OperationTableInitializer.initialize(connection) *>
    RevisionTableInitializer.initialize(connection) *>
    TimelineEventTableInitializer.initialize(connection)
