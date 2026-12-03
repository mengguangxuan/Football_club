package services.football.api

import cats.effect.IO
import io.circe.{Decoder, Encoder, Json}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import io.circe.parser.parse
import io.circe.syntax.*
import java.sql.Connection
import services.football.objects.*
import services.football.objects.apiTypes.{WorldUpdate, WorldWrite}
import services.football.utils.{WorldRules, WorldWrites}
import services.system.api.APIMessage

final case class SaveTacticMessage(
  write: WorldWrite,
  tactic: Tactic
) extends APIMessage[Either[CareerError, WorldUpdate]]:
  override def plan(connection: Connection): IO[Either[CareerError, WorldUpdate]] =
    val name = getClass.getSimpleName
    val request = Json.obj(name -> this.asJson)
    def normalize(stored: String): String =
      parse(stored).flatMap(_.hcursor.get[SaveTacticMessage](name))
        .fold(_ => stored, message => Json.obj(name -> message.asJson).noSpaces)
    WorldWrites(connection, write, request, normalize) { state =>
      WorldRules.saveTactic(state, tactic)
        .map(next => Vector(next -> CareerEvent.TacticSaved(tactic.id, tactic.version)))
    }

object SaveTacticMessage:
  given Encoder[SaveTacticMessage] = deriveEncoder
  given Decoder[SaveTacticMessage] = deriveDecoder
