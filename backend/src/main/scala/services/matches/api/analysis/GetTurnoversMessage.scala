package services.matches.api

import cats.effect.IO
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import java.sql.Connection
import services.career.objects.CareerId
import services.squad.objects.TeamId
import services.matches.objects.*
import services.matches.utils.RecordedMatch
import services.matches.utils.TurnoverEffects

final case class GetTurnoversMessage(worldId: CareerId, matchId: MatchId, teamId: Option[TeamId] = None) extends MatchQuery[Vector[TurnoverImpact]]:
  override protected def summaryOnly: Vector[TurnoverImpact] = Vector.empty

  private[matches] override def plan(connection: Connection, recording: RecordedMatch): IO[Vector[TurnoverImpact]] =
    IO.delay {
      if !recording.tracked then Vector.empty
      else
        val losses = recording.changes.filter(c => teamId.forall(_ == c.before.teamId))
        TurnoverEffects.derive(losses, recording.events, recording.teams, recording.pitch.locate, recording.playback)
    }

object GetTurnoversMessage:
  given Encoder[GetTurnoversMessage] = deriveEncoder
  given Decoder[GetTurnoversMessage] = deriveDecoder
