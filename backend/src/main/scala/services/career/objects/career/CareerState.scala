package services.career.objects

import services.competition.objects.CompetitionSeason
import services.dressingroom.objects.{CoachConversation, Relationship}
import services.matches.objects.{DetailedMatch, Tactic}
import services.athlete.objects.Athlete
import services.squad.objects.{Coach, CoachAppointment, SquadMembership, Team}
import services.training.objects.TrainingSession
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
  training: Vector[TrainingSession],
  conversations: Vector[CoachConversation],
  relationships: Vector[Relationship] = Vector.empty
)

object CareerState:
  given Encoder[CareerState] = deriveEncoder
  private val read = deriveDecoder[CareerState].prepare { cursor =>
    if cursor.downField("relationships").succeeded then cursor
    else cursor.withFocus(_.mapObject(_.add("relationships", Json.arr())))
  }
  given Decoder[CareerState] = Decoder.instance { cursor =>
    if cursor.downField("matches").focus.exists(value => !value.asArray.exists(_.isEmpty)) then
      Left(io.circe.DecodingFailure(DetailedMatch.incompatible, cursor.history))
    else read(cursor)
  }
