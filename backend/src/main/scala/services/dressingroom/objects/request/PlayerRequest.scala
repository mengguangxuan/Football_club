package services.dressingroom.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import java.time.Instant
import services.athlete.objects.AthleteId
import services.matches.objects.MatchId
import services.squad.objects.CoachAppointment

final case class PlayerRequest(
  id: String,
  coach: CoachAppointment,
  athleteId: AthleteId,
  openedAt: Instant,
  statement: String,
  missed: Vector[MatchId],
  status: RequestStatus,
  reply: Option[String] = None,
  checked: Vector[MatchId] = Vector.empty,
  bestMs: Int = 0,
  scoreChange: Int = 0
)

object PlayerRequest:
  given Encoder[PlayerRequest] = deriveEncoder
  given Decoder[PlayerRequest] = deriveDecoder
