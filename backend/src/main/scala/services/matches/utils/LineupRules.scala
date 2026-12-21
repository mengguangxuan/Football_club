package services.matches.utils

import services.career.objects.CareerError
import services.career.objects.CareerError.*
import services.matches.objects.{DetailedMatch, ManagerPhase, ManagerProgress, Match, MatchResult, MatchState, Lineup, LineupStatus, MatchClock, MatchId, MatchPlan, MatchSelection, Tactic}
import services.athlete.objects.{Athlete, AthleteId, Position}
import services.squad.objects.TeamId
import services.squad.objects.apiTypes.SquadAt

private[matches] object LineupRules:
  private def requireThat(ok: Boolean, message: => String): Either[CareerError, Unit] =
    Either.cond(ok, (), InvalidInput(message))

  private[matches] def players(lineup: Lineup): Vector[AthleteId] =
    lineup.starters.map(_.athleteId) ++ lineup.substitutes

  private[matches] def validatePlan(tactics: Vector[Tactic], team: TeamId, clock: MatchClock, selection: MatchSelection,
    roster: SquadAt, locked: Set[Int] = Set.empty): Either[CareerError, MatchPlan] =
    val lineup = selection.lineup
    val ids = players(lineup)
    for
      tactic <- tactics.find(t => t.id == selection.tacticId && t.version == selection.tacticVersion)
        .toRight(Missing("Tactic version not found"))
      slots = lineup.starters.map(_.slotId)
      _ <- requireThat(slots.size == 11 - locked.size && slots.toSet == tactic.formation.slots.zipWithIndex.collect { case (s, i) if !locked(i) => s.id }.toSet, "Assign every formation slot exactly once")
      _ <- requireThat(ids.distinct.size == ids.size && lineup.substitutes.size <= 12, "Invalid or duplicate lineup entries")
      _ <- requireThat(ids.forall(roster.available.contains), "Lineup contains an unavailable athlete")
      plan = MatchPlan(team, roster.coach, clock, tactic, lineup)
      _ <- managerFormation(plan)
    yield plan

  def registration(plans: Vector[MatchPlan]): Either[CareerError, Set[AthleteId]] =
    val ids = plans.flatMap(p => players(p.lineup))
    Either.cond(ids.distinct.size == ids.size, ids.toSet, InvalidInput("Duplicate registration"))

  def start(fixture: Match, plans: Vector[MatchPlan], participants: Vector[Athlete]): Match =
    val detail = DetailedMatch(MatchClock(0, 0), MatchResult(0, 0), plans, participants, Set.empty,
      0, 0, Vector.empty, Vector.empty, manager = Some(ManagerProgress.initial))
    fixture.copy(state = MatchState.Playing(detail))

  def change(fixture: Match, detail: DetailedMatch, previous: MatchPlan, tactics: Vector[Tactic],
      selection: MatchSelection, roster: SquadAt): Either[CareerError, Match] =
    for
      progress <- detail.manager.toRight(InvalidState("旧版比赛仅支持查看。"))
      correcting = progress.phase == ManagerPhase.PreMatch
      locked = previous.lineup.starters.filter(s => progress.dismissed(s.athleteId))
        .map(s => previous.tactic.formation.slots.indexWhere(_.id == s.slotId)).toSet
      next <- validatePlan(tactics, previous.teamId, detail.clock, selection, roster, locked)
      used = if previous.teamId == fixture.home then detail.substitutionsHome else detail.substitutionsAway
      _ <- substitutions(fixture.id, detail, previous, next, correcting, used)
    yield
      val revised = if correcting then correct(detail, previous, next)
        else detail.copy(manager = Some(draft(progress, previous, next)))
      fixture.copy(state = MatchState.Playing(revised))

  def managerFormation(plan: MatchPlan): Either[CareerError, Unit] =
    val occupied = plan.lineup.starters.map(_.slotId).toSet
    requireThat(plan.tactic.formation.slots.count(s => occupied(s.id) && s.position == Position.Goalkeeper) == 1,
      "GRF requires one active goalkeeper")

  private def substitutions(id: MatchId, detail: DetailedMatch, previous: MatchPlan,
    next: MatchPlan, correcting: Boolean, used: Int): Either[CareerError, Unit] =
    val team = next.teamId
    for
      _ <- requireThat(players(next.lineup).toSet.subsetOf(detail.participants.map(_.id).toSet), "Select from the registered match squad")
      registered = MatchParticipation.players(id, detail, team)
      eligible = registered.filterNot(p => p.status == LineupStatus.Withdrawn || p.status == LineupStatus.Dismissed).map(_.athleteId).toSet
      _ <- requireThat(players(next.lineup).toSet.subsetOf(eligible), "Departed players may not return")
      oldStarters = previous.lineup.starters.map(_.athleteId).filter(eligible)
      newStarters = next.lineup.starters.map(_.athleteId)
      outgoing = oldStarters.filterNot(newStarters.contains)
      incoming = newStarters.filterNot(oldStarters.contains)
      _ <- requireThat(correcting || !next.lineup.substitutes.exists(outgoing.contains), "Substituted players may not return to the bench")
      _ <- requireThat(incoming.forall(player => registered.exists(p => p.athleteId == player && p.status == LineupStatus.Substitute && p.enteredMs.isEmpty && p.playedMs == 0)), "Substituted players may not return")
      _ <- requireThat(correcting || used + incoming.size <= 5, "Substitution limit exceeded")
    yield ()

  /** A pre-match correction keeps every registered player, including omitted bench entries. */
  private def correct(detail: DetailedMatch, previous: MatchPlan, next: MatchPlan): DetailedMatch =
    val selected = players(next.lineup).toSet
    val bench = next.lineup.substitutes ++ players(previous.lineup).filterNot(selected)
    val corrected = next.copy(lineup = next.lineup.copy(substitutes = bench))
    detail.copy(plans = detail.plans.updated(detail.plans.indexWhere(_.teamId == next.teamId), corrected),
      appearances = Set.empty)

  private def draft(progress: ManagerProgress, previous: MatchPlan, next: MatchPlan): ManagerProgress =
    val others = progress.pending.filterNot(_.teamId == next.teamId)
    val pending = if next.lineup == previous.lineup && next.tactic == previous.tactic then others else others :+ next
    progress.copy(pending = pending)
