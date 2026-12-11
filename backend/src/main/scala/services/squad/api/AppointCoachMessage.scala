package services.squad.api

import cats.effect.IO
import io.circe.{Decoder, Encoder, Json}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import io.circe.syntax.*
import java.sql.Connection
import services.career.objects.{CareerError, CareerEvent}
import services.squad.objects.{CoachControl, CoachId, TeamId}
import services.career.objects.apiTypes.{CareerChange, WorldUpdate, WorldWrite}
import services.squad.utils.SquadRules
import services.career.tables.WorldFrameTable.WorldFrameTable
import services.system.api.APIMessage

final case class AppointCoachMessage(
  write: WorldWrite,
  teamId: TeamId,
  coachId: CoachId,
  control: CoachControl
) extends APIMessage[Either[CareerError, WorldUpdate]]:
  override def plan(connection: Connection): IO[Either[CareerError, WorldUpdate]] =
    val request = Json.obj(getClass.getSimpleName -> this.asJson)
    WorldFrameTable.write(connection, write, request) { state =>
      SquadRules.appoint(state, teamId, coachId, control)
        .map(next => CareerChange(next, Vector(CareerEvent.CoachAppointed(teamId, coachId))))
    }

object AppointCoachMessage:
  given Encoder[AppointCoachMessage] = deriveEncoder
  given Decoder[AppointCoachMessage] = deriveDecoder
