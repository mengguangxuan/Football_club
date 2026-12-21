package services.dressingroom.api

import cats.effect.IO
import cats.syntax.all.*
import java.sql.Connection
import services.career.objects.{CareerEvent, CareerState}
import services.career.objects.apiTypes.CareerChange
import services.dressingroom.utils.RelationshipRules
import services.matches.api.GetMatchPlayersMessage
import services.matches.objects.{Match, MatchState}
import services.squad.objects.CoachControl
import services.squad.api.GetSquadAtMessage
import services.system.api.APIMessage

final case class ReviewMatchParticipationMessage(before: CareerState, after: CareerState, fixture: Match)
  extends APIMessage[CareerChange]:
  override def plan(connection: Connection): IO[CareerChange] =
    fixture.state match
      case MatchState.Finished(_, _) =>
        Vector(fixture.home, fixture.away).foldLeftM(after -> Vector.empty[CareerEvent]) { case ((state, events), team) =>
          GetSquadAtMessage(state.squads, state.appointments, state.athletes, team, state.at).plan(connection).flatMap { squad =>
            squad.coach.filter(_.control == CoachControl.Player) match
              case None => IO.pure(state -> events)
              case Some(coach) =>
                val recent = state.matches.filter(m => (m.home == team || m.away == team) && m.state.isInstanceOf[MatchState.Finished])
                  .sortBy(_.kickoff).reverseIterator.map { m =>
                    m.state match
                      case MatchState.Finished(_, Some(detail)) if detail.plans.exists(p => p.teamId == team && p.coach.contains(coach)) =>
                        Some(GetMatchPlayersMessage(m.id, detail, team))
                      case _ => None
                  }.takeWhile(_.nonEmpty).flatten.toVector
                recent.traverse(request => request.plan(connection).map(request.matchId -> _)).map { history =>
                  val (next, reactions) = RelationshipRules.afterMatch(state, coach, history)
                  next -> (events ++ reactions.map(CareerEvent.AthleteActed.apply))
                }
          }
        }.map { (state, events) => CareerChange(state, RelationshipRules.changes(before, state) ++ events) }
      case _ => IO.pure(CareerChange(after, RelationshipRules.changes(before, after)))
