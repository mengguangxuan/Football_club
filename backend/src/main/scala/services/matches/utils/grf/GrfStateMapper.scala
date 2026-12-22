package services.matches.utils.grf

import services.athlete.objects.AthleteId
import services.matches.objects.*
import services.matches.utils.grf.protocol.*
import services.matches.utils.grf.GrfRequestBuilder.{Prepared, ordered}
import services.matches.utils.grf.GrfStateValidator.{restartKind, verifyInstructions}

private[matches] object GrfStateMapper:
  def update(fixture: Match, detail: DetailedMatch, prepared: Prepared, response: GrfResponse,
      facts: Vector[Timed[TimelineFact]]): Match =
    val status = response.status
    val teams = prepared.teams
    val squads = prepared.squads
    val players = confirmedPlayers(detail, response, squads, prepared.plans)
    val dismissed = players.filter(_.status == LineupStatus.Dismissed).map(_.athleteId).toSet
    val newlyDismissed = dismissed -- detail.dismissed
    val waiting =
      if status.phase == ManagerPhase.FullTime || prepared.request.windowId.isDefined then Vector.empty
      else detail.pending.filter { p =>
        !p.lineup.athleteIds.exists(dismissed) && !squads(teams.indexOf(p.teamId)).exists(newlyDismissed)
      }
    val result = detail.copy(clock = MatchClock(status.matchTimeMs, detail.events.size + facts.size),
      phase = status.phase, score = MatchResult(status.score.head, status.score.last),
      playerStates = players, windowId = Option.when(status.windowId > 0)(status.windowId),
      pending = waiting, restart = restartKind(status.restart),
      events = detail.events ++ facts)
    teams.zip(status.teams).foreach { (team, side) =>
      require(result.substitutions(team) == side.used, "GRF substitution count disagrees with confirmed entries")
    }
    val state = if result.phase == ManagerPhase.FullTime then MatchState.Finished(result.score, Some(result))
      else MatchState.Playing(result)
    fixture.copy(state = state)

  private def confirmedPlayers(detail: DetailedMatch, response: GrfResponse,
      squads: Vector[Vector[AthleteId]], plans: Vector[MatchPlan]): Vector[PlayerState] =
    val status = response.status
    val teams = plans.map(_.teamId)
    val finished = status.phase == ManagerPhase.FullTime
    status.teams.zipWithIndex.flatMap { (side, i) =>
      val plan = plans(i)
      verifyInstructions(side.tactics, plan.tactic.instructions)
      val ids = squads(i)
      val prior = detail.substitutions(teams(i))
      val substitutions = response.events.count(e => e.side == i && e.kind == EventKind.In)
      require(side.used == prior + substitutions && side.used <= 5)
      require(side.players.map(_.squadIndex) == ids.indices.toVector)
      require(side.slots.size == 11 && side.slots.count(_ == -1) == side.players.count(_.dismissed))
      val expected = ordered(plan).map(_.fold(-1)(id => ids.indexOf(id)))
      require(expected.zip(side.slots).forall { (id, actual) =>
        id == actual || (actual == -1 && id >= 0 && side.players(id).dismissed)
      })
      val scored = if i == 0 then detail.score.homeGoals else detail.score.awayGoals
      require(status.score(i) == scored + response.events.count(e => e.side == i && e.goal))
      require(status.score(i) == side.players.flatMap(_.goals).sum + side.ownGoalsFor + side.uncreditedGoals)
      require(side.shots == side.players.flatMap(_.shots).sum)
      side.players.map { p =>
        val slot = side.slots.indexOf(p.squadIndex)
        val entered = p.entered >= 0
        val end = if p.left < 0 then status.matchTimeMs else p.left
        require(p.entered >= -1 && p.left >= -1 && (entered || p.left == -1) && (!p.dismissed || entered))
        require(p.fitness.isFinite && p.cards >= 0)
        require(p.playedMs == (if entered then end - p.entered else 0) && p.playedMs >= 0 && end <= status.matchTimeMs)
        require(entered == p.goals.isDefined && entered == p.shots.isDefined)
        require((slot >= 0) == (entered && !p.dismissed && (p.left < 0 || (finished && end == status.matchTimeMs))))
        val state = if slot >= 0 then LineupStatus.OnField(plan.tactic.formation.slots(slot).id)
          else if p.dismissed then LineupStatus.Dismissed
          else if entered then LineupStatus.Withdrawn else LineupStatus.Substitute
        require(p.squadIndex >= 11 || p.entered == 0, "Missing starter confirmation")
        require(!p.dismissed || p.left >= 0)
        PlayerState(ids(p.squadIndex), state, Option.when(entered)(p.entered),
          Option.when(p.left >= 0)(p.left), p.fitness, p.cards)
      }
    }
