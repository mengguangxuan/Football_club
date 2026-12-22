package services.matches.utils.grf

import services.matches.objects.MatchResult
import services.matches.objects.apiTypes.{Defense, Discipline, MatchPlayerAnalysis, MatchReport, Passing, Shooting, StatCoverage, TeamAnalysis}
import services.matches.utils.grf.protocol.*
import services.matches.utils.grf.GrfRequestBuilder.Prepared
import services.matches.utils.grf.GrfStateValidator.validateEvents

private[matches] object GrfReportMapper:
  def officialReport(response: GrfResponse, prepared: Prepared, revision: Long): Option[MatchReport] =
    response.report.map { report =>
      val status = response.status
      val nextEvent = prepared.nextEvent
      require(report.schemaVersion == MatchReport.schemaVersion && report.rulesVersion == MatchReport.rulesVersion)
      require(report.score == status.score && report.halfTime == status.halfTime)
      val all = report.events
      require(all.size == nextEvent + response.events.size && all.drop(nextEvent) == response.events)
      validateEvents(all, status, 0, 0, 0)
      val decisions = all.filter(e => e.kind == EventKind.Foul || e.kind == EventKind.Yellow ||
        e.kind == EventKind.Red || e.kind == EventKind.Offside)
      require(decisions.forall(e => status.teams(e.side).players(e.actor).entered >= 0))
      val analysis = playerRows(report, status, prepared, decisions)
      val totals = teamRows(report, status, prepared, decisions, analysis)
      GrfSpatialValidator.check(report)
      val score = MatchResult(status.score.head, status.score.last)
      val coverage = report.coverage
      require(coverage == MatchReport.expectedCoverage)
      val half = MatchResult(status.halfTime.head, status.halfTime.last)
      val openPlay = report.openPlayMs
      val contested = report.contestedMs
      require(contested >= 0 && openPlay.toLong == contested + totals.map(_.controlledMs.toLong).sum)
      MatchReport(MatchReport.schemaVersion, MatchReport.rulesVersion, response.build, revision,
        score, half, coverage, analysis, totals, openPlay, contested)
    }

  private def playerRows(report: GrfReport, status: GrfResponse.Status, prepared: Prepared,
      decisions: Vector[GrfEvent]): Vector[MatchPlayerAnalysis] =
    val all = report.events
    val teams = prepared.teams
    val squads = prepared.squads
    val scoredBy = all.filter(e => e.kind == EventKind.Goal && e.actor >= 0)
      .groupMapReduce(e => (e.side, e.actor))(_ => 1)(_ + _)
    val shots = all.filter(_.kind == EventKind.Shot)
    require(shots.size == status.teams.map(_.shots).sum)
    val shotsByPlayer = shots.groupMapReduce(e => (e.side, e.actor))(_ => 1)(_ + _)
    val byPlayer = decisions.groupBy(e => (e.side, e.actor))
    val expected = status.teams.zipWithIndex.flatMap { (side, i) =>
      side.players.filter(_.entered >= 0).map(p => (i, p))
    }
    require(report.players.size == expected.size)
    report.players.zip(expected).map { case (row, (i, p)) =>
      require(row.side == i && row.squadIndex == p.squadIndex && row.playedMs == p.playedMs)
      require(p.goals.contains(row.goals) && p.shots.contains(row.shots))
      require(row.goals == scoredBy.getOrElse((i, p.squadIndex), 0))
      require(row.shots == shotsByPlayer.getOrElse((i, p.squadIndex), 0))
      require(row.shooting.attempts == row.shots, "Shot outcomes disagree with events")
      val discipline = row.discipline
      verifyDiscipline(discipline, byPlayer.getOrElse((i, p.squadIndex), Vector.empty), if p.dismissed then 1 else 0)
      val passing = row.passing
      MatchPlayerAnalysis(squads(i)(p.squadIndex), teams(i), p.playedMs, row.goals, row.shots,
        discipline, row.defense, row.shooting, passing, row.passContext, row.spatial)
    }

  private def teamRows(report: GrfReport, status: GrfResponse.Status, prepared: Prepared,
      decisions: Vector[GrfEvent], analysis: Vector[MatchPlayerAnalysis]): Vector[TeamAnalysis] =
    val all = report.events
    val goals = all.filter(_.goal)
    val teams = prepared.teams
    require(report.teams.size == 2)
    teams.zipWithIndex.map { (team, i) =>
      val row = report.teams(i)
      val side = status.teams(i)
      require(side.ownGoalsFor == goals.count(e => e.side == i && e.kind == EventKind.OwnGoal && e.actor >= 0))
      require(side.uncreditedGoals == goals.count(e => e.side == i && e.actor == -1))
      require(row.side == i && row.shots == side.shots)
      require(row.ownGoalsFor == side.ownGoalsFor && row.uncreditedGoals == side.uncreditedGoals)
      val attribution = row.attribution
      require(attribution == (if side.uncreditedGoals > 0 then StatCoverage.Partial else StatCoverage.Complete))
      val discipline = row.discipline
      verifyDiscipline(discipline, decisions.filter(_.side == i), side.players.count(_.dismissed))
      val corners = row.cornersAwarded
      require(corners == all.count(e => e.side == i && e.kind == EventKind.CornerAwarded))
      val passing = row.passing
      val members = analysis.filter(_.teamId == team)
      val other = report.teams(1 - i)
      require(row.defense == Defense.sum(members.map(_.defense)))
      require(row.defense.won == other.defense.lost && row.defense.unresolved == other.defense.unresolved)
      require(row.defense.takeOnsWon == other.defense.dribbledPast &&
        row.defense.aerialWon == other.defense.aerialLost)
      require(row.defense.interceptions <= other.passing.failed)
      val opponent = other.shooting
      require(row.shooting == Shooting.sum(members.map(_.shooting)))
      require(row.shooting.blocks == opponent.blocked && row.shooting.saves <= opponent.onTarget)
      val players = members.map(_.passing)
      def sum(field: Passing => Int) = players.map(field).sum
      require(passing == Passing(sum(_.touches), sum(_.attempts), sum(_.completed), sum(_.failed),
        sum(_.unresolved), sum(_.keyPasses), sum(_.assists), sum(_.forward), sum(_.progressive),
        sum(_.finalThirdEntries), sum(_.boxEntries)))
      require(passing.assists <= side.players.flatMap(_.goals).sum && passing.keyPasses <= side.shots)
      val controlled = row.controlledMs
      val losses = row.openPlayTurnovers
      require(controlled >= 0 && losses >= 0)
      TeamAnalysis(team, side.shots, side.ownGoalsFor, side.uncreditedGoals, attribution, discipline,
        corners, row.defense, row.shooting, passing, controlled, losses,
        GrfMovementMapper.map(row, report, status, prepared.squads), row.passContext, row.shape)
    }

  private[matches] def verifyDiscipline(row: Discipline, events: Vector[GrfEvent], dismissed: Int): Unit =
    require(row.foulsCommitted == events.count(_.kind == EventKind.Foul) &&
      row.yellowCards == events.count(_.kind == EventKind.Yellow) &&
      row.straightReds == events.count(_.kind == EventKind.Red) &&
      row.offsides == events.count(_.kind == EventKind.Offside) && row.dismissals == dismissed,
      "GRF discipline disagrees with confirmed events or player status")
