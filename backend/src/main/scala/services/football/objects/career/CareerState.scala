package services.football.objects

import io.circe.{Decoder, Encoder, Json}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class CareerState(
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
  conversations: Vector[CoachConversation],
  relationships: Vector[Relationship] = Vector.empty
)

object CareerState:
  given Encoder[CareerState] = deriveEncoder
  given Decoder[CareerState] = deriveDecoder[CareerState].prepare { cursor =>
    if cursor.downField("relationships").succeeded then cursor
    else cursor.withFocus(_.mapObject(_.add("relationships", Json.arr())))
  }
