package services.dressingroom.api

import cats.data.EitherT
import cats.effect.IO
import cats.syntax.all.*
import java.sql.Connection
import services.athlete.api.GetConditionHistoryMessage
import services.athlete.objects.AthleteId
import services.career.objects.{CareerError, CareerEvent}
import services.dressingroom.objects.RequestStatus
import services.dressingroom.tables.PlayerRequestTable.PlayerRequestTable
import services.dressingroom.tables.RelationshipTable.RelationshipTable
import services.dressingroom.utils.{PlayerRequests, PlayingOpportunities, RelationshipRules}
import services.matches.api.GetRecentMatchPlayersMessage
import services.matches.objects.MatchId
import services.squad.api.{GetAthleteClubHistoryMessage, GetRegisteredSquadMessage}
import services.squad.objects.{CoachAppointment, CoachControl}
import services.system.api.APIMessage
import services.timeline.api.ValidateStepMessage
import services.timeline.objects.WriteStep

final case class ReviewMatchParticipationMessage(step: WriteStep, matchId: MatchId, coaches: Vector[CoachAppointment])
    extends APIMessage[Either[CareerError, Vector[CareerEvent]]]:
  private type Check[A] = EitherT[IO, CareerError, A]

  def plan(c: Connection): IO[Either[CareerError, Vector[CareerEvent]]] =
    (for
      _ <- EitherT(ValidateStepMessage(step).plan(c))
      events <- coaches.filter(_.control == CoachControl.Player).flatTraverse(review(c, _))
    yield events).value

  private def review(c: Connection, active: CoachAppointment): Check[Vector[CareerEvent]] =
    val team = active.teamId
    val at = step.base
    for
      recent <- EitherT.liftF(GetRecentMatchPlayersMessage(step.at, team, Some(active)).plan(c))
      game <- EitherT.fromOption[IO](recent.headOption.filter(_.matchId == matchId),
        CareerError.InvalidState("无法核对本场出场记录"))
      roster <- EitherT(GetRegisteredSquadMessage(at, team, game.kickoff).plan(c))
      records <- EitherT.liftF(PlayerRequestTable.read(c, at, team))
      history = records.filter(_.coach == active)
      pending = history.filter(PlayerRequests.active).map(r => r.athleteId -> r).toMap
      previous <- EitherT.liftF(RelationshipTable.read(c, at, team))
      minutes = game.players.map(p => p.athleteId -> p.playedMs).toMap
      played = minutes.collect { case (id, ms) if ms > 0 => id }.toSet
      eligible = roster.available ++ minutes.keySet
      candidates = eligible -- played -- pending.keySet
      streaks <- if candidates.isEmpty || recent.size < 2 then EitherT.rightT[IO, CareerError](
        Map.empty[AthleteId, Vector[MatchId]])
      else for
        periods <- EitherT(GetAthleteClubHistoryMessage(at, candidates, recent.last.kickoff, game.kickoff.plusNanos(1)).plan(c))
        samples <- EitherT(GetConditionHistoryMessage(at, candidates, recent.last.kickoff, game.kickoff.plusNanos(1)).plan(c))
      yield PlayingOpportunities.missed(team, candidates, recent, periods, samples)
      opened = streaks.toVector.sortBy(_._1.value).collect {
        case (id, games) if games.size >= 2 && !history.exists(r => r.athleteId == id &&
          (r.missed ++ r.checked).exists(games.contains)) =>
          PlayerRequests.open(step.at, active, id, games.take(2).reverse)
      }
      revised <- EitherT.liftF(pending.values.toVector.sortBy(_.id).filter(r => eligible(r.athleteId)).traverse { r =>
        val next = PlayerRequests.review(r, matchId, minutes.getOrElse(r.athleteId, 0))
        EvaluateConversationImpactMessage(r, next, PlayerRequests.score(previous, r)).plan(c)
          .map(delta => next.copy(scoreChange = delta))
      })
      changes = opened ++ revised.filterNot(r => pending.get(r.athleteId).contains(r))
      waiting = changes.filter(_.status == RequestStatus.Waiting).map(r => r.athleteId -> r.missed.reverse).toMap
      (reacted, actions) = RelationshipRules.afterMatch(previous, step.at.instant, active, played, waiting)
      current = changes.filter(_.scoreChange != 0).foldLeft(reacted)(PlayerRequests.applyChange)
      _ <- EitherT.liftF(PlayerRequestTable.append(c, step, changes).whenA(changes.nonEmpty))
      _ <- EitherT.liftF(RelationshipTable.append(c, step, team, current).whenA(previous != current))
    yield Option.when(previous != current)(CareerEvent.RelationshipsChanged(team)).toVector ++
      actions.map(CareerEvent.AthleteActed.apply) ++ changes.map(PlayerRequests.event)
