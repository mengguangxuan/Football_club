package services.football.api

import cats.effect.IO
import io.circe.{Decoder, Encoder, Json}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import io.circe.syntax.*
import java.sql.Connection
import services.football.objects.*
import services.football.objects.apiTypes.{WorldUpdate, WorldWrite}
import services.football.utils.{WorldRules, WorldWrites}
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
    WorldWrites(connection, write, request) { state =>
      WorldRules.conversation(state, teamId, athleteId, playerStatement, coachReply)
        .map(next => Vector(next -> CareerEvent.ConversationRecorded(teamId, athleteId)))
    }

object RecordConversationMessage:
  given Encoder[RecordConversationMessage] = deriveEncoder
  given Decoder[RecordConversationMessage] = deriveDecoder
