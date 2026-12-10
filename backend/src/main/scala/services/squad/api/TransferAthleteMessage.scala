package services.squad.api

import cats.effect.IO
import io.circe.{Decoder, Encoder, Json}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import io.circe.syntax.*
import java.sql.Connection
import services.career.objects.{CareerError, CareerEvent, CareerState}
import services.squad.objects.{AthleteId, TeamId}
import services.career.objects.apiTypes.{WorldUpdate, WorldWrite}
import services.squad.utils.SquadRules
import services.career.tables.WorldFrameTable.WorldFrameTable
import services.system.api.APIMessage

final case class TransferAthleteMessage(
  write: WorldWrite,
  athleteId: AthleteId,
  teamId: TeamId
) extends APIMessage[Either[CareerError, WorldUpdate]]:
  override def plan(connection: Connection): IO[Either[CareerError, WorldUpdate]] =
    val request = Json.obj(getClass.getSimpleName -> this.asJson)
    def update(change: CareerState => Either[CareerError, CareerState], event: CareerEvent): IO[Either[CareerError, WorldUpdate]] =
      WorldFrameTable.write(connection, write, request)(state => change(state).map(next => Vector(next -> event)))
    update(state => SquadRules.transfer(state, athleteId, teamId), CareerEvent.AthleteTransferred(athleteId, teamId))

object TransferAthleteMessage:
  given Encoder[TransferAthleteMessage] = deriveEncoder
  given Decoder[TransferAthleteMessage] = deriveDecoder
