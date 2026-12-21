package services.dressingroom.api

import cats.data.EitherT
import cats.effect.IO
import cats.syntax.all.*
import java.sql.Connection
import services.career.objects.{CareerError, CareerEvent}
import services.dressingroom.tables.RelationshipTable.RelationshipTable
import services.dressingroom.utils.RelationshipRules
import services.matches.api.GetRecentMatchPlayersMessage
import services.matches.objects.{Match, MatchState}
import services.squad.objects.{CoachControl, TeamId}
import services.system.api.APIMessage
import services.timeline.api.ValidateStepMessage
import services.timeline.objects.WriteStep

final case class ReviewMatchParticipationMessage(step: WriteStep, fixture: Match)
    extends APIMessage[Either[CareerError, Vector[CareerEvent]]]:
  def plan(c: Connection): IO[Either[CareerError, Vector[CareerEvent]]] =
    (for
      _ <- EitherT(ValidateStepMessage(step).plan(c))
      events <- EitherT.liftF(Vector(fixture.home, fixture.away).flatTraverse(team => review(c, team)))
    yield events).value

  private def review(c: Connection, team: TeamId): IO[Vector[CareerEvent]] =
    val coach = fixture.state match
      case MatchState.Finished(_, Some(detail)) =>
        detail.plans.findLast(_.teamId == team).flatMap(_.coach).filter(_.control == CoachControl.Player)
      case _ => None
    coach.fold(IO.pure(Vector.empty[CareerEvent])) { active =>
      for
        previous <- RelationshipTable.read(c, step.base, team)
        recent <- GetRecentMatchPlayersMessage(step.at, team, Some(active)).plan(c)
        (current, actions) = RelationshipRules.afterMatch(previous, step.at.instant, active, recent)
        _ <- RelationshipTable.append(c, step, team, current).whenA(previous != current)
      yield Option.when(previous != current)(CareerEvent.RelationshipsChanged(team)).toVector ++
        actions.map(CareerEvent.AthleteActed.apply)
    }
