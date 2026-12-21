package services.matches.api

import cats.effect.IO
import java.sql.Connection
import services.career.objects.CareerId
import services.matches.objects.MatchId
import services.matches.objects.apiTypes.ArchivedReplay
import services.matches.tables.MatchReplayTable.MatchReplayTable
import services.system.api.APIMessage

final case class GetArchivedReplaysMessage(worldId: CareerId, requests: Vector[(Long, MatchId)])
    extends APIMessage[Vector[ArchivedReplay]]:
  def plan(connection: Connection): IO[Vector[ArchivedReplay]] =
    if requests.isEmpty then IO.pure(Vector.empty)
    else MatchReplayTable.read(connection, worldId, requests.distinct.sortBy(_._1))
