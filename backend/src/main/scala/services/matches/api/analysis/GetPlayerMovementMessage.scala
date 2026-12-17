package services.matches.api

import cats.effect.IO
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import java.sql.Connection
import services.career.objects.CareerId
import services.matches.objects.*
import services.matches.utils.RecordedMatch
import services.squad.objects.AthleteId
import services.matches.objects.apiTypes.PlayerTracking
import services.matches.utils.PlayerHeatmaps

final case class GetPlayerMovementMessage(worldId: CareerId, matchId: MatchId, athleteId: Option[AthleteId] = None) extends MatchQuery[Vector[PlayerTracking]]:
  override protected def summaryOnly: Vector[PlayerTracking] = Vector.empty

  private[matches] override def plan(connection: Connection, recording: RecordedMatch): IO[Vector[PlayerTracking]] =
    val frames = if recording.completePlayback || recording.detail.frames.isEmpty then recording.playback
      else recording.detail.frames.distinctBy(_.clock.minute)
    for
      maps <- IO.delay(PlayerHeatmaps.build(frames))
      players <- recording.appearances
    yield players.filter(p => athleteId.forall(_ == p.athleteId)).map { player =>
      val movement = recording.movement.movement(player.athleteId, player.teamId == recording.fixture.home)
      PlayerTracking(player.athleteId, player.teamId, movement, maps.getOrElse(player.athleteId, Vector.empty))
    }

object GetPlayerMovementMessage:
  given Encoder[GetPlayerMovementMessage] = deriveEncoder
  given Decoder[GetPlayerMovementMessage] = deriveDecoder
