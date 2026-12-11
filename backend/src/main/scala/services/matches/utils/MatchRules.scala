package services.matches.utils

import cats.effect.IO
import cats.syntax.all.*
import java.sql.Connection
import java.time.Instant
import services.career.objects.{CareerError, CareerEvent, CareerState, SeasonId}
import services.career.objects.apiTypes.CareerChange
import services.dressingroom.api.{PrepareTeamRelationshipsMessage, ReviewMatchParticipationMessage}
import services.matches.objects.{DetailedMatch, Lineup, Match, MatchAction, MatchClock, MatchEvent, MatchFrame, MatchId, MatchPlan, MatchResult, MatchSelection, MatchSimulation, MatchState, Tactic}
import services.squad.api.GetSquadAtMessage
import services.squad.objects.{AthleteId, TeamId}
import services.squad.objects.apiTypes.SquadAt
import services.career.objects.CareerError.*

private[matches] object MatchRules:
  private def requireThat(ok: Boolean, message: => String): Either[CareerError, Unit] =
    Either.cond(ok, (), InvalidInput(message))

  private[matches] def scheduleMatch(state: CareerState, id: MatchId, seasonId: SeasonId, home: TeamId, away: TeamId, kickoff: Instant): Either[CareerError, CareerState] =
    for
      season <- state.seasons.find(_.id == seasonId).toRight(Missing("Season not found"))
      _ <- requireThat(id.value.trim.nonEmpty && !state.matches.exists(_.id == id), "Invalid or duplicate match ID")
      _ <- requireThat(home != away && season.teams.contains(home) && season.teams.contains(away), "Teams must be distinct season participants")
      _ <- requireThat(!kickoff.isBefore(state.at) && !kickoff.isBefore(season.startsAt) && kickoff.isBefore(season.endsAt), "Kickoff is outside the available season dates")
      _ <- requireThat(!state.matches.exists(m => m.kickoff == kickoff && Set(m.home, m.away).intersect(Set(home, away)).nonEmpty), "A team already plays at this kickoff")
    yield state.copy(matches = state.matches :+ Match(id, seasonId, home, away, kickoff, MatchState.Scheduled))

  private[matches] def find(state: CareerState, id: MatchId): Either[CareerError, Match] =
    state.matches.find(_.id == id).toRight(Missing("Match not found"))

  private[matches] def start(connection: Connection, state: CareerState, id: MatchId, home: MatchSelection,
    away: MatchSelection): IO[Either[CareerError, CareerState]] =
    val clock = MatchClock(0, 0)
    ready(state, id) match
      case Left(error) => IO.pure(Left(error))
      case Right(fixture) =>
        val homeSquad = GetSquadAtMessage(state, fixture.home, state.at).plan(connection)
        val awaySquad = GetSquadAtMessage(state, fixture.away, state.at).plan(connection)
        (homeSquad, awaySquad).mapN { (homeRoster, awayRoster) =>
          for
            homePlan <- plan(state, fixture.home, clock, home, homeRoster)
            awayPlan <- plan(state, fixture.away, clock, away, awayRoster)
          yield
            val participants = (players(homePlan.lineup) ++ players(awayPlan.lineup)).toSet
            val starters = (home.lineup.starters ++ away.lineup.starters).map(_.athleteId).toSet
            val detail = DetailedMatch(clock, MatchResult(0, 0), Vector(homePlan, awayPlan),
              state.athletes.filter(a => participants.contains(a.id)), starters, 0, 0, Vector.empty, Vector.empty,
              simulation = Some(MatchSimulation.Grf))
            replace(state, fixture.copy(state = MatchState.Playing(detail)))
        }

  private[matches] def revise(state: CareerState, id: MatchId, team: TeamId, selection: MatchSelection,
    roster: SquadAt): Either[CareerError, CareerState] =
    for
      fixture <- find(state, id)
      detail <- current(fixture)
      previous <- detail.plans.findLast(_.teamId == team).toRight(InvalidInput("Team does not play in this match"))
      clock = detail.clock.copy(sequence = detail.clock.sequence + 1)
      next <- plan(state, team, clock, selection, roster)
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

  private[matches] def advance(connection: Connection, state: CareerState, id: MatchId, snapshot: Option[String]):
    IO[Either[CareerError, (CareerChange, Vector[MatchFrame], Option[String])]] =
    val active = for
      fixture <- find(state, id)
      detail <- current(fixture)
      _ <- Either.cond(detail.simulation.contains(MatchSimulation.Grf), (),
        InvalidState("这场比赛使用了已停用的本地引擎，已记录的比分和回放仍可查看。"))
    yield fixture -> detail
    active match
      case Left(error) => IO.pure(Left(error))
      case Right((fixture, detail)) =>
        PrepareTeamRelationshipsMessage(state, Vector(fixture.home, fixture.away)).plan(connection).flatMap { prepared =>
          GrfMatchEngine.advance(prepared.seed, fixture, detail, snapshot).flatMap {
            case Left(error) => IO.pure(Left(error))
            case Right((stepped, playback, saved)) =>
              settle(connection, state, prepared, fixture, stepped).map(step => Right((step, playback, saved)))
          }
        }

  private def settle(connection: Connection, state: CareerState, prepared: CareerState, fixture: Match, stepped: DetailedMatch):
    IO[CareerChange] =
    val finished = stepped.clock.minute >= 90
    val next =
      if finished then MatchState.Finished(stepped.score, Some(stepped))
      else MatchState.Playing(stepped)
    val event = if finished then CareerEvent.MatchFinished(fixture.id) else CareerEvent.MatchChanged(fixture.id)
    val settled = fixture.copy(state = next)
    val updated = replace(prepared, settled)
    val after =
      if !finished then updated
      else updated.copy(athletes = updated.athletes.map { player =>
        val fatigue =
          if stepped.plans.filter(_.effectiveAt.minute == 0).take(2).flatMap(_.lineup.starters).exists(_.athleteId == player.id) then 12
          else if stepped.appearances.contains(player.id) then 7
          else 0
        player.copy(condition = player.condition.copy(fitness = (player.condition.fitness - fatigue).max(0)))
      })
    ReviewMatchParticipationMessage(state, after, settled).plan(connection)
      .map(review => review.copy(events = event +: review.events))

  private[matches] def summary(connection: Connection, state: CareerState, id: MatchId): IO[Either[CareerError, CareerState]] =
    ready(state, id) match
      case Left(error) => IO.pure(Left(error))
      case Right(fixture) =>
        val homeSquad = GetSquadAtMessage(state, fixture.home, state.at).plan(connection)
        val awaySquad = GetSquadAtMessage(state, fixture.away, state.at).plan(connection)
        (homeSquad, awaySquad).mapN { (home, away) =>
          val random = new scala.util.Random(state.seed ^ id.value.hashCode.toLong)
          def strength(roster: SquadAt): Double =
            val squad = state.athletes.filter(a => roster.available.contains(a.id))
            val attack = squad.map(a => (a.attributes.finishing + a.attributes.passing + a.condition.fitness) / 3.0)
              .sorted(Ordering.Double.TotalOrdering.reverse).take(11)
            attack.sum / 11
          def goals(own: Double, other: Double): Int =
            val probability = (0.22 + (own - other) / 180).max(0.05).min(0.65)
            (1 to 6).count(_ => random.nextDouble() < probability)
          val (homeStrength, awayStrength) = (strength(home), strength(away))
          val result = MatchResult(goals(homeStrength, awayStrength), goals(awayStrength, homeStrength))
          Right(replace(state, fixture.copy(state = MatchState.Finished(result, None))))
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

  private def plan(state: CareerState, team: TeamId, clock: MatchClock, selection: MatchSelection,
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

  private def replace(state: CareerState, fixture: Match): CareerState =
    state.copy(matches = state.matches.map(m => if m.id == fixture.id then fixture else m))
