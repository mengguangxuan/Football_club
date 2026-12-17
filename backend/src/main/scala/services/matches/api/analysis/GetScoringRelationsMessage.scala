package services.matches.api

import cats.effect.IO
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import java.sql.Connection
import services.career.objects.CareerId
import services.matches.objects.*
import services.matches.utils.RecordedMatch
import services.matches.utils.DirectScoring

final case class GetScoringRelationsMessage(worldId: CareerId, matchId: MatchId) extends MatchQuery[ScoringRelations]:
  override protected def summaryOnly: ScoringRelations = ScoringRelations(Vector.empty, Vector.empty, Vector.empty)

  private[matches] override def plan(connection: Connection, recording: RecordedMatch): IO[ScoringRelations] =
    IO.delay(DirectScoring.derive(recording.events, recording.playback, recording.teams))

object GetScoringRelationsMessage:
  given Encoder[GetScoringRelationsMessage] = deriveEncoder
  given Decoder[GetScoringRelationsMessage] = deriveDecoder
