package services.matches.utils.grf

import services.matches.objects.*
import services.matches.utils.grf.protocol.*
import services.matches.utils.grf.GrfRequestBuilder.{Prepared, ordered}

private[matches] object GrfEventMapper:
  def timeline(events: Vector[GrfEvent], detail: DetailedMatch, prepared: Prepared): Vector[Timed[TimelineFact]] =
    val teams = prepared.teams
    val squads = prepared.squads
    val applied = prepared.applied
    val substitutions = events.filter(e => e.kind == EventKind.In || e.kind == EventKind.Out)
    require(substitutions.forall(e => e.ms == detail.clock.matchTimeMs && applied.exists(_.teamId == teams(e.side))))
    val changes = applied.flatMap { plan =>
      val i = teams.indexOf(plan.teamId)
      def ids(kind: EventKind) = substitutions.filter(e => e.kind == kind && e.side == i).map(e => squads(i)(e.actor))
      val in = ids(EventKind.In)
      val out = ids(EventKind.Out)
      val previous = ordered(prepared.current(i)).flatten.toSet -- detail.dismissed
      val next = ordered(plan).flatten.toSet
      require(in.size == out.size && in.distinct == in && out.distinct == out)
      require(in.toSet == next -- previous && out.toSet == previous -- next)
      val substitution = Option.when(in.nonEmpty)(Timed(detail.clock, Substitution(plan.teamId, out, in)))
      substitution.toVector :+ Timed(detail.clock, plan)
    }
    // The private cursor counts all native events, including events omitted from the public timeline.
    val recorded = events.flatMap { event =>
      val GrfEvent(kind, side, actor, other, time, _, _) = event
      def player = squads(side)(actor)
      def opponent = squads(1 - side)
      val fact: Option[TimelineFact] = kind match
        case EventKind.HalfTime => Some(HalfTime)
        case EventKind.FullTime => Some(FullTime)
        case EventKind.Shot => Some(Shot(teams(side), player))
        case EventKind.Goal => Some(Goal(teams(side), Option.when(actor >= 0)(GoalCredit.ScoredBy(player))))
        case EventKind.OwnGoal => Some(Goal(teams(side), Option.when(actor >= 0)(GoalCredit.OwnGoalBy(opponent(actor)))))
        case EventKind.Foul => Some(Foul(teams(side), player, Option.when(other >= 0)(opponent(other))))
        case EventKind.Yellow => Some(CardShown(player, CardColor.Yellow))
        case EventKind.Red => Some(CardShown(player, CardColor.Red))
        case EventKind.In | EventKind.Out | EventKind.Offside | EventKind.CornerAwarded => None
      fact.map(Timed(MatchClock(time, 0), _))
    }
    (changes ++ recorded).zipWithIndex.map { (entry, index) =>
      entry.copy(clock = entry.clock.copy(sequence = detail.events.size + index + 1))
    }
