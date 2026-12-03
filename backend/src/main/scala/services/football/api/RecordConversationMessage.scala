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
  coachReply: String,
  commitment: Option[StartCommitment]
) extends APIMessage[Either[WorldError, WorldUpdate]]:
  override def plan(connection: Connection): IO[Either[WorldError, WorldUpdate]] =
    val request = Json.obj(getClass.getSimpleName -> this.asJson)
    def update(change: WorldState => Either[WorldError, WorldState], event: WorldEvent): IO[Either[WorldError, WorldUpdate]] =
      WorldWrites(connection, write, request)(state => change(state).map(next => Vector(next -> event)))
    update(state => WorldRules.conversation(state, teamId, athleteId, playerStatement, coachReply, commitment), WorldEvent.ConversationRecorded(teamId, athleteId))

object RecordConversationMessage:
  given Encoder[RecordConversationMessage] = deriveEncoder
  given Decoder[RecordConversationMessage] = deriveDecoder
