package services.matches.api

import cats.effect.IO
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import java.sql.Connection
import services.timeline.objects.ReadAt
import services.career.objects.{CareerError, CareerId}
import services.matches.objects.{Match, MatchId}
import services.matches.tables.MatchVersionTable.MatchVersionTable
import services.system.api.APIMessage

final case class GetMatchMessage(worldId: CareerId, matchId: MatchId, revision: Option[Long]) extends APIMessage[Either[CareerError, Match]]:
  override def plan(connection: Connection): IO[Either[CareerError, Match]] =
    MatchVersionTable.getAt(connection, worldId, revision.getOrElse(Long.MaxValue), matchId)
      .map(_.toRight(CareerError.Missing("Match not found"))).recover {
        case error: io.circe.DecodingFailure if error.message == services.matches.objects.DetailedMatch.incompatible =>
          Left(CareerError.InvalidState(error.message))
      }

object GetMatchMessage:
  def apply(at: ReadAt, matchId: MatchId): GetMatchMessage = GetMatchMessage(at.worldId, matchId, Some(at.revision))
  given Encoder[GetMatchMessage] = deriveEncoder
  given Decoder[GetMatchMessage] = deriveDecoder
