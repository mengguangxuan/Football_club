package services.matches.utils.grf

import services.matches.objects.apiTypes.*
import services.matches.utils.grf.protocol.{EventKind, GrfReport, GrfResponse}

private[matches] object GrfAttackValidator:
  def check(team: GrfReport.Team, report: GrfReport, status: GrfResponse.Status): Unit =
    val data = team.movement
    val other = report.teams(1 - team.side)
    verifyPhases(data, other.movement.phases)
    require(data.phases.forall(p => p.finish.physicsTick <= status.physicsTick &&
      p.finish.matchMs <= status.matchTimeMs))
    val goals = report.events.filter(e => e.side == team.side && e.goal).map(_.tick).toSet
    val credited = data.phases.filter(_.goal).map(_.finish.physicsTick)
    require(credited.distinct.size == credited.size && credited.forall(goals.contains))
    val direction = if team.side == 0 then 1 else -1
    require(data.phases.forall(p => !p.counterAttack || p.start.xMeters * direction < 55.0 / 3))
    val events = report.events.filter(e => e.side == team.side && e.kind == EventKind.Shot)
    require(events.map(e => (e.actor, e.tick, e.ms)) ==
      data.shotAttempts.map(s => (s.shooter, s.start.physicsTick, s.start.matchMs)))
    val byShooter = data.shotAttempts.groupBy(_.shooter)
    report.players.filter(_.side == team.side).foreach { player =>
      verifyShots(team.side, byShooter.getOrElse(player.squadIndex, Vector.empty), player.shooting)
    }
    require(data.shotAttempts.count(_.result == ShotOutcome.Held) == other.shooting.held &&
      data.shotAttempts.count(_.result == ShotOutcome.Parried) == other.shooting.parried)

  def verifyPhases(data: BallMovement[Int], opponent: Vector[PossessionPhase]): Unit =
    require(data.counterAttacks == data.phases.count(_.counterAttack))
    require(data.phases.zip(data.phases.drop(1)).forall((a, b) =>
      a.finish.physicsTick <= b.start.physicsTick && a.finish.matchMs <= b.start.matchMs))
    val counts = Array.fill(data.phases.size)(0)
    data.shotAttempts.foreach { shot =>
      require(shot.phaseIndex.isDefined || shot.result == ShotOutcome.Unresolved)
      shot.phaseIndex.foreach { i =>
        require(data.phases.indices.contains(i))
        val phase = data.phases(i)
        require(phase.start.physicsTick <= shot.start.physicsTick && shot.start.physicsTick <= phase.finish.physicsTick)
        require(phase.start.matchMs <= shot.start.matchMs && shot.start.matchMs <= phase.finish.matchMs)
        require(shot.result != ShotOutcome.Goal || phase.goal)
        counts(i) += 1
      }
    }
    require(data.phases.indices.forall(i => counts(i) == data.phases(i).shots))
    require(data.turnovers.map(_.opponentPhase) == opponent.indices.filter(i => opponent(i).fromTurnover))
    data.turnovers.foreach { loss =>
      val next = opponent(loss.opponentPhase)
      require(loss.recovery == next.start && loss.shotsAgainst == next.shots &&
        loss.goalAgainst == next.goal && loss.counterAttack == next.counterAttack)
    }

  def verifyShots(side: Int, shots: Vector[ShotAttempt[Int]], total: Shooting): Unit =
    import ShotOutcome.*
    val forward = if side == 0 then 1 else -1
    require(shots.size == total.attempts && shots.count(_.woodwork) == total.woodwork &&
      shots.count(_.multiDefender) == total.multiDefender &&
      shots.count(s => forward * s.start.xMeters >= 38.5 && math.abs(s.start.yMeters) <= 20.15) == total.insideBox &&
      shots.count(s => s.result == Goal || s.result == Held || s.result == Parried) == total.onTarget &&
      shots.count(_.result == Blocked) == total.blocked &&
      shots.count(_.result == OffTarget) == total.offTarget &&
      shots.count(_.result == Unresolved) == total.unresolved)
