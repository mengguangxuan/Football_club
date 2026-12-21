package services.matches.utils

import io.circe.{Decoder, Json}
import io.circe.generic.semiauto.deriveDecoder
import io.circe.syntax.*
import services.matches.objects.*
import services.athlete.objects.{AthleteId, Position}

/** Private transport for the native engine. Squad indices stay inside this adapter. */
private[matches] object ManagerProtocol:
  type Event = (String, Int, Int, Int, Int, Int, Int)
  final case class Appearance(squadIndex: Int, entered: Int, left: Int, dismissed: Boolean,
    playedMs: Int, fitness: Double, cards: Int, goals: Option[Int], shots: Option[Int])
  final case class Side(slots: Vector[Int], used: Int, shots: Int, ownGoalsFor: Int,
    uncreditedGoals: Int, players: Vector[Appearance])
  final case class Status(phase: ManagerPhase, reason: String, windowId: Int, matchTimeMs: Int,
    physicsTick: Int, score: Vector[Int], halfTime: Vector[Int], teams: Vector[Side])
  final case class Response(status: Status, build: String, events: Vector[Event], snapshot: Option[Json],
    report: Option[Json])
  given Decoder[Appearance] = deriveDecoder
  given Decoder[Side] = deriveDecoder
  given Decoder[Status] = deriveDecoder
  given Decoder[Response] = deriveDecoder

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

  def validate(status: Status, previous: ManagerProgress, events: Vector[Event], target: Int): Unit =
    val ms = status.matchTimeMs
    require(ms >= previous.matchTimeMs && ms <= 5400000 && ms <= target + 1800)
    require(status.physicsTick >= previous.physicsTick && status.teams.size == 2)
    require(status.phase.ordinal >= previous.phase.ordinal)
    require(status.windowId >= 0 && (status.windowId > 0) == Set("HalfTime", "Restart")(status.reason))
    require(status.score.size == 2 && status.halfTime.size == 2)
    status.phase match
      case ManagerPhase.PreMatch => throw new IllegalArgumentException("Kickoff did not start")
      case ManagerPhase.FirstHalf => require(ms < 2700000)
      case ManagerPhase.SecondHalf => require(ms >= 2700000 && ms < 5400000 && previous.phase.ordinal >= ManagerPhase.HalfTime.ordinal)
      case ManagerPhase.HalfTime => require(ms == 2700000 && status.score == status.halfTime)
      case ManagerPhase.FullTime => require(ms == 5400000 && previous.phase.ordinal >= ManagerPhase.HalfTime.ordinal)
    val boundary = status.phase == ManagerPhase.HalfTime || status.phase == ManagerPhase.FullTime
    val phases = events.filter(e => e._1 == "HalfTime" || e._1 == "FullTime")
    if boundary then
      require(status.reason == status.phase.wire && phases.size == 1 && phases.head == events.last)
      require(events.last._1 == status.reason && events.last._5 == ms && events.last._6 == status.physicsTick)
    else
      require(phases.isEmpty && (status.reason == "Restart" || (status.reason == "TargetReached" && ms >= target)))
    events.zipWithIndex.foreach { case ((_, _, _, _, time, tick, sequence), i) =>
      require(sequence == previous.nextEvent + i && time >= previous.matchTimeMs && time <= ms)
      require(tick >= previous.physicsTick && tick <= status.physicsTick)
    }
