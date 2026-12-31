package services.matches.utils

import services.matches.objects.*
import services.matches.objects.apiTypes.{MatchPlanUse, PlanInterval, PlanUsage, TacticVersionRef}
import services.squad.objects.TeamId

private[matches] object MatchPlanHistory:
  def find(game: Match, team: TeamId, versions: Set[TacticVersionRef]): Option[MatchPlanUse] =
    val usage = game.state match
      case MatchState.Scheduled => None
      case MatchState.Finished(_, None) => Some(PlanUsage.NoDetail)
      case MatchState.Playing(detail) => select(detail, team, versions)
      case MatchState.Finished(_, Some(detail)) => select(detail, team, versions)
    usage.map(MatchPlanUse(game.id, game.kickoff, game.home, game.away, _))

  private def ref(plan: MatchPlan): TacticVersionRef =
    TacticVersionRef(plan.tactic.id, plan.tactic.version)

  private def select(detail: DetailedMatch, team: TeamId, versions: Set[TacticVersionRef]): Option[PlanUsage] =
    detail.openingPlans.find(_.teamId == team).map(ref) match
      case None => Some(PlanUsage.NoDetail)
      case Some(opening) if detail.phase == ManagerPhase.PreMatch =>
        Option.when(versions(opening))(PlanUsage.Registered(opening))
      case Some(opening) =>
        val changes = detail.events.collect {
          case Timed(clock, plan: MatchPlan) if plan.teamId == team => Timed(clock, ref(plan))
        }.sortBy(e => (e.clock.matchTimeMs, e.clock.sequence))
        // Include unrequested versions when closing intervals. Lineup-only changes keep the same tactic.
        val starts = changes.foldLeft(Vector(Timed(MatchClock(0, 0), opening))) { (acc, next) =>
          if acc.last.fact == next.fact then acc else acc :+ next
        }
        val live = detail.phase != ManagerPhase.FullTime
        val intervals = starts.zipWithIndex.collect {
          case (Timed(clock, tactic), index) if versions(tactic) =>
            val next = starts.lift(index + 1)
            PlanInterval(tactic, clock, next.fold(detail.clock)(_.clock), live && next.isEmpty)
        }
        val pending = if live then detail.pending.find(_.teamId == team).map(ref).filter(versions) else None
        Option.when(intervals.nonEmpty || pending.nonEmpty)(PlanUsage.Played(detail.phase, intervals, pending))
