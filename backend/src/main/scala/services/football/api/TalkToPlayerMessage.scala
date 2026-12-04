package services.football.api

import cats.effect.IO
import io.circe.{Decoder, Encoder, Json}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import io.circe.syntax.*
import java.sql.Connection
import services.football.objects.*
import services.football.objects.apiTypes.{WorldUpdate, WorldWrite}
import services.football.utils.{DressingRoom, WorldWrites}
import services.system.api.APIMessage

final case class TalkToPlayerMessage(write: WorldWrite, teamId: TeamId, athleteId: AthleteId, message: String)
  extends APIMessage[Either[CareerError, WorldUpdate]]:
  override def plan(connection: Connection): IO[Either[CareerError, WorldUpdate]] =
    WorldWrites(connection, write, Json.obj(getClass.getSimpleName -> this.asJson)) { state =>
      DressingRoom.talk(state, teamId, athleteId, message)
        .map(next => Vector(next -> CareerEvent.ConversationRecorded(teamId, athleteId)))
    }

object TalkToPlayerMessage:
  given Encoder[TalkToPlayerMessage] = deriveEncoder
  given Decoder[TalkToPlayerMessage] = deriveDecoder
