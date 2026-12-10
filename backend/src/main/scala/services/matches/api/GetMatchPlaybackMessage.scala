package services.matches.api

import cats.effect.IO
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import java.sql.Connection
import services.career.objects.{CareerError, CareerId}
import services.matches.objects.{MatchFrame, MatchId}
import services.matches.tables.MatchPlaybackTable.MatchPlaybackTable
import services.system.api.APIMessage

final case class GetMatchPlaybackMessage(worldId: CareerId, matchId: MatchId, afterMinute: Int, throughMinute: Int)
    extends APIMessage[Either[CareerError, Vector[MatchFrame]]]:
  override def plan(connection: Connection): IO[Either[CareerError, Vector[MatchFrame]]] =
    if afterMinute < 0 || throughMinute > 90 || afterMinute > throughMinute then
      IO.pure(Left(CareerError.InvalidInput("Invalid match playback range")))
    else MatchPlaybackTable.read(connection, worldId, matchId, afterMinute, throughMinute).map(Right(_))

object GetMatchPlaybackMessage:
  given Encoder[GetMatchPlaybackMessage] = deriveEncoder
  given Decoder[GetMatchPlaybackMessage] = deriveDecoder
