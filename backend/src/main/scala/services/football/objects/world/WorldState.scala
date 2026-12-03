package services.football.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class WorldState(
  at: java.time.Instant,
  seed: Long,
  athletes: Vector[Athlete],
  teams: Vector[Team],
  coaches: Vector[Coach],
  squads: Vector[SquadMembership],
  appointments: Vector[CoachAppointment],
  seasons: Vector[CompetitionSeason],
  tactics: Vector[Tactic],
  matches: Vector[Match],
  training: Vector[TrainingSession],
  conversations: Vector[CoachConversation]
)

object WorldState:
  given Encoder[WorldState] = deriveEncoder
  given Decoder[WorldState] = deriveDecoder
