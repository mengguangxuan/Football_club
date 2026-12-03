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

final case class AppointCoachMessage(
  write: WorldWrite,
  teamId: TeamId,
  coachId: CoachId,
  control: CoachControl
) extends APIMessage[Either[CareerError, WorldUpdate]]:
  override def plan(connection: Connection): IO[Either[CareerError, WorldUpdate]] =
    val request = Json.obj(getClass.getSimpleName -> this.asJson)
    def update(change: CareerState => Either[CareerError, CareerState], event: CareerEvent): IO[Either[CareerError, WorldUpdate]] =
      WorldWrites(connection, write, request)(state => change(state).map(next => Vector(next -> event)))
    update(state => WorldRules.appoint(state, teamId, coachId, control), CareerEvent.CoachAppointed(teamId, coachId))

object AppointCoachMessage:
  given Encoder[AppointCoachMessage] = deriveEncoder
  given Decoder[AppointCoachMessage] = deriveDecoder
