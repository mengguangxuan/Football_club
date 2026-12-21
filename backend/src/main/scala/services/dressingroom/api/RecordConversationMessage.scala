package services.dressingroom.api

import cats.effect.IO
import io.circe.{Decoder, Encoder, Json}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import io.circe.syntax.*
import java.sql.Connection
import services.career.objects.{CareerError, CareerEvent}
import services.athlete.objects.AthleteId
import services.squad.objects.TeamId
import services.career.objects.apiTypes.{CareerChange, WorldUpdate, WorldWrite}
import services.career.tables.WorldFrameTable.WorldFrameTable
import services.dressingroom.utils.DressingRoom
import services.squad.api.GetSquadAtMessage
import services.system.api.APIMessage

final case class RecordConversationMessage(
  write: WorldWrite,
  teamId: TeamId,
  athleteId: AthleteId,
  playerStatement: String,
  coachReply: String
) extends APIMessage[Either[CareerError, WorldUpdate]]:
  override def plan(connection: Connection): IO[Either[CareerError, WorldUpdate]] =
    val request = Json.obj(getClass.getSimpleName -> this.asJson)
    WorldFrameTable.writeSteps(connection, write, request) { state =>
      GetSquadAtMessage(state.squads, state.appointments, state.athletes, teamId, state.at).plan(connection).map { roster =>
        DressingRoom.conversation(state, roster, athleteId, playerStatement, coachReply)
          .map(next => Vector(CareerChange(next, Vector(CareerEvent.ConversationRecorded(teamId, athleteId)))))
      }
    }

object RecordConversationMessage:
  given Encoder[RecordConversationMessage] = deriveEncoder
  given Decoder[RecordConversationMessage] = deriveDecoder
