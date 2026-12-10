package services.dressingroom.objects

import services.squad.objects.{AthleteId, CoachAppointment}
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class CoachConversation(
  coach: CoachAppointment,
  athleteId: AthleteId,
  at: java.time.Instant,
  playerStatement: String,
  coachReply: String,
  initiatedBy: Option[ConversationSpeaker] = None
)

object CoachConversation:
  given Encoder[CoachConversation] = deriveEncoder
  given Decoder[CoachConversation] = deriveDecoder
