package services.matches.utils.grf

import services.tactics.objects.TeamInstructions
import io.circe.syntax.*
import services.career.objects.CareerError
import services.matches.objects.*
import services.matches.utils.grf.GrfRequestBuilder.Prepared
import services.matches.utils.grf.protocol.*
import services.matches.utils.grf.protocol.GrfResponse.{Reason, Status}

private[matches] object GrfStateValidator:
  def inputError(detail: DetailedMatch, target: Int, confirm: Option[Int], hasSnapshot: Boolean): Option[CareerError] =
    if confirm != detail.windowId || target <= detail.clock.matchTimeMs || target > 5400000 then
      Some(CareerError.InvalidInput("请检查推进时间及当前换人窗口。"))
    else if hasSnapshot != (detail.phase != ManagerPhase.PreMatch) then
      Some(CareerError.InvalidState("GRF 快照与比赛阶段不符。"))
    else None

  def check(prepared: Prepared, response: GrfResponse, detail: DetailedMatch): Unit =
    val request = prepared.request
    val status = response.status
    validate(status, detail, response.events, request.targetMs, prepared.priorTick, prepared.nextEvent)
    require(response.confirmedMs == request.windowId.map(_ => detail.clock.matchTimeMs), "GRF window time mismatch")
    require((request.sampleMs > 0) == response.frames.nonEmpty)
    require(response.build.nonEmpty && request.snapshot.forall(_.build == response.build))
    status.teams.zipWithIndex.foreach { (side, i) =>
      val plan = prepared.plans(i)
      val expected = GrfDirectives.compile(plan.tactic, prepared.squads(i),
        detail.participants.map(a => a.id -> a.attributes).toMap)
      require(side.directives.asJson == expected.asJson, "GRF directives mismatch")
      require(side.lanes == GrfRequestBuilder.formation(plan).map(_.lane), "GRF lanes mismatch")
    }
    val finished = status.phase == ManagerPhase.FullTime
    require(response.snapshot.isDefined != finished && response.report.isDefined == finished)
    response.snapshot.foreach { snapshot =>
      require(snapshot.build == response.build && request.snapshot.forall(_.key == snapshot.key))
    }

  def verifyInstructions(actual: TeamInstructions, expected: TeamInstructions): Unit =
    // GRF stores its user properties as single precision, serialized as decimal strings.
    require(actual.values.lazyZip(expected.values).forall((a, b) => math.abs(a - b) <= 1e-6),
      "GRF tactic acknowledgement mismatch")

  // e_GameMode_Normal (0) is open play, never a restart.
  def restartKind(code: Int): Option[RestartKind] = code match
    case -1 | 0 => None
    case 1 => Some(RestartKind.Kickoff)
    case 2 => Some(RestartKind.GoalKick)
    case 3 => Some(RestartKind.FreeKick)
    case 4 => Some(RestartKind.Corner)
    case 5 => Some(RestartKind.ThrowIn)
    case 6 => Some(RestartKind.Penalty)
    case _ => throw new IllegalArgumentException("Unknown GRF restart")

  def validate(status: Status, previous: DetailedMatch, events: Vector[GrfEvent], target: Int,
      priorTick: Int, nextEvent: Int): Unit =
    require(status.protocol == GrfRequest.protocolVersion, "Incompatible GRF manager protocol")
    val ms = status.matchTimeMs
    require(ms >= previous.clock.matchTimeMs && ms <= 5400000 && ms <= target + 1800)
    require(status.physicsTick >= priorTick && status.teams.size == 2)
    require(status.phase.ordinal >= previous.phase.ordinal)
    require(status.windowId >= 0 && (status.windowId > 0) == Set(Reason.HalfTime, Reason.Restart)(status.reason))
    require(if status.windowId == 0 then status.restart == -1 else restartKind(status.restart).isDefined)
    require(status.score.size == 2 && status.halfTime.size == 2)
    status.phase match
      case ManagerPhase.PreMatch => throw new IllegalArgumentException("Kickoff did not start")
      case ManagerPhase.FirstHalf => require(ms < 2700000)
      case ManagerPhase.SecondHalf => require(ms >= 2700000 && ms < 5400000 && previous.phase.ordinal >= ManagerPhase.HalfTime.ordinal)
      case ManagerPhase.HalfTime => require(ms == 2700000 && status.score == status.halfTime)
      case ManagerPhase.FullTime => require(ms == 5400000 && previous.phase.ordinal >= ManagerPhase.HalfTime.ordinal)
    val phases = events.filter(_.boundary)
    def boundary(reason: Reason, kind: EventKind): Unit =
      require(status.reason == reason && phases.size == 1 && phases.head == events.last)
      require(events.last.kind == kind && events.last.ms == ms && events.last.tick == status.physicsTick)
    status.phase match
      case ManagerPhase.HalfTime => boundary(Reason.HalfTime, EventKind.HalfTime)
      case ManagerPhase.FullTime => boundary(Reason.FullTime, EventKind.FullTime)
      case _ =>
        require(phases.isEmpty && (status.reason == Reason.Restart || (status.reason == Reason.TargetReached && ms >= target)))
    validateEvents(events, status, previous.clock.matchTimeMs, priorTick, nextEvent)

  def validateEvents(events: Vector[GrfEvent], status: Status, fromMs: Int, priorTick: Int, nextEvent: Int): Unit =
    var lastMs = fromMs
    var lastTick = priorTick
    events.zipWithIndex.foreach { (event, i) =>
      require(event.sequence == nextEvent + i && event.ms >= lastMs && event.ms <= status.matchTimeMs)
      require(event.tick >= lastTick && event.tick <= status.physicsTick)
      lastMs = event.ms
      lastTick = event.tick
      if event.boundary then require(event.side == -1 && event.actor == -1 && event.other == -1)
      else
        require(status.teams.indices.contains(event.side))
        if event.kind == EventKind.CornerAwarded then require(event.actor == -1 && event.other == -1)
        else
          val actorSide = if event.kind == EventKind.OwnGoal then 1 - event.side else event.side
          require((event.goal && event.actor == -1) || status.teams(actorSide).players.indices.contains(event.actor))
          require(event.other == -1 || status.teams(1 - event.side).players.indices.contains(event.other))
          if event.kind == EventKind.Offside then require(event.other == -1)
    }
