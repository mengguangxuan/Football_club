package services.matches.api

import cats.effect.IO
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import java.sql.Connection
import java.time.Instant
import services.career.objects.{CareerError, CareerId}
import services.matches.objects.Match
import services.matches.tables.MatchVersionTable.MatchVersionTable
import services.squad.objects.TeamId
import services.system.api.APIMessage
import services.timeline.objects.ReadAt

/** Includes kickoff at from, excludes kickoff at until. */
final case class GetTeamFixturesMessage(worldId: CareerId, teamId: TeamId, from: Instant, until: Instant,
    revision: Option[Long] = None) extends APIMessage[Either[CareerError, Vector[Match]]]:
  def plan(connection: Connection): IO[Either[CareerError, Vector[Match]]] =
    if !from.isBefore(until) then IO.pure(Left(CareerError.InvalidInput("Invalid fixture range")))
    else MatchVersionTable.teamFixtures(connection, worldId, revision.getOrElse(Long.MaxValue), teamId, from, until)
      .map(Right(_))

object GetTeamFixturesMessage:
  def apply(at: ReadAt, team: TeamId, from: Instant, until: Instant): GetTeamFixturesMessage =
    GetTeamFixturesMessage(at.worldId, team, from, until, Some(at.revision))
  given Encoder[GetTeamFixturesMessage] = deriveEncoder
  given Decoder[GetTeamFixturesMessage] = deriveDecoder
