package services.matches.api

import cats.effect.IO
import java.sql.Connection
import services.career.objects.CareerId
import services.matches.objects.apiTypes.ArchivedReplay
import services.matches.tables.MatchReplayTable.MatchReplayTable
import services.system.api.APIMessage

final case class AppendArchivedReplaysMessage(worldId: CareerId, replays: Vector[ArchivedReplay])
    extends APIMessage[Unit]:
  def plan(connection: Connection): IO[Unit] =
    if replays.isEmpty then IO.unit
    else MatchReplayTable.append(connection, worldId, replays.sortBy(_.revision))
