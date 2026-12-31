package services.matches.api

import cats.effect.IO
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import java.sql.Connection
import java.time.Instant
import services.career.objects.CareerError
import services.matches.objects.apiTypes.{MatchPlanUse, TacticVersionRef}
import services.matches.tables.MatchVersionTable.MatchVersionTable
import services.matches.utils.MatchPlanHistory
import services.squad.objects.TeamId
import services.system.api.APIMessage
import services.timeline.objects.ReadAt

final case class FindMatchPlanUsesMessage(
  at: ReadAt, teamId: TeamId, versions: Set[TacticVersionRef],
  from: Option[Instant] = None, until: Option[Instant] = None
) extends APIMessage[Either[CareerError, Vector[MatchPlanUse]]]:
  def plan(connection: Connection): IO[Either[CareerError, Vector[MatchPlanUse]]] =
    val start = from.getOrElse(Instant.MIN)
    val end = until.getOrElse(Instant.MAX)
    if versions.isEmpty || versions.exists(v => v.version < 1 || v.tacticId.value.isBlank) then
      IO.pure(Left(CareerError.InvalidInput("Expected tactic IDs and positive versions")))
    else if !start.isBefore(end) then IO.pure(Left(CareerError.InvalidInput("Invalid fixture range")))
    else
      MatchVersionTable.teamFixtures(connection, at.worldId, at.revision, teamId, start, end)
        .map(games => Right(games.flatMap(MatchPlanHistory.find(_, teamId, versions))))

object FindMatchPlanUsesMessage:
  given Encoder[FindMatchPlanUsesMessage] = deriveEncoder
  given Decoder[FindMatchPlanUsesMessage] = deriveDecoder
