package services.dressingroom.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import java.time.Instant
import services.athlete.objects.AthleteId
import services.squad.objects.CoachAppointment

final case class TeamMeeting(id: Long, coach: CoachAppointment, startedAt: Instant, topic: String,
    opening: String, responses: Vector[(AthleteId, String)], decisions: Map[String, RequestReply])

object TeamMeeting:
  given Encoder[TeamMeeting] = deriveEncoder
  given Decoder[TeamMeeting] = deriveDecoder
