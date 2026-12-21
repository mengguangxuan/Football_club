package services.matches.api

import cats.effect.IO
import io.circe.{Decoder, Encoder, Json}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import io.circe.parser.parse
import io.circe.syntax.*
import java.sql.Connection
import services.career.objects.{CareerError, CareerEvent}
import services.matches.objects.Tactic
import services.career.objects.apiTypes.{CareerChange, WorldUpdate, WorldWrite}
import services.matches.utils.TacticRules
import services.career.tables.WorldFrameTable.WorldFrameTable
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
    WorldFrameTable.write(connection, write, request, normalize) { state =>
      TacticRules.validate(tactic, state.tactics.findLast(_.id == tactic.id))
        .map(_ => CareerChange(state.copy(tactics = state.tactics :+ tactic), Vector(CareerEvent.TacticSaved(tactic.id, tactic.version))))
    }

object SaveTacticMessage:
  given Encoder[SaveTacticMessage] = deriveEncoder
  given Decoder[SaveTacticMessage] = deriveDecoder
