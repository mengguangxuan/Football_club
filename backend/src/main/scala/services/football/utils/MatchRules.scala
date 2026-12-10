package services.football.utils

import cats.effect.IO
import services.football.objects.*
import services.football.objects.CareerError.*
import services.football.utils.WorldRules.*

private[football] object MatchRules:
  private[football] def find(state: CareerState, id: MatchId): Either[CareerError, Match] =
    state.matches.find(_.id == id).toRight(Missing("Match not found"))

  private[football] def start(state: CareerState, id: MatchId, home: MatchSelection, away: MatchSelection): Either[CareerError, CareerState] =
    val clock = MatchClock(0, 0)
    for
      fixture <- ready(state, id)
      homePlan <- plan(state, fixture.home, clock, home)
      awayPlan <- plan(state, fixture.away, clock, away)
    yield
      val participants = (players(homePlan.lineup) ++ players(awayPlan.lineup)).toSet
      val starters = (home.lineup.starters ++ away.lineup.starters).map(_.athleteId).toSet
      val detail = DetailedMatch(clock, MatchResult(0, 0), Vector(homePlan, awayPlan),
        state.athletes.filter(a => participants.contains(a.id)), starters, 0, 0, Vector.empty, Vector.empty,
        simulation = Some(MatchSimulation.Grf))
      replace(state, fixture.copy(state = MatchState.Playing(detail)))

  private[football] def revise(state: CareerState, id: MatchId, team: TeamId, selection: MatchSelection): Either[CareerError, CareerState] =
    for
      fixture <- find(state, id)
      detail <- current(fixture)
      previous <- detail.plans.findLast(_.teamId == team).toRight(InvalidInput("Team does not play in this match"))
      clock = detail.clock.copy(sequence = detail.clock.sequence + 1)
      next <- plan(state, team, clock, selection)
      _ <- requireThat(detail.simulation.isEmpty || next.tactic == previous.tactic,
        "GRF 比赛使用开球时的布阵。新战术可以保存并在下一场使用。")
      _ <- requireThat(players(next.lineup).toSet.subsetOf(detail.participants.map(_.id).toSet), "Select from the registered match squad")
      eligible = players(previous.lineup).toSet
      _ <- requireThat(players(next.lineup).toSet.subsetOf(eligible), "Departed players may not return")
      oldStarters = previous.lineup.starters.map(_.athleteId)
      newStarters = next.lineup.starters.map(_.athleteId)
      outgoing = oldStarters.filterNot(newStarters.contains)
      incoming = newStarters.filterNot(oldStarters.contains)
      _ <- requireThat(!next.lineup.substitutes.exists(outgoing.contains), "Substituted players may not return to the bench")
      _ <- requireThat(incoming.forall(player => !detail.appearances.contains(player)), "Substituted players may not return")
      isHome = team == fixture.home
      used = if isHome then detail.substitutionsHome else detail.substitutionsAway
      _ <- requireThat(used + incoming.size <= 5, "Substitution limit exceeded")
    yield
      val instructions = MatchEvent(clock, MatchAction.PlanApplied(team, detail.plans.size))
      val events =
        if incoming.isEmpty then detail.events :+ instructions
        else detail.events ++ Vector(MatchEvent(clock, MatchAction.Substitution(team, outgoing, incoming)), instructions)
      val revised = detail.copy(clock = clock, plans = detail.plans :+ next, appearances = detail.appearances ++ incoming,
        substitutionsHome = if isHome then used + incoming.size else detail.substitutionsHome,
        substitutionsAway = if isHome then detail.substitutionsAway else used + incoming.size, events = events)
      replace(state, fixture.copy(state = MatchState.Playing(revised)))

  private[football] def advance(state: CareerState, id: MatchId, snapshot: Option[String]):
    IO[Either[CareerError, ((CareerState, Vector[CareerEvent]), Vector[MatchFrame], Option[String])]] =
    (for fixture <- find(state, id); detail <- current(fixture) yield fixture -> detail) match
      case Left(error) => IO.pure(Left(error))
      case Right((fixture, detail)) =>
        val prepared = RelationshipRules.establish(RelationshipRules.establish(state, fixture.home), fixture.away)
        val run = detail.simulation match
          case Some(MatchSimulation.Grf) =>
            GrfMatchEngine.advance(prepared.seed, fixture, detail, snapshot).map(_.map { (stepped, playback, saved) =>
              (stepped, Vector.empty[AthleteAction], playback, saved)
            })
          case None =>
            IO.delay {
              val (stepped, actions, playback) = MatchEngine.advance(prepared, fixture, detail)
              Right((stepped, actions, playback, None))
            }
        run.map(_.map { (stepped, actions, playback, saved) =>
          (settle(state, prepared, fixture, stepped, actions), playback, saved)
        })

  private def settle(state: CareerState, prepared: CareerState, fixture: Match, stepped: DetailedMatch,
    actions: Vector[AthleteAction]): (CareerState, Vector[CareerEvent]) =
      val finished = stepped.clock.minute >= 90
      val next =
        if finished then MatchState.Finished(stepped.score, Some(stepped))
        else MatchState.Playing(stepped)
      val event = if finished then CareerEvent.MatchFinished(fixture.id) else CareerEvent.MatchChanged(fixture.id)
      val updated = replace(prepared, fixture.copy(state = next))
      val after =
        if !finished then updated
        else updated.copy(athletes = updated.athletes.map { player =>
          val fatigue =
            if stepped.plans.filter(_.effectiveAt.minute == 0).take(2).flatMap(_.lineup.starters).exists(_.athleteId == player.id) then 12
            else if stepped.appearances.contains(player.id) then 7
            else 0
          player.copy(condition = player.condition.copy(fitness = (player.condition.fitness - fatigue).max(0)))
        })
      val (finalState, complaints) = if finished then RelationshipRules.afterMatch(after, fixture)
        else after -> Vector.empty[AthleteAction]
      val events = Vector(event) ++ RelationshipRules.changes(state, finalState) ++
        (actions ++ complaints).map(CareerEvent.AthleteActed.apply)
      finalState -> events

  private[football] def summary(state: CareerState, id: MatchId): Either[CareerError, CareerState] =
    ready(state, id).map { fixture =>
      val random = new scala.util.Random(state.seed ^ id.value.hashCode.toLong)
      def strength(team: TeamId): Double =
        val squad = state.athletes.filter(a => member(state, team, a.id, state.at) && available(a, state.at))
        val attack = squad.map(a => (a.attributes.finishing + a.attributes.passing + a.condition.fitness) / 3.0)
          .sorted(Ordering.Double.TotalOrdering.reverse).take(11)
        attack.sum / 11
      def goals(team: TeamId, opponent: TeamId): Int =
        val probability = (0.22 + (strength(team) - strength(opponent)) / 180).max(0.05).min(0.65)
        (1 to 6).count(_ => random.nextDouble() < probability)
      val result = MatchResult(goals(fixture.home, fixture.away), goals(fixture.away, fixture.home))
      replace(state, fixture.copy(state = MatchState.Finished(result, None)))
    }

  private def ready(state: CareerState, id: MatchId): Either[CareerError, Match] =
    for
      fixture <- find(state, id)
      _ <- Either.cond(fixture.state == MatchState.Scheduled && fixture.kickoff == state.at, (),
        InvalidState("Match must be scheduled at the current kickoff"))
      _ <- Either.cond(!state.matches.exists(_.state.isInstanceOf[MatchState.Playing]), (),
        InvalidState("Finish the current match first"))
    yield fixture

  private def current(fixture: Match): Either[CareerError, DetailedMatch] = fixture.state match
    case MatchState.Playing(detail) => Right(detail)
    case _ => Left(InvalidState("Match is not in progress"))

  private def players(lineup: Lineup): Vector[AthleteId] =
    lineup.starters.map(_.athleteId) ++ lineup.substitutes

  private def plan(state: CareerState, team: TeamId, clock: MatchClock, selection: MatchSelection): Either[CareerError, MatchPlan] =
    val lineup = selection.lineup
    val ids = players(lineup)
    for
      tactic <- state.tactics.find(t => t.id == selection.tacticId && t.version == selection.tacticVersion)
        .toRight(Missing("Tactic version not found"))
      slots = lineup.starters.map(_.slotId)
      _ <- requireThat(slots.size == 11 && slots.toSet == tactic.formation.slots.map(_.id).toSet, "Assign every formation slot exactly once")
      _ <- requireThat(ids.distinct.size == ids.size && lineup.substitutes.size <= 12, "Invalid or duplicate lineup entries")
      _ <- requireThat(ids.forall(id => member(state, team, id, state.at) &&
        state.athletes.find(_.id == id).exists(available(_, state.at))), "Lineup contains an unavailable athlete")
    yield MatchPlan(team, coach(state, team, state.at), clock, tactic, lineup)

  private def replace(state: CareerState, fixture: Match): CareerState =
    state.copy(matches = state.matches.map(m => if m.id == fixture.id then fixture else m))
