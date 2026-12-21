package services.training.api

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import cats.effect.IO
import java.sql.Connection
import services.career.objects.CareerError
import services.training.objects.TrainingSession
import services.training.tables.TrainingTable.TrainingTable
import services.squad.objects.TeamId
import services.system.api.APIMessage
import services.timeline.objects.ReadAt

final case class GetTrainingSessionsMessage(at: ReadAt, teamId: TeamId)
    extends APIMessage[Either[CareerError, Vector[TrainingSession]]]:
  def plan(c: Connection): IO[Either[CareerError, Vector[TrainingSession]]] =
    TrainingTable.read(c, at).map(items => Right(items.filter(_.teamId == teamId)))

object GetTrainingSessionsMessage:
  given Encoder[GetTrainingSessionsMessage] = deriveEncoder
  given Decoder[GetTrainingSessionsMessage] = deriveDecoder
