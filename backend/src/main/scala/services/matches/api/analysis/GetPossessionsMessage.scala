package services.matches.api

import cats.effect.IO
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import java.sql.Connection
import services.career.objects.CareerId
import services.squad.objects.TeamId
import services.matches.objects.*
import services.matches.utils.RecordedMatch

final case class GetPossessionsMessage(worldId: CareerId, matchId: MatchId, teamId: Option[TeamId] = None) extends MatchQuery[Vector[TeamPossession]]:
  override protected def summaryOnly: Vector[TeamPossession] = Vector.empty

  private[matches] override def plan(connection: Connection, recording: RecordedMatch): IO[Vector[TeamPossession]] =
    IO.delay(recording.periods.filter(p => teamId.forall(_ == p.teamId)))

object GetPossessionsMessage:
  given Encoder[GetPossessionsMessage] = deriveEncoder
  given Decoder[GetPossessionsMessage] = deriveDecoder
