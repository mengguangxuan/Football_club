package services.matches.utils

import services.matches.objects.{DetailedMatch, LineupStatus, MatchClock, MatchId, Player}
import services.squad.objects.TeamId

private[matches] object MatchParticipation:
  def seconds(clock: MatchClock): Int = clock.minute * 60 + clock.second.getOrElse(0)

  def players(id: MatchId, detail: DetailedMatch, team: TeamId): Vector[Player] =
    detail.manager.filter(_.players.nonEmpty).fold(fromPlans(id, detail, team))(_.players.filter(_.teamId == team))

  private def fromPlans(id: MatchId, detail: DetailedMatch, team: TeamId): Vector[Player] =
    val plans = detail.plans.filter(_.teamId == team)
    plans.headOption.toVector.flatMap { initial =>
      val registered = initial.lineup.starters.map(_.athleteId) ++ initial.lineup.substitutes
      val ends = plans.drop(1).map(plan => seconds(plan.effectiveAt)) :+ seconds(detail.clock)
      // Several changes can share a clock. Only the final lineup at that instant earns time.
      val intervals = plans.zip(ends).collect {
        case (plan, end) if end > seconds(plan.effectiveAt) => (plan, end - seconds(plan.effectiveAt))
      }
      val totals = intervals.flatMap { (plan, duration) =>
        plan.lineup.starters.map(_.athleteId -> duration)
      }.groupMapReduce(_._1)(_._2)(_ + _)
      val starters = intervals.headOption.toVector.collect {
        case (plan, _) if seconds(plan.effectiveAt) == 0 => plan.lineup.starters
      }.flatten.map(_.athleteId).toSet
      val latest = plans.last.lineup
      val slots = latest.starters.map(entry => entry.athleteId -> entry.slotId).toMap
      registered.map { athlete =>
        val status = slots.get(athlete) match
          case Some(slot) => LineupStatus.OnField(slot)
          case None if latest.substitutes.contains(athlete) => LineupStatus.Substitute
          case None => LineupStatus.Withdrawn
        Player(id, team, athlete, starters.contains(athlete), totals.getOrElse(athlete, 0) * 1000, status)
      }
    }
