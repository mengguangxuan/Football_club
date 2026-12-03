package services.football.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class CoachConversation(
  coach: CoachAppointment,
  athleteId: AthleteId,
  at: java.time.Instant,
  playerStatement: String,
  coachReply: String,
  commitment: Option[StartCommitment],
  priorMatchIds: Set[MatchId]
)

object CoachConversation:
  given Encoder[CoachConversation] = deriveEncoder
  given Decoder[CoachConversation] = deriveDecoder
