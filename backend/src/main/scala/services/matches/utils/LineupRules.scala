package services.matches.utils

import services.career.objects.{CareerError, CareerState}
import services.career.objects.CareerError.*
import services.matches.objects.{DetailedMatch, Lineup, LineupStatus, MatchClock, MatchId, MatchPlan, MatchSelection, Substitution}
import services.squad.objects.{AthleteId, TeamId}
import services.squad.objects.apiTypes.SquadAt

private[matches] object LineupRules:
  private def requireThat(ok: Boolean, message: => String): Either[CareerError, Unit] =
    Either.cond(ok, (), InvalidInput(message))

  private[matches] def players(lineup: Lineup): Vector[AthleteId] =
    lineup.starters.map(_.athleteId) ++ lineup.substitutes

  private[matches] def validatePlan(state: CareerState, team: TeamId, clock: MatchClock, selection: MatchSelection,
    roster: SquadAt): Either[CareerError, MatchPlan] =
    val lineup = selection.lineup
    val ids = players(lineup)
    for
      tactic <- state.tactics.find(t => t.id == selection.tacticId && t.version == selection.tacticVersion)
        .toRight(Missing("Tactic version not found"))
      slots = lineup.starters.map(_.slotId)
      _ <- requireThat(slots.size == 11 && slots.toSet == tactic.formation.slots.map(_.id).toSet, "Assign every formation slot exactly once")
      _ <- requireThat(ids.distinct.size == ids.size && lineup.substitutes.size <= 12, "Invalid or duplicate lineup entries")
      _ <- requireThat(ids.forall(roster.available.contains), "Lineup contains an unavailable athlete")
    yield MatchPlan(team, roster.coach, clock, tactic, lineup)

  private[matches] def substitutions(id: MatchId, detail: DetailedMatch, previous: MatchPlan,
    next: MatchPlan, correcting: Boolean, used: Int): Either[CareerError, Substitution] =
    val team = next.teamId
    for
      _ <- requireThat(detail.simulation.isEmpty || next.tactic == previous.tactic,
        "GRF 比赛使用开球时的布阵。新战术可以保存并在下一场使用。")
      _ <- requireThat(players(next.lineup).toSet.subsetOf(detail.participants.map(_.id).toSet), "Select from the registered match squad")
      registered = MatchParticipation.players(id, detail, team)
      eligible = registered.filterNot(_.status == LineupStatus.Withdrawn).map(_.athleteId).toSet
      _ <- requireThat(players(next.lineup).toSet.subsetOf(eligible), "Departed players may not return")
      oldStarters = previous.lineup.starters.map(_.athleteId)
      newStarters = next.lineup.starters.map(_.athleteId)
      outgoing = oldStarters.filterNot(newStarters.contains)
      incoming = newStarters.filterNot(oldStarters.contains)
      _ <- requireThat(correcting || !next.lineup.substitutes.exists(outgoing.contains), "Substituted players may not return to the bench")
      _ <- requireThat(incoming.forall(player => registered.exists(p => p.athleteId == player && p.status == LineupStatus.Substitute && p.playedSeconds == 0)), "Substituted players may not return")
      _ <- requireThat(correcting || used + incoming.size <= 5, "Substitution limit exceeded")
    yield Substitution(team, outgoing, incoming)
