package services.matches.api

import cats.effect.IO
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import java.sql.Connection
import services.career.objects.{CareerError, CareerId}
import services.matches.objects.{MatchFrame, MatchId}
import services.matches.tables.MatchPlaybackTable.MatchPlaybackTable
import services.system.api.APIMessage

final case class GetMatchPlaybackMessage(worldId: CareerId, matchId: MatchId, afterRevision: Long, throughRevision: Long)
    extends APIMessage[Either[CareerError, Vector[MatchFrame]]]:
  override def plan(connection: Connection): IO[Either[CareerError, Vector[MatchFrame]]] =
    if afterRevision < -1 || throughRevision < 0 || afterRevision > throughRevision then
      IO.pure(Left(CareerError.InvalidInput("Invalid match playback range")))
    else MatchPlaybackTable.read(connection, worldId, matchId, afterRevision, throughRevision).map(Right(_))

object GetMatchPlaybackMessage:
  given Encoder[GetMatchPlaybackMessage] = deriveEncoder
  given Decoder[GetMatchPlaybackMessage] = deriveDecoder
