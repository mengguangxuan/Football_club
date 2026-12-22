package services.matches.utils.grf

import services.athlete.objects.AthleteId
import services.matches.objects.apiTypes.*
import services.matches.utils.grf.protocol.{GrfReport, GrfResponse}

private[matches] object GrfMovementMapper:
  def map(row: GrfReport.Team, report: GrfReport, status: GrfResponse.Status,
      squads: Vector[Vector[AthleteId]]): BallMovement[AthleteId] =
    val side = row.side
    val data = row.movement
    require(data.passes.size == row.passing.attempts && data.turnovers.size == row.openPlayTurnovers)
    verifyNetwork(data)
    GrfAttackValidator.check(row, report, status)
    val byPasser = data.passes.groupBy(_.passer)
    val defense = report.teams(1 - side).defense
    require(data.turnovers.count(_.cause == TurnoverCause.Interception) == defense.interceptions)
    require(data.turnovers.count(_.cause == TurnoverCause.Tackle) == defense.tackles)
    report.players.filter(_.side == side).foreach { player =>
      val attempts = byPasser.getOrElse(player.squadIndex, Vector.empty)
      val passing = player.passing
      require(attempts.size == passing.attempts &&
        attempts.count(_.result == PassOutcome.Completed) == passing.completed &&
        attempts.count(_.result == PassOutcome.Unresolved) == passing.unresolved)
    }

    def athlete(team: Int, index: Int, sample: BallSample): AthleteId =
      require(index >= 0 && index < squads(team).size, "Unknown GRF registration index")
      val p = status.teams(team).players(index)
      require(p.entered >= 0 && p.entered <= sample.matchMs && (p.left < 0 || p.left >= sample.matchMs))
      require(sample.physicsTick <= status.physicsTick && sample.matchMs <= status.matchTimeMs)
      squads(team)(index)

    val passes = data.passes.map { p =>
      val from = athlete(side, p.passer, p.start)
      val to = p.receiver.zip(p.finish).map((id, at) => athlete(side, id, at))
      p.finish.foreach(f => require(f.physicsTick <= status.physicsTick && f.matchMs <= status.matchTimeMs))
      PassAttempt(from, to, p.result, p.start, p.finish, p.nearbyOpponent, p.cross)
    }
    val links = data.network.map(e => PassLink(squads(side)(e.passer), squads(side)(e.receiver), e.completed))
    val turnovers = data.turnovers.map { v =>
      require(v.loss.physicsTick <= v.recovery.physicsTick && v.loss.matchMs <= v.recovery.matchMs)
      val from = athlete(side, v.lostBy, v.loss)
      val to = athlete(1 - side, v.recoveredBy, v.recovery)
      Turnover(from, to, v.cause, v.loss, v.recovery, v.highRecovery,
        v.opponentPhase, v.shotsAgainst, v.goalAgainst, v.counterAttack)
    }
    val shots = data.shotAttempts.map { shot =>
      shot.copy(shooter = athlete(side, shot.shooter, shot.start))
    }
    BallMovement(passes, links, turnovers, shots, data.phases, data.counterAttacks)

  def verifyNetwork(data: BallMovement[Int]): Unit =
    import PassOutcome.*
    data.passes.foreach { p =>
      require(p.receiver.isDefined == (p.result == Completed) && !p.receiver.contains(p.passer))
      require(p.finish.isDefined == (p.result == Completed || p.result == OpponentControl || p.result == SelfRecovery))
      p.finish.foreach(f => require(f.physicsTick >= p.start.physicsTick && f.matchMs >= p.start.matchMs))
    }
    val pairs = data.passes.flatMap(p => p.receiver.map(p.passer -> _))
    val expected = pairs.groupMapReduce(identity)(_ => 1)(_ + _)
    require(data.network.size == expected.size &&
      data.network.map(e => (e.passer, e.receiver) -> e.completed).toMap == expected,
      "GRF pass network disagrees with completed passes")
    val lostPasses = data.passes.collect {
      case PassAttempt(id, _, OpponentControl, start, Some(finish), _, _) => (id, start, finish)
    }
    val turnovers = data.turnovers.collect {
      case t if t.cause == TurnoverCause.FailedPass || t.cause == TurnoverCause.Interception =>
        (t.lostBy, t.loss, t.recovery)
    }
    require(lostPasses == turnovers, "GRF turnovers disagree with failed passes")
