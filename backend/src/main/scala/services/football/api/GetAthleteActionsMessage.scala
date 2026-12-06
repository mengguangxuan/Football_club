package services.football.api

import cats.effect.IO
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import java.sql.Connection
import services.football.objects.*
import services.football.tables.WorldFrameTable.WorldFrameTable
import services.system.api.APIMessage

final case class GetAthleteActionsMessage(worldId: CareerId, teamId: TeamId, publicOnly: Option[Boolean] = None)
    extends APIMessage[Either[CareerError, Vector[AthleteAction]]]:
  override def plan(connection: Connection): IO[Either[CareerError, Vector[AthleteAction]]] =
    WorldFrameTable.athleteActions(connection, worldId, teamId, publicOnly.contains(true)).map(Right(_))

object GetAthleteActionsMessage:
  given Encoder[GetAthleteActionsMessage] = deriveEncoder
  given Decoder[GetAthleteActionsMessage] = deriveDecoder
