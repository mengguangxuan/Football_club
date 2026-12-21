package services.dressingroom.api

import cats.data.EitherT
import cats.effect.IO
import cats.syntax.all.*
import java.sql.Connection
import services.career.objects.{CareerError, CareerEvent}
import services.dressingroom.tables.RelationshipTable.RelationshipTable
import services.dressingroom.utils.RelationshipRules
import services.matches.api.GetRecentMatchPlayersMessage
import services.squad.objects.{CoachAppointment, CoachControl}
import services.system.api.APIMessage
import services.timeline.api.ValidateStepMessage
import services.timeline.objects.WriteStep

final case class ReviewMatchParticipationMessage(step: WriteStep, coaches: Vector[CoachAppointment])
    extends APIMessage[Either[CareerError, Vector[CareerEvent]]]:
  def plan(c: Connection): IO[Either[CareerError, Vector[CareerEvent]]] =
    (for
      _ <- EitherT(ValidateStepMessage(step).plan(c))
      events <- EitherT.liftF(coaches.filter(_.control == CoachControl.Player).flatTraverse(review(c, _)))
    yield events).value

  private def review(c: Connection, active: CoachAppointment): IO[Vector[CareerEvent]] =
    val team = active.teamId
    for
      previous <- RelationshipTable.read(c, step.base, team)
      recent <- GetRecentMatchPlayersMessage(step.at, team, Some(active)).plan(c)
      (current, actions) = RelationshipRules.afterMatch(previous, step.at.instant, active, recent)
      _ <- RelationshipTable.append(c, step, team, current).whenA(previous != current)
    yield Option.when(previous != current)(CareerEvent.RelationshipsChanged(team)).toVector ++
      actions.map(CareerEvent.AthleteActed.apply)
