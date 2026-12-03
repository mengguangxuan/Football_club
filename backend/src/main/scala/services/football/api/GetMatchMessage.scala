package services.football.api

import cats.effect.IO
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import java.sql.Connection
import services.football.objects.*
import services.football.utils.MatchRules
import services.system.api.APIMessage

final case class GetMatchMessage(worldId: CareerId, matchId: MatchId, revision: Option[Long]) extends APIMessage[Either[CareerError, Match]]:
  override def plan(connection: Connection): IO[Either[CareerError, Match]] =
    GetWorldMessage(worldId, revision).plan(connection).map(_.flatMap(frame => MatchRules.find(frame.state, matchId)))

object GetMatchMessage:
  given Encoder[GetMatchMessage] = deriveEncoder
  given Decoder[GetMatchMessage] = deriveDecoder
