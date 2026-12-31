package services.dressingroom.api

import cats.data.EitherT
import cats.effect.IO
import cats.syntax.all.*
import java.sql.Connection
import services.athlete.objects.AthleteId
import services.career.objects.{CareerError, CareerEvent}
import services.dressingroom.objects.RequestStatus
import services.dressingroom.tables.PlayerRequestTable.PlayerRequestTable
import services.dressingroom.utils.PlayerRequests
import services.squad.objects.TeamId
import services.system.api.APIMessage
import services.timeline.api.ValidateStepMessage
import services.timeline.objects.WriteStep

/** A departing player ends their own commitments. A change of coach ends the whole appointment's. */
final case class ClosePlayerRequestsMessage(step: WriteStep, teamId: TeamId, leaving: Option[AthleteId])
    extends APIMessage[Either[CareerError, Vector[CareerEvent]]]:
  def plan(c: Connection): IO[Either[CareerError, Vector[CareerEvent]]] =
    (for
      _ <- EitherT(ValidateStepMessage(step).plan(c))
      previous <- EitherT.liftF(PlayerRequestTable.read(c, step.base, teamId))
      closed = previous.collect {
        case r if PlayerRequests.active(r) && leaving.forall(_ == r.athleteId) =>
          r.copy(status = RequestStatus.Cancelled, scoreChange = 0)
      }
      _ <- EitherT.liftF(PlayerRequestTable.append(c, step, closed).whenA(closed.nonEmpty))
    yield closed.map(PlayerRequests.event)).value
