package services.dressingroom.api

import cats.effect.IO
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import java.sql.Connection
import services.career.objects.CareerError
import services.dressingroom.objects.PlayerRequest
import services.dressingroom.tables.PlayerRequestTable.PlayerRequestTable
import services.squad.api.GetRegisteredCoachMessage
import services.squad.objects.{CoachControl, TeamId}
import services.system.api.APIMessage
import services.timeline.objects.ReadAt

final case class GetPlayerRequestsMessage(at: ReadAt, teamId: TeamId)
    extends APIMessage[Either[CareerError, Vector[PlayerRequest]]]:
  def plan(c: Connection): IO[Either[CareerError, Vector[PlayerRequest]]] =
    GetRegisteredCoachMessage(at, teamId, at.instant).plan(c).flatMap {
      case Left(error) => IO.pure(Left(error))
      case Right(Some(coach)) if coach.control == CoachControl.Player =>
        PlayerRequestTable.read(c, at, teamId).map(all => Right(all.filter(_.coach == coach)))
      case _ => IO.pure(Right(Vector.empty))
    }

object GetPlayerRequestsMessage:
  given Encoder[GetPlayerRequestsMessage] = deriveEncoder
  given Decoder[GetPlayerRequestsMessage] = deriveDecoder
