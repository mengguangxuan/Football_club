package services.football.utils

import scala.util.Random
import services.football.objects.*
import services.football.utils.CoachTactics.*
import services.football.utils.TacticalMovement.*

private[football] object MatchEngine:
  private val StepSeconds = 5
  private val HalfSeconds = 45 * 60
  private val Centre = PitchPoint(50, 50)
  private val LeftPost = 46.5
  private val RightPost = 53.5
  private val Crossbar = 2.44
  private val PassSpeed = 28.0

  private final case class Player(plan: MatchPlan, assignment: LineupAssignment, slot: FormationSlot,
    role: PositionInstruction, athlete: Athlete, practiced: Boolean):
    def id: AthleteId = assignment.athleteId
    def team: TeamId = plan.teamId
    def keeper: Boolean = slot.position == Position.Goalkeeper

    def skill(rating: AthleteAttributes => Int, minute: Int): Double =
      val familiarity = athlete.profile.positions.find(_.position == slot.position).map(_.proficiency).getOrElse(35)
      rating(athlete.attributes) * (0.55 + athlete.condition.fitness * 0.004 - minute * 0.001) +
        familiarity * 0.12 + (if practiced then 4 else 0)

  private enum Movement:
    case Run(target: PitchPoint, speed: Double)
    case Mark(target: AthleteId, markerAt: PitchPoint, targetAt: PitchPoint, speed: Double)

  private final case class PassOption(receiver: Player, target: PitchPoint, score: Double, avoided: Option[AthleteId] = None)

  private enum BallChoice:
    case Pass(option: PassOption)
    case Carry(target: PitchPoint)
    case Shoot(target: PitchPoint)

  private[football] def advance(state: CareerState, fixture: Match, detail: DetailedMatch):
    (DetailedMatch, Vector[AthleteAction], Vector[MatchFrame]) =
    new Segment(state, fixture, detail).play()

  private final class Segment(state: CareerState, fixture: Match, detail: DetailedMatch):
    private val homeIndex = detail.plans.lastIndexWhere(_.teamId == fixture.home)
    private val awayIndex = detail.plans.lastIndexWhere(_.teamId == fixture.away)
    private val athletes = detail.participants.map(player => player.id -> player).toMap
    private val players = Vector(detail.plans(homeIndex), detail.plans(awayIndex)).flatMap { plan =>
      plan.lineup.starters.map { assignment =>
        val slot = plan.tactic.formation.slots.find(_.id == assignment.slotId).get
        val role = plan.tactic.positions.find(_.slotId == slot.id).getOrElse(
          PositionInstruction(slot.id, InPossessionRole.OfferSupport, OutOfPossessionRole.MaintainShape))
        val practiced = state.training.exists { session =>
          session.teamId == plan.teamId && (session.state match
            case TrainingState.Completed(effects) =>
              effects.exists(e => e.athleteId == assignment.athleteId && !e.leftEarly.contains(true))
            case _ => false) && (session.content match
            case TrainingContent.Tactical(_, id, version, slots) =>
              id == plan.tactic.id && version == plan.tactic.version && slots.contains(slot.id)
            case _ => false)
        }
        Player(plan, assignment, slot, role, athletes(assignment.athleteId), practiced)
      }
    }
    private val byId = players.map(p => p.id -> p).toMap
    private val byTeam = players.groupBy(_.team)
    private val ties = state.relationships.groupBy(r => (r.teamId, r.from, r.to))
    private val seed = state.seed ^ fixture.id.value.hashCode.toLong
    private val openingTeam = if new Random(seed).nextBoolean() then fixture.home else fixture.away
    private val events = Vector.newBuilder[MatchEvent]
    private val frames = Vector.newBuilder[MatchFrame]
    private val playback = Vector.newBuilder[MatchFrame]
    private val actions = Vector.newBuilder[AthleteAction]
    private var second = detail.clock.minute * 60
    private var sequence = 0
    private var score = detail.score
    private val until = (second + 15 * 60).min(HalfSeconds * 2)
    private val random = new Random(seed ^ (second.toLong * 6364136223846793005L))
    private val saved = detail.field
    private val previousPositions = saved.map(_.players).orElse(detail.frames.lastOption.map(_.players))
      .getOrElse(Vector.empty).map(p => p.athleteId -> p.point).toMap
    private val previousSlots = detail.frames.lastOption.toVector.flatMap { frame =>
      Vector(frame.homePlan, frame.awayPlan).flatMap { index =>
        val plan = detail.plans(index)
        plan.lineup.starters.flatMap(a => previousPositions.get(a.athleteId).map(p => (plan.teamId, a.slotId) -> p))
      }
    }.toMap
    private var positions = players.map { player =>
      player.id -> previousPositions.getOrElse(player.id,
        previousSlots.getOrElse((player.team, player.slot.id), orient(player.team, player.slot.outOfPossession)))
    }.toMap
    private val initialTeam = if second < HalfSeconds then openingTeam else other(openingTeam)
    private var possession = saved.map(_.lastPossession).getOrElse(initialTeam)
    private var regainedAt = saved.map(_.regainedAt).getOrElse(-60)
    private var ball = saved.map(_.ball).getOrElse {
      detail.frames.lastOption match
        case Some(frame) if second != HalfSeconds => MatchBall.Loose(frame.ball)
        case _ => MatchBall.Kickoff(initialTeam)
    } match
      case MatchBall.Held(id, _) if !byId.contains(id) => MatchBall.Loose(previousPositions(id))
      case current => current

    def play(): (DetailedMatch, Vector[AthleteAction], Vector[MatchFrame]) =
      if second == 0 then playback += captureFrame()
      while second < until do
        second += StepSeconds
        sequence = 0
        step()
        val current = captureFrame()
        playback += current
        if second % 60 == 0 then frames += current
        if second == HalfSeconds then
          record(MatchAction.HalfTime)
          ball = MatchBall.Kickoff(other(openingTeam))
      if until == HalfSeconds * 2 then record(MatchAction.FullTime)
      val field = Option.when(until < HalfSeconds * 2)(MatchField(playerPositions, ball, possession, regainedAt))
      val updated = detail.copy(clock = clock, score = score, events = detail.events ++ events.result(),
        frames = detail.frames ++ frames.result(), field = field)
      (updated, actions.result(), playback.result())

    private def other(team: TeamId): TeamId = if team == fixture.home then fixture.away else fixture.home
    private def orient(team: TeamId, location: PitchPoint): PitchPoint =
      if team == fixture.home then location else turn(location)
    private def clock: MatchClock = MatchClock(second / 60, sequence, Some(second % 60))
    private def playerPositions: Vector[PlayerPosition] = players.map(p => PlayerPosition(p.id, positions(p.id)))

    private def record(action: MatchAction): Unit =
      sequence += 1
      events += MatchEvent(clock, action)

    private def captureFrame(): MatchFrame =
      MatchFrame(clock, homeIndex, awayIndex, ballPoint, playerPositions)

    private def recordFrame(): Unit = frames += captureFrame()

    private def ballPoint: PitchPoint = ball match
      case MatchBall.Held(id, _) => positions(id)
      case MatchBall.Passing(_, at, _) => at
      case MatchBall.Loose(at) => at
      case MatchBall.Kickoff(_) => Centre

    private def step(): Unit = ball match
      case MatchBall.Kickoff(team) =>
        kickoff(team)
      case MatchBall.Held(id, needsControl) =>
        val carrier = byId(id)
        val beforeMovement = positions
        movePlayers(Some(carrier), Set(carrier.id), ballPoint)
        playBall(carrier, needsControl, beforeMovement)
      case MatchBall.Passing(passer, at, target) =>
        movePlayers(None, chasers(target, Some(passer)), target)
        travelPass(passer, at, target)
      case MatchBall.Loose(at) =>
        movePlayers(None, chasers(at, None), at)
        players.filter(p => distance(positions(p.id), at) <= 2.5)
          .minByOption(p => distance(positions(p.id), at)).foreach { winner =>
            takeBall(winner, needsControl = true)
            record(MatchAction.Recovery(winner.team, winner.id))
          }

    private def kickoff(team: TeamId): Unit =
      val taker = byTeam(team).filterNot(_.keeper).minBy(p => distance(p.slot.inPossession, Centre) -
        p.athlete.attributes.passing * 0.12)
      positions = players.map { p =>
        val base = if p.team == team then p.slot.inPossession else p.slot.outOfPossession
        p.id -> (if p.id == taker.id then Centre else orient(p.team, point(base.x.min(47), base.y)))
      }.toMap
      takeBall(taker, needsControl = false)
      regainedAt = -60
      record(MatchAction.Kickoff(team))
      recordFrame()

    private def chasers(target: PitchPoint, excluded: Option[AthleteId]): Set[AthleteId] =
      byTeam.valuesIterator.flatMap { team =>
        team.filterNot(p => excluded.contains(p.id)).minByOption(p => distance(positions(p.id), target)).map(_.id)
      }.toSet

    private def tacticalIntent(plan: MatchPlan): Double =
      val goalsAhead = if plan.teamId == fixture.home then score.homeGoals - score.awayGoals
        else score.awayGoals - score.homeGoals
      mentality(plan.tactic.instructions, goalsAhead, clock.minute)

    private def pace(player: Player): Double = 3.0 + player.skill(_.pace, clock.minute) * 0.055

    private def movePlayers(carrier: Option[Player], occupied: Set[AthleteId], target: PitchPoint): Unit =
      val before = positions
      val defenders = byTeam(other(possession))
      val attackers = byTeam(possession)
      val press = carrier.exists { p =>
        val defence = defenders.head.plan.tactic.instructions
        val onLoss = second - regainedAt <= 15
        if onLoss then defence.transition.onLoss == OnLoss.CounterPress
        else shouldPress(defence.outOfPossession.pressing, orient(defenders.head.team, before(p.id)))
      }
      val presser = Option.when(press)(defenders.filterNot(_.keeper).minBy { p =>
        distance(before(p.id), target) / pace(p) - (if p.role.outOfPossession == OutOfPossessionRole.Press then 0.8 else 0)
      }).filter(p => distance(before(p.id), target) <= 24)
      val marks = coverAssignments(defenders, attackers, presser, before)
      val attackPositions = attackers.filterNot(_.keeper).map(p => p.id -> before(p.id))
      val defencePositions = defenders.filterNot(_.keeper).map(p => before(p.id))
      positions = players.map { p =>
        val from = before(p.id)
        val speed = pace(p)
        val movement =
          if carrier.exists(_.id == p.id) then Movement.Run(from, speed)
          else if occupied.contains(p.id) then Movement.Run(target, speed)
          else if presser.contains(p) then Movement.Mark(carrier.get.id, from, target, speed)
          else if marks.contains(p.id) then
            val opponent = marks(p.id)
            Movement.Mark(opponent, from, before(opponent), speed * 0.8)
          else if p.team == possession && !p.keeper && p.role.inPossession != InPossessionRole.HoldPosition &&
            distance(from, target) < 26 then
            val anchor = shapeTarget(p, target)
            val teammates = attackPositions.collect { case (id, at) if id != p.id => at }
            val to = supportTarget(anchor, from, target, teammates, defencePositions, p.plan.tactic.instructions.inPossession.passing)
            Movement.Run(to, speed * 0.75)
          else Movement.Run(shapeTarget(p, target), speed * 0.75)
        val next = movement match
          case Movement.Run(to, rate) => approach(from, to, rate)
          case Movement.Mark(marked, markerAt, targetAt, rate) =>
            val gap = if carrier.exists(_.id == marked) then 1.0 else 3.0
            val goalSide = orient(p.team, PitchPoint(0, 50))
            approach(markerAt, approach(targetAt, goalSide, gap), rate)
        p.id -> next
      }.toMap
      presser.filter(p => distance(before(p.id), target) > 6 && distance(positions(p.id), target) <= 6)
        .foreach(p => record(MatchAction.Pressure(p.team, p.id, carrier.get.id)))

    private def coverAssignments(defenders: Vector[Player], attackers: Vector[Player], presser: Option[Player],
      before: Map[AthleteId, PitchPoint]): Map[AthleteId, AthleteId] =
      val goal = orient(defenders.head.team, PitchPoint(0, 50))
      val cover = defenders.filter(p => !p.keeper && !presser.contains(p) && p.role.outOfPossession == OutOfPossessionRole.Cover)
      val threats = attackers.filterNot(_.keeper).sortBy(player => distance(before(player.id), goal))
      threats.foldLeft(Map.empty[AthleteId, AthleteId]) { (marked, opponent) =>
        val at = before(opponent.id)
        cover.iterator.filterNot(p => marked.contains(p.id)).filter(p => distance(before(p.id), at) <= 16)
          .minByOption(p => distance(before(p.id), at) / pace(p) + (before(p.id).x - goal.x).abs * 0.02)
          .fold(marked)(player => marked.updated(player.id, opponent.id))
      }

    private def shapeTarget(player: Player, ballAt: PitchPoint): PitchPoint =
      val relativeBall = orient(player.team, ballAt)
      val instructions = player.plan.tactic.instructions
      val slot = player.slot
      val relative =
        if player.keeper then
          val base = slot.outOfPossession
          point(base.x.min(10), 50 + (relativeBall.y - 50) * 0.12)
        else if player.team == possession then
          val base = attacking(slot.inPossession, player.role.inPossession, relativeBall)
          val traits = player.athlete.profile.traits
          val roleAllowsRun = player.role.inPossession != InPossessionRole.HoldPosition &&
            !traits.contains(AthleteTrait.HoldsPosition)
          val depth = if roleAllowsRun && traits.contains(AthleteTrait.RunsInBehind) then 4.0 else 0.0
          val overlap = if roleAllowsRun && traits.contains(AthleteTrait.Overlaps) then 0.10 else 0.0
          val inside = if roleAllowsRun && traits.contains(AthleteTrait.CutsInside) then 0.17 else 0.0
          val destination = point(base.x + depth, base.y + (base.y - 50) * (overlap - inside))
          formationAnchor(destination, relativeBall, instructions, tacticalIntent(player.plan), attacking = true)
        else
          val regrouping = second - regainedAt <= 15 && instructions.transition.onLoss == OnLoss.Regroup
          val base = defensive(slot.outOfPossession, instructions.outOfPossession.block, regrouping)
          formationAnchor(base, relativeBall, instructions, tacticalIntent(player.plan), attacking = false)
      orient(player.team, relative)

    private def takeBall(player: Player, needsControl: Boolean): Unit =
      if player.team != possession then
        possession = player.team
        regainedAt = second
      ball = MatchBall.Held(player.id, needsControl)

    private def playBall(player: Player, needsControl: Boolean, beforeMovement: Map[AthleteId, PitchPoint]): Unit =
      val from = positions(player.id)
      val defenders = byTeam(other(player.team))
      val marker = defenders.minBy(p => distance(positions(p.id), from))
      val gap = distance(positions(marker.id), from)
      val tackle = (0.16 + (marker.skill(_.tackling, clock.minute) - player.skill(_.positioning, clock.minute)) / 260)
        .max(0.04).min(0.45)
      if gap < 3.5 && random.nextDouble() < tackle then
        takeBall(marker, needsControl = true)
        record(MatchAction.Recovery(marker.team, marker.id))
      else if needsControl then
        takeBall(player, needsControl = false)
        record(MatchAction.Stop(player.team, player.id))
      else
        chooseAction(player, from, beforeMovement, defenders, gap) match
          case BallChoice.Pass(option) => pass(player, from, option)
          case BallChoice.Carry(target) => carry(player, from, target)
          case BallChoice.Shoot(target) => shoot(player, from, gap, target)

    private def chooseAction(player: Player, from: PitchPoint, beforeMovement: Map[AthleteId, PitchPoint],
      defenders: Vector[Player], pressure: Double): BallChoice =
      val relative = orient(player.team, from)
      val instructions = player.plan.tactic.instructions
      val intent = tacticalIntent(player.plan)
      val runners = defenders.map(p => Runner(positions(p.id), pace(p)))
      val passOption = choosePass(player, from, beforeMovement, runners, intent)
      val passScore = 40 + passOption.score + (player.skill(_.passing, clock.minute) - 65) * 0.15

      val carry = Option.when(!player.keeper) {
        val width = instructions.width.getOrElse(TeamWidth.Standard)
        val keepWidth = if relative.x >= 70 then 0.20 else if width == TeamWidth.Wide then 0.8 else 0.5
        val goal = point(relative.x + 22, 50 + (relative.y - 50) * keepWidth)
        val preferred = carryTarget(relative, goal, runners.map(r => orient(player.team, r.at)), width)
        Vector(preferred, point(relative.x + 4, relative.y - 6), point(relative.x + 4, relative.y + 6))
          .map(to => orient(player.team, approach(relative, to, carrySpeed(player))))
          .filter(to => distance(from, to) >= 1)
          .map { to =>
            val destination = orient(player.team, to)
            val advance = destination.x - relative.x
            val opening = shootingWindow(destination) - shootingWindow(relative)
            val risk = laneDanger(from, to, runners, carrySpeed(player))
            val style = if player.athlete.profile.traits.contains(AthleteTrait.CutsInside) &&
              math.abs(to.y - 50) < math.abs(from.y - 50) then 3.0 else 0.0
            val score = 34 + (0.7 + intent * 0.35) * advance + player.skill(_.pace, clock.minute) * 0.055 +
              opening * 18 + style - risk * 35
            BallChoice.Carry(to) -> score
          }.maxByOption(_._2)
      }.flatten

      val opening = shootingWindow(relative)
      val shot = Option.when(!player.keeper && opening >= 0.09) {
        val keeper = defenders.find(_.keeper).get
        val outfield = defenders.zip(runners).collect { case (p, runner) if !p.keeper => runner }
        Vector(47.7, 50.0, 52.3).map { y =>
          val target = orient(player.team, PitchPoint(100, y))
          val risk = laneDanger(from, target, outfield, 80)
          val placement = math.abs(target.y - positions(keeper.id).y)
          val score = 41 + opening * 27 + player.skill(_.finishing, clock.minute) * 0.15 +
            placement * 0.6 - risk * 32 - (5 - pressure).max(0) + intent * 3
          BallChoice.Shoot(target) -> score
        }.maxBy(_._2)
      }
      (Vector(BallChoice.Pass(passOption) -> passScore) ++ carry ++ shot).maxBy(_._2)._1

    private def shootingWindow(at: PitchPoint): Double =
      ((at.x - 68) / 28).max(0).min(1) * (1 - math.abs(at.y - 50) / 34).max(0)

    private def choosePass(player: Player, from: PitchPoint, beforeMovement: Map[AthleteId, PitchPoint],
      defenders: Vector[Runner], intent: Double): PassOption =
      val instructions = player.plan.tactic.instructions
      val orientedFrom = orient(player.team, from)
      val finalThird = ((orientedFrom.x - 60) / 20).max(0).min(1)
      val candidates = byTeam(player.team).filterNot(p => p.id == player.id || p.keeper).map { receiver =>
        val current = positions(receiver.id)
        val previous = beforeMovement(receiver.id)
        val lead = (distance(from, current) / PassSpeed).min(1.3)
        val projected = point(current.x + (current.x - previous.x) * lead, current.y + (current.y - previous.y) * lead)
        val target = orient(player.team, projected)
        val advance = target.x - orientedFrom.x
        val freedom = defenders.map(p => distance(p.at, projected)).min.min(15)
        val risk = laneDanger(from, projected, defenders, PassSpeed)
        val transition = if second - regainedAt > 15 then 0.0 else instructions.transition.onRegain match
          case OnRegain.Counter => advance * 0.34
          case OnRegain.Retain => -distance(from, projected) * 0.25
        val opening = (shootingWindow(target) - shootingWindow(orientedFrom)).max(0)
        val score = passPreference(instructions.inPossession.passing, orientedFrom, target) * 0.65 +
          focusPreference(instructions.inPossession.focus, target) * (0.60 - 0.45 * finalThird) +
          advance * (0.12 + intent * 0.2) + opening * 25 * finalThird +
          freedom * 0.52 + receiver.skill(_.finishing, clock.minute) * 0.12 + transition -
          risk * (35 - intent * 7)
        PassOption(receiver, projected, score)
      }
      val best = candidates.maxBy(_.score)
      val selected = candidates.filter(_.score >= best.score - 5).maxBy { option =>
        val relations = relationships(player, option.receiver)
        option.score + (if relations.contains(RelationshipKind.Following) then 2 else 0) -
          (if rivals(relations) then 5 else 0)
      }
      selected.copy(avoided = Option.when(selected.receiver != best.receiver && rivals(relationships(player, best.receiver)))(best.receiver.id))

    private def relationships(player: Player, receiver: Player): Vector[RelationshipKind] =
      ties.getOrElse((player.team, RelationshipPerson.Player(player.id), RelationshipPerson.Player(receiver.id)),
        Vector.empty).map(_.kind)

    private def rivals(relations: Vector[RelationshipKind]): Boolean = relations.exists {
      case RelationshipKind.Rivalry(focus) => focus.contains(RivalryFocus.Possession)
      case _ => false
    }

    private def carrySpeed(player: Player): Double = 3.3 + player.skill(_.pace, clock.minute) / 28

    private def carry(player: Player, from: PitchPoint, to: PitchPoint): Unit =
      val length = distance(from, to)
      val direction = PitchDirection((to.x - from.x) / length, (to.y - from.y) / length)
      positions = positions.updated(player.id, to)
      record(MatchAction.Carry(player.team, player.id, direction))

    private def pass(player: Player, from: PitchPoint, selected: PassOption): Unit =
      val ability = player.skill(_.passing, clock.minute)
      val error = (100 - ability).max(10) / 42 + distance(from, selected.target) / 65
      val target = point(selected.target.x + random.nextGaussian() * error,
        selected.target.y + random.nextGaussian() * error)
      ball = MatchBall.Passing(player.id, from, target)
      record(MatchAction.Pass(player.team, player.id, target))
      selected.avoided.foreach { teammate =>
        actions += AthleteAction(player.id, player.team, state.at,
          AthleteActionKind.AvoidPassingTo(fixture.id, clock, teammate, selected.receiver.id),
          Some(RelationshipPerson.Player(teammate)))
      }

    private def travelPass(passer: AthleteId, at: PitchPoint, target: PitchPoint): Unit =
      val next = approach(at, target, PassSpeed)
      val defenders = byTeam(other(possession))
      val marker = defenders.minBy(p => segmentDistance(positions(p.id), at, next))
      val gap = segmentDistance(positions(marker.id), at, next)
      val intercept = (0.30 + marker.skill(_.tackling, clock.minute) / 180 - gap * 0.10).max(0.05)
      if gap <= 3.2 && random.nextDouble() < intercept then
        takeBall(marker, needsControl = true)
        record(MatchAction.Recovery(marker.team, marker.id))
      else if next != target then ball = MatchBall.Passing(passer, next, target)
      else
        val receiver = players.filterNot(_.id == passer).minBy(p => distance(positions(p.id), target))
        if distance(positions(receiver.id), target) <= 4 then
          val attacking = receiver.team == possession
          takeBall(receiver, needsControl = true)
          if attacking then record(MatchAction.Progression(receiver.team, passer, receiver.id))
          else record(MatchAction.Recovery(receiver.team, receiver.id))
        else ball = MatchBall.Loose(target)

    private def shoot(player: Player, from: PitchPoint, pressure: Double, aim: PitchPoint): Unit =
      val defending = other(player.team)
      val keeper = byTeam(defending).find(_.keeper).get
      val ability = player.skill(_.finishing, clock.minute)
      val range = distance(from, aim)
      val spread = (108 - ability).max(15) / 33 + range / 20 + (5 - pressure).max(0) / 3
      val target = PitchPoint(aim.x, aim.y + random.nextGaussian() * spread)
      val height = (1.0 + random.nextGaussian() * spread * 0.43).max(0)
      record(MatchAction.Shoot(player.team, player.id, ShotTarget(target.x, target.y, height)))
      recordFrame()
      val onTarget = target.y >= LeftPost && target.y <= RightPost && height <= Crossbar
      val keeperPoint = positions(keeper.id)
      val save = (0.46 + range / 130 + keeper.skill(_.goalkeeping, clock.minute) / 225 -
        math.abs(keeperPoint.y - target.y) / 11 - height / 12).max(0.12).min(0.88)
      if onTarget && random.nextDouble() >= save then
        score = if player.team == fixture.home then score.copy(homeGoals = score.homeGoals + 1)
          else score.copy(awayGoals = score.awayGoals + 1)
        record(MatchAction.Goal(player.team, player.id))
        ball = MatchBall.Kickoff(defending)
      else
        if !onTarget then positions = positions.updated(keeper.id, orient(defending, PitchPoint(6, 50)))
        takeBall(keeper, needsControl = false)
        if onTarget then record(MatchAction.Recovery(keeper.team, keeper.id))

  private def segmentDistance(point: PitchPoint, from: PitchPoint, to: PitchPoint): Double =
    val dx = to.x - from.x
    val dy = to.y - from.y
    val length = dx * dx + dy * dy
    if length == 0 then distance(point, from)
    else
      val fraction = (((point.x - from.x) * dx + (point.y - from.y) * dy) / length).max(0).min(1)
      distance(point, PitchPoint(from.x + dx * fraction, from.y + dy * fraction))
