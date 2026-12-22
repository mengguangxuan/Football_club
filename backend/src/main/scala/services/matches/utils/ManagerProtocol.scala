package services.matches.utils

import io.circe.{Decoder, Encoder, Json}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import io.circe.syntax.*
import services.matches.objects.*
import services.athlete.objects.{AthleteId, Position}

/** Private transport for the native engine. Squad indices stay inside this adapter. */
private[matches] object ManagerProtocol:
  val protocolVersion = 5
  val snapshotVersion = 3
  final case class Continuation(physicsTick: Int, nextEvent: Int, snapshot: Json)
  object Continuation:
    given Decoder[Continuation] = deriveDecoder
    given Encoder[Continuation] = deriveEncoder

  enum EventKind:
    case In, Out, Goal, OwnGoal, Shot, Foul, Yellow, Red, Offside, CornerAwarded, HalfTime, FullTime

  final case class Event(kind: EventKind, side: Int, actor: Int, other: Int, ms: Int, tick: Int, sequence: Int):
    def boundary: Boolean = kind == EventKind.HalfTime || kind == EventKind.FullTime
    def goal: Boolean = kind == EventKind.Goal || kind == EventKind.OwnGoal

  given Decoder[EventKind] = Decoder.decodeString.emap(name =>
    EventKind.values.find(_.toString == name).toRight("Unknown GRF event " + name))
  given Decoder[Event] = Decoder[(EventKind, Int, Int, Int, Int, Int, Int)].map(Event.apply.tupled)

  final case class Appearance(squadIndex: Int, entered: Int, left: Int, dismissed: Boolean,
    playedMs: Int, fitness: Double, cards: Int, goals: Option[Int], shots: Option[Int])
  final case class Side(slots: Vector[Int], used: Int, shots: Int, ownGoalsFor: Int,
    uncreditedGoals: Int, players: Vector[Appearance], tactics: TeamInstructions)
  final case class Status(phase: ManagerPhase, reason: String, windowId: Int, matchTimeMs: Int,
    physicsTick: Int, score: Vector[Int], halfTime: Vector[Int], teams: Vector[Side], protocol: Int, restart: Int)
  final case class PositionSample(id: Int, x: Double, y: Double)
  final case class Sample(ms: Int, tick: Int, ball: Vector[Double], teams: Vector[Vector[PositionSample]])
  final case class Response(status: Status, build: String, events: Vector[Event], snapshot: Option[Json],
    report: Option[Json], confirmedMs: Option[Int], frames: Vector[Sample])
  given Decoder[PositionSample] = deriveDecoder
  given Decoder[Sample] = deriveDecoder
  given Decoder[Appearance] = deriveDecoder
  given Decoder[Side] = deriveDecoder
  given Decoder[Status] = deriveDecoder
  given Decoder[Response] = deriveDecoder

  def playback(samples: Vector[Sample], squads: Vector[Vector[AthleteId]], fromMs: Int,
      priorTick: Int, status: Status): Vector[MatchFrame] =
    def point(x: Double, y: Double): PitchPoint =
      require(x.isFinite && y.isFinite)
      PitchPoint((x + 1) * 50, (y / 0.42 + 1) * 50)
    var lastMs = fromMs
    var lastTick = priorTick
    samples.zipWithIndex.map { (sample, index) =>
      require(sample.ms >= lastMs && sample.ms <= status.matchTimeMs)
      require(sample.tick >= lastTick && sample.tick <= status.physicsTick)
      require(sample.ball.size == 3 && sample.ball.last.isFinite && sample.teams.size == squads.size)
      lastMs = sample.ms
      lastTick = sample.tick
      val players = sample.teams.zip(squads).flatMap { (team, ids) =>
        require(team.size <= 11 && team.map(_.id).distinct.size == team.size && team.forall(p => ids.indices.contains(p.id)))
        team.map(p => PlayerPosition(ids(p.id), point(p.x, p.y)))
      }
      MatchFrame(MatchClock(sample.ms, index), point(sample.ball(0), sample.ball(1)), Some(sample.ball(2)), players)
    }

  def ordered(plan: MatchPlan): Vector[Option[AthleteId]] =
    val starters = plan.lineup.starters.map(a => a.slotId -> a.athleteId).toMap
    plan.tactic.formation.slots.map(slot => starters.get(slot.id))

  def roster(plan: MatchPlan): Vector[AthleteId] = ordered(plan).map(_.get) ++ plan.lineup.substitutes

  private[matches] def role(slot: FormationSlot): String = slot.position match
    case Position.Goalkeeper => "GK"
    case Position.CentreBack => "CB"
    case Position.FullBack => if slot.point.y < 50 then "LB" else "RB"
    case Position.DefensiveMidfield => "DM"
    case Position.CentralMidfield => "CM"
    case Position.AttackingMidfield => "AM"
    case Position.Winger => if slot.point.y < 50 then "LM" else "RM"
    case Position.Striker => "CF"

  def formation(plan: MatchPlan): Json =
    plan.tactic.formation.slots.map { slot =>
      Json.obj("x" -> slot.point.x.asJson, "y" -> slot.point.y.asJson,
        "role" -> role(slot).asJson)
    }.asJson

  /** Compare the values actually transmitted, ignoring Scala slot names and version numbers. */
  def change(side: Int, ids: Vector[AthleteId], previous: MatchPlan, next: MatchPlan): Option[Json] =
    val lineup = ordered(next)
    val slots = lineup.map {
      case None => -1
      case Some(id) =>
        val index = ids.indexOf(id)
        require(index >= 0, "Unregistered player")
        index
    }
    val shape = formation(next)
    val formationChanged = shape != formation(previous)
    val instructionsChanged = previous.tactic.instructions != next.tactic.instructions
    Option.when(formationChanged || instructionsChanged || lineup != ordered(previous)) {
      Json.obj("side" -> side.asJson, "slots" -> slots.asJson,
        "formation" -> Option.when(formationChanged)(shape).asJson,
        "tactics" -> Option.when(instructionsChanged)(next.tactic.instructions).asJson
      ).dropNullValues
    }

  def verifyInstructions(actual: TeamInstructions, expected: TeamInstructions): Unit =
    // GRF stores its user properties as single precision, serialized as decimal strings.
    require(math.abs(actual.defenseWidth - expected.defenseWidth) <= 1e-6 &&
      math.abs(actual.offenseDepth - expected.offenseDepth) <= 1e-6, "GRF tactic acknowledgement mismatch")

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

  def validate(status: Status, previous: DetailedMatch, events: Vector[Event], target: Int,
      priorTick: Int, nextEvent: Int): Unit =
    require(status.protocol == protocolVersion, "Incompatible GRF manager protocol")
    val ms = status.matchTimeMs
    require(ms >= previous.clock.matchTimeMs && ms <= 5400000 && ms <= target + 1800)
    require(status.physicsTick >= priorTick && status.teams.size == 2)
    require(status.phase.ordinal >= previous.phase.ordinal)
    require(status.windowId >= 0 && (status.windowId > 0) == Set("HalfTime", "Restart")(status.reason))
    require(if status.windowId == 0 then status.restart == -1 else restartKind(status.restart).isDefined)
    require(status.score.size == 2 && status.halfTime.size == 2)
    status.phase match
      case ManagerPhase.PreMatch => throw new IllegalArgumentException("Kickoff did not start")
      case ManagerPhase.FirstHalf => require(ms < 2700000)
      case ManagerPhase.SecondHalf => require(ms >= 2700000 && ms < 5400000 && previous.phase.ordinal >= ManagerPhase.HalfTime.ordinal)
      case ManagerPhase.HalfTime => require(ms == 2700000 && status.score == status.halfTime)
      case ManagerPhase.FullTime => require(ms == 5400000 && previous.phase.ordinal >= ManagerPhase.HalfTime.ordinal)
    val boundary = status.phase == ManagerPhase.HalfTime || status.phase == ManagerPhase.FullTime
    val phases = events.filter(_.boundary)
    if boundary then
      require(status.reason == status.phase.wire && phases.size == 1 && phases.head == events.last)
      require(events.last.kind.toString == status.reason && events.last.ms == ms && events.last.tick == status.physicsTick)
    else
      require(phases.isEmpty && (status.reason == "Restart" || (status.reason == "TargetReached" && ms >= target)))
    validateEvents(events, status, previous.clock.matchTimeMs, priorTick, nextEvent)

  def validateEvents(events: Vector[Event], status: Status, fromMs: Int, priorTick: Int, nextEvent: Int): Unit =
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
