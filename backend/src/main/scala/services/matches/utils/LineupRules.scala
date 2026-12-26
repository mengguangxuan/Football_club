package services.matches.utils

import services.tactics.objects.Tactic
import services.career.objects.CareerError
import services.career.objects.CareerError.*
import services.matches.objects.{DetailedMatch, ManagerPhase, Match, MatchResult, MatchState, Lineup, LineupStatus, MatchClock, MatchPlan}
import services.athlete.objects.{Athlete, AthleteId, Position}
import services.squad.objects.TeamId
import services.squad.objects.apiTypes.SquadAt

private[matches] object LineupRules:
  private def requireThat(ok: Boolean, message: => String): Either[CareerError, Unit] =
    Either.cond(ok, (), InvalidInput(message))

  private[matches] def validatePlan(tactic: Tactic, team: TeamId, lineup: Lineup,
    roster: SquadAt, locked: Set[Int] = Set.empty): Either[CareerError, MatchPlan] =
    val ids = lineup.athleteIds
    val slots = lineup.starters.map(_.slotId)
    for
      _ <- requireThat(slots.size == 11 - locked.size && slots.toSet == tactic.formation.slots.zipWithIndex.collect { case (s, i) if !locked(i) => s.id }.toSet, "Assign every formation slot exactly once")
      _ <- requireThat(ids.distinct.size == ids.size && lineup.substitutes.size <= 12, "Invalid or duplicate lineup entries")
      _ <- requireThat(ids.forall(roster.available.contains), "Lineup contains an unavailable athlete")
      shirts = roster.shirtNumbers.filter(s => ids.contains(s.athleteId))
      plan = MatchPlan(team, roster.coach, tactic, lineup, Option.when(shirts.nonEmpty)(shirts))
      _ <- managerFormation(plan)
    yield plan

  def registration(plans: Vector[MatchPlan]): Either[CareerError, Set[AthleteId]] =
    val ids = plans.flatMap(p => p.lineup.athleteIds)
    Either.cond(ids.distinct.size == ids.size, ids.toSet, InvalidInput("Duplicate registration"))

  def start(fixture: Match, plans: Vector[MatchPlan], participants: Vector[Athlete]): Match =
    val detail = DetailedMatch(MatchClock(0, 0), ManagerPhase.PreMatch, MatchResult(0, 0), plans,
      participants, Vector.empty, Vector.empty)
    fixture.copy(state = MatchState.Playing(detail))

  def change(fixture: Match, detail: DetailedMatch, previous: MatchPlan, tactic: Tactic,
      lineup: Lineup, roster: SquadAt): Either[CareerError, Match] =
    val correcting = detail.phase == ManagerPhase.PreMatch
    val dismissed = detail.dismissed
    // A slot stays vacant after the first revision that omits a dismissed player.
    val occupied = previous.lineup.starters.filterNot(s => dismissed(s.athleteId)).map(_.slotId).toSet
    val locked = previous.tactic.formation.slots.zipWithIndex.collect {
      case (slot, index) if !occupied(slot.id) => index
    }.toSet
    for
      next <- validatePlan(tactic, previous.teamId, lineup, roster, locked)
      used = detail.substitutions(previous.teamId)
      _ <- substitutions(detail, previous, next, correcting, used)
    yield
      val revised = if correcting then correct(detail, previous, next)
        else draft(detail, previous, next)
      fixture.copy(state = MatchState.Playing(revised))

  def managerFormation(plan: MatchPlan): Either[CareerError, Unit] =
    val occupied = plan.lineup.starters.map(_.slotId).toSet
    requireThat(plan.tactic.formation.slots.count(s => occupied(s.id) && s.position == Position.Goalkeeper) == 1,
      "GRF requires one active goalkeeper")

  private def substitutions(detail: DetailedMatch, previous: MatchPlan,
    next: MatchPlan, correcting: Boolean, used: Int): Either[CareerError, Unit] =
    val departed = detail.playerStates.collect {
      case p if p.status == LineupStatus.Withdrawn || p.status == LineupStatus.Dismissed => p.athleteId
    }.toSet
    val oldStarters = previous.lineup.starters.map(_.athleteId).toSet -- departed
    val newStarters = next.lineup.starters.map(_.athleteId).toSet
    val outgoing = oldStarters -- newStarters
    val incoming = newStarters -- oldStarters
    for
      _ <- requireThat(!next.lineup.athleteIds.exists(departed), "Departed players may not return")
      _ <- requireThat(correcting || !next.lineup.substitutes.exists(outgoing.contains), "Substituted players may not return to the bench")
      unused = detail.playerStates.collect { case p if p.status == LineupStatus.Substitute => p.athleteId }.toSet
      _ <- requireThat(correcting || incoming.subsetOf(unused), "Only unused substitutes may enter")
      _ <- requireThat(correcting || used + incoming.size <= 5, "Substitution limit exceeded")
    yield ()

  /** A pre-match correction keeps every registered player, including omitted bench entries. */
  private def correct(detail: DetailedMatch, previous: MatchPlan, next: MatchPlan): DetailedMatch =
    val selected = next.lineup.athleteIds.toSet
    val bench = next.lineup.substitutes ++ previous.lineup.athleteIds.filterNot(selected)
    val corrected = next.copy(lineup = next.lineup.copy(substitutes = bench), shirtNumbers = previous.shirtNumbers)
    val plans = detail.openingPlans.updated(detail.openingPlans.indexWhere(_.teamId == next.teamId), corrected)
    detail.copy(openingPlans = plans)

  private def draft(detail: DetailedMatch, previous: MatchPlan, next: MatchPlan): DetailedMatch =
    val others = detail.pending.filterNot(_.teamId == next.teamId)
    val unchanged = next.tactic == previous.tactic &&
      next.lineup.starters.toSet == previous.lineup.starters.toSet &&
      next.lineup.substitutes.toSet == previous.lineup.substitutes.toSet
    val pending = if unchanged then others else others :+ next
    detail.copy(pending = pending)
