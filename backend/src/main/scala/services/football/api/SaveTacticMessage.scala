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

final case class SaveTacticMessage(
  write: WorldWrite,
  tactic: Tactic
) extends APIMessage[Either[WorldError, WorldUpdate]]:
  override def plan(connection: Connection): IO[Either[WorldError, WorldUpdate]] =
    val request = Json.obj(getClass.getSimpleName -> this.asJson)
    def update(change: WorldState => Either[WorldError, WorldState], event: WorldEvent): IO[Either[WorldError, WorldUpdate]] =
      WorldWrites(connection, write, request)(state => change(state).map(next => Vector(next -> event)))
    update(state => WorldRules.saveTactic(state, tactic), WorldEvent.TacticSaved(tactic.id, tactic.version))

object SaveTacticMessage:
  given Encoder[SaveTacticMessage] = deriveEncoder
  given Decoder[SaveTacticMessage] = deriveDecoder
