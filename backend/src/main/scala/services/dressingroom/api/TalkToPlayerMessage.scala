package services.dressingroom.api

import cats.effect.IO
import io.circe.{Decoder, Encoder, Json}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import io.circe.syntax.*
import java.sql.Connection
import services.career.objects.{CareerError, CareerEvent}
import services.squad.objects.{AthleteId, TeamId}
import services.career.objects.apiTypes.{CareerChange, WorldUpdate, WorldWrite}
import services.dressingroom.utils.DressingRoom
import services.career.tables.WorldFrameTable.WorldFrameTable
import services.squad.api.GetSquadAtMessage
import services.system.api.APIMessage

final case class TalkToPlayerMessage(write: WorldWrite, teamId: TeamId, athleteId: AthleteId, message: String)
  extends APIMessage[Either[CareerError, WorldUpdate]]:
  override def plan(connection: Connection): IO[Either[CareerError, WorldUpdate]] =
    WorldFrameTable.writeSteps(connection, write, Json.obj(getClass.getSimpleName -> this.asJson)) { state =>
      GetSquadAtMessage(state, teamId, state.at).plan(connection).map { roster =>
        DressingRoom.talk(state, roster, teamId, athleteId, message)
          .map(next => Vector(CareerChange(next, Vector(CareerEvent.ConversationRecorded(teamId, athleteId)))))
      }
    }

object TalkToPlayerMessage:
  given Encoder[TalkToPlayerMessage] = deriveEncoder
  given Decoder[TalkToPlayerMessage] = deriveDecoder
