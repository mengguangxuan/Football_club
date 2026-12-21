package services.dressingroom.api

import cats.effect.IO
import io.circe.{Decoder, Encoder, Json}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import io.circe.syntax.*
import java.sql.Connection
import services.career.objects.{CareerError, CareerEvent}
import services.matches.api.GetRecentMatchPlayersMessage
import services.timeline.objects.ReadAt
import services.athlete.objects.AthleteId
import services.squad.objects.TeamId
import services.career.objects.apiTypes.{CareerChange, WorldUpdate, WorldWrite}
import services.dressingroom.utils.DressingRoom
import services.career.tables.WorldFrameTable.WorldFrameTable
import services.squad.api.GetSquadAtMessage
import services.system.api.APIMessage

final case class TalkToPlayerMessage(write: WorldWrite, teamId: TeamId, athleteId: AthleteId, message: String)
  extends APIMessage[Either[CareerError, WorldUpdate]]:
  override def plan(connection: Connection): IO[Either[CareerError, WorldUpdate]] =
    WorldFrameTable.writeSteps(connection, write, Json.obj(getClass.getSimpleName -> this.asJson)) { state =>
      val at = ReadAt(write.worldId, write.expectedRevision, state.at)
      for
        roster <- GetSquadAtMessage(state.squads, state.appointments, state.athletes, teamId, state.at).plan(connection)
        recent <- GetRecentMatchPlayersMessage(at, teamId, None).plan(connection)
        player = recent.headOption.flatMap(_._2.find(_.athleteId == athleteId))
      yield
        DressingRoom.talk(state, roster, teamId, athleteId, message, player)
          .map(next => Vector(CareerChange(next, Vector(CareerEvent.ConversationRecorded(teamId, athleteId)))))
    }

object TalkToPlayerMessage:
  given Encoder[TalkToPlayerMessage] = deriveEncoder
  given Decoder[TalkToPlayerMessage] = deriveDecoder
