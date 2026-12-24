package services.matches.utils.grf

import services.tactics.objects.FormationSlot
import services.athlete.objects.{AthleteAttributes, AthleteId, Position}
import services.career.objects.CareerId
import services.matches.objects.*
import services.matches.utils.grf.protocol.*
import services.matches.utils.grf.protocol.GrfRequest.*

private[matches] object GrfRequestBuilder:
  final case class Prepared(request: GrfRequest, priorTick: Int, nextEvent: Int,
      current: Vector[MatchPlan], applied: Vector[MatchPlan]):
    val teams = request.start.teams.map(_.team)
    val squads = request.start.teams.map(_.roster)
    val plans = current.map(previous => applied.find(_.teamId == previous.teamId).getOrElse(previous))

  def prepare(world: CareerId, seed: Long, fixture: Match, detail: DetailedMatch, saved: Option[GrfContinuation],
      target: Int, stop: Boolean, confirm: Option[Int], recordPlayback: Boolean): Prepared =
    val teams = Vector(fixture.home, fixture.away)
    val frozen = detail.participants.map(a => a.id -> a.attributes).toMap
    val opening = teams.map { team =>
      val plan = detail.openingPlans.find(_.teamId == team).get
      val ids = roster(plan)
      Team(team, ids, formation(plan), plan.tactic.instructions, ids.map(frozen),
        GrfDirectives.compile(plan.tactic, ids, frozen))
    }
    val start = Start(protocolVersion, world, fixture.id,
      ((seed ^ fixture.id.value.hashCode.toLong) & 0x7fffffffL).toInt, opening, statistics = true)
    val current = teams.map(team => detail.currentPlan(team).get)
    val applied = if confirm.isDefined then detail.pending else Vector.empty
    val changes = applied.flatMap { plan =>
      val side = teams.indexOf(plan.teamId)
      change(side, opening(side).roster, current(side), plan, frozen)
    }
    val before = saved.map { _ => current.zip(opening).map { (plan, team) =>
      val slots = ordered(plan).map(_.filterNot(detail.dismissed).fold(-1)(id => team.roster.indexOf(id)))
      Expected(slots, plan.tactic.instructions, formation(plan).map(_.lane),
        GrfDirectives.compile(plan.tactic, team.roster, frozen))
    }}
    val request = GrfRequest(start, saved.map(_.snapshot), target, if recordPlayback then 1000 else 0,
      stop || (confirm.isEmpty && detail.pending.nonEmpty), changes, confirm, before)
    Prepared(request, saved.fold(0)(_.physicsTick), saved.fold(0)(_.nextEvent), current, applied)

  def ordered(plan: MatchPlan): Vector[Option[AthleteId]] =
    val starters = plan.lineup.starters.map(a => a.slotId -> a.athleteId).toMap
    plan.tactic.formation.slots.map(slot => starters.get(slot.id))

  def roster(plan: MatchPlan): Vector[AthleteId] = ordered(plan).map(_.get) ++ plan.lineup.substitutes

  private[matches] def role(slot: FormationSlot): Role = slot.position match
    case Position.Goalkeeper => Role.GK
    case Position.CentreBack => Role.CB
    case Position.FullBack => if slot.point.y < 50 then Role.LB else Role.RB
    case Position.DefensiveMidfield => Role.DM
    case Position.CentralMidfield => Role.CM
    case Position.AttackingMidfield => Role.AM
    case Position.Winger => if slot.point.y < 50 then Role.LM else Role.RM
    case Position.Striker => Role.CF

  private[matches] def formation(plan: MatchPlan): Vector[Slot] =
    val slots = plan.tactic.formation.slots
    val outfield = slots.filterNot(_.position == Position.Goalkeeper).map(_.point.x)
    // The default board spans 18..49. Reserve 32 points so tighter lines stay
    // compact and a single line never divides by zero. Y already spans the pitch.
    val centre = (outfield.min + outfield.max) / 2
    val halfDepth = math.max(16.0, (outfield.max - outfield.min) / 2)
    slots.map { slot =>
      val x = slot.point.x
      val referenceX = if slot.position == Position.Goalkeeper then x / 50 - 1
        else math.max(-1.0, math.min(1.0, (x - centre) / halfDepth))
      val y = slot.point.y
      Slot(x, y, role(slot), referenceX, if y*3 < 100 then "Left" else if y*3 > 200 then "Right" else "Centre")
    }

  /** Compare the values actually transmitted, ignoring Scala slot names and version numbers. */
  def change(side: Int, ids: Vector[AthleteId], previous: MatchPlan, next: MatchPlan,
      frozen: Map[AthleteId, AthleteAttributes] = Map.empty): Option[Change] =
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
    val directives = GrfDirectives.compile(next.tactic, ids, frozen)
    val changed = directives != GrfDirectives.compile(previous.tactic, ids, frozen)
    Option.when(formationChanged || instructionsChanged || changed || lineup != ordered(previous)) {
      Change(side, slots, Option.when(formationChanged)(shape),
        Option.when(instructionsChanged)(next.tactic.instructions), Option.when(changed)(directives))
    }
