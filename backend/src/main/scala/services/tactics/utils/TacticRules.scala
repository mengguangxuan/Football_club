package services.tactics.utils

import services.career.objects.CareerError
import services.tactics.objects.*
import services.tactics.objects.apiTypes.*
import services.tactics.objects.apiTypes.TacticNotice.*
import services.tactics.objects.apiTypes.TacticProblem.*
import services.athlete.objects.Position.*
import services.athlete.objects.{AthleteId, Position}
import cats.data.NonEmptyVector
import services.squad.objects.TeamId

private[tactics] object TacticRules:
  def opening(team: TeamId): Tactic =
    val points = Vector(
      (Goalkeeper, 3, 50), (FullBack, 21, 13), (CentreBack, 18, 36), (CentreBack, 18, 64),
      (FullBack, 21, 87), (DefensiveMidfield, 29, 50), (CentralMidfield, 36, 35),
      (CentralMidfield, 36, 65), (Winger, 43, 12), (Winger, 43, 88), (Striker, 49, 50))
    val formation = Formation(points.zipWithIndex.map { case ((position, x, y), i) =>
      FormationSlot(FormationPositionId.opening(i), position, FormationPoint(x, y))
    })
    Tactic(TacticId(s"opening-${team.value}"), 1, formation, TeamInstructions.default)

  val maxRules = 128
  val maxLimits = 64

  def validate(tactic: Tactic, previous: Option[Tactic]): Either[CareerError, Unit] =
    review(tactic, previous, None) match
      case TacticReview.Rejected(errors) => Left(CareerError.InvalidInput(errors.head.toString))
      case _ => Right(())

  def formationProblems(formation: Formation): Vector[TacticProblem] =
    val slots = formation.slots
    val keepers = slots.count(_.position == Position.Goalkeeper)
    val ids = slots.map(_.id)
    Vector(Option.when(slots.size != 11)(WrongSize(slots.size)),
      Option.when(keepers != 1)(GoalkeeperCount(keepers))).flatten ++
      ids.diff(ids.distinct).distinct.map(DuplicatePosition.apply) ++ slots.collect {
        case s if !Vector(s.point.x, s.point.y).forall(x => x >= 0 && x <= 100) => OutsidePitch(s.id)
      }

  def rules(entries: Vector[CoachTactic]): Vector[(RuleRef, Rule)] =
    entries.flatMap(e => e.rules.zipWithIndex.map((r,i) => RuleRef(e.id,i) -> r))

  def limits(entries: Vector[CoachTactic]): Vector[(LimitRef, RunLimit)] =
    entries.flatMap(e => e.runLimits.zipWithIndex.map((l,i) => LimitRef(e.id,i) -> l))

  def targets(entries: Vector[CoachTactic]): Vector[(TargetUse, Target)] =
    rules(entries).flatMap { (ref, rule) =>
      val carrier = rule.instruction match
        case Instruction.Support(_, when) => when.carrier.map(f => TargetUse.Carrier(ref) -> f.who)
        case _ => None
      Vector(TargetUse.Executor(ref) -> rule.target) ++ carrier
    } ++ limits(entries).map((ref, l) => TargetUse.RunGroup(ref) -> l.group)

  def playerIds(entries: Vector[CoachTactic]): Set[AthleteId] =
    targets(entries).collect { case (_, Target.Players(ids)) => ids.toSortedSet }.flatten.toSet

  def review(t: Tactic, previous: Option[Tactic], members: Option[Set[AthleteId]],
      unresolved: Vector[AthleteId] = Vector.empty): TacticReview =
    val errors = Vector.newBuilder[TacticProblem]
    val notes = Vector.newBuilder[TacticNotice]
    val slots = t.formation.slots
    val ids = slots.map(_.id)
    if t.id.value.trim.isEmpty || t.version < 1 || t.version != previous.fold(1)(_.version + 1) then
      errors += InvalidVersion
    errors ++= formationProblems(t.formation)
    if previous.exists(_.formation.slots.map(_.id) != ids) then errors += ChangedPositionOrder
    if !t.instructions.inRange then errors += InvalidInstructions
    if unresolved.nonEmpty then errors += UnresolvedPlayers(unresolved)
    val indices = t.entries.indices.toVector.groupBy(i => t.entries(i).id)
    t.entries.map(_.id).distinct.foreach { id =>
      if indices(id).size > 1 then errors += DuplicateEntry(id, NonEmptyVector.fromVectorUnsafe(indices(id)))
    }
    t.entries.foreach { e =>
      if e.name.isBlank || e.instruction.isBlank then errors += BlankText(e.id)
      if e.rules.isEmpty && e.runLimits.isEmpty then errors += EmptyEntry(e.id)
    }
    targets(t.entries).foreach {
      case (use, Target.FormationPositions(xs)) =>
        xs.toSortedSet.filterNot(ids.contains).foreach(id => errors += UnknownPosition(use, id))
      case (use, Target.Positions(kinds)) =>
        kinds.toSortedSet.filterNot(k => slots.exists(_.position == k)).foreach(k => notes += NoMatchingPosition(use, k))
      case (use, Target.Players(xs)) =>
        xs.toSortedSet.filter(id => members.exists(!_.contains(id)) && !unresolved.contains(id))
          .foreach(id => notes += PlayerOutsideSquad(use, id))
      case _ => ()
    }
    val rr = rules(t.entries)
    val ll = limits(t.entries)
    val normalized = t.directives
    if normalized.isLeft then
      val first = scala.collection.mutable.Map.empty[(Target, Instruction, Option[ScoreState]), (RuleRef, Tendency)]
      rr.foreach { (ref, r) =>
        val (other, tendency) = first.getOrElseUpdate((r.target,r.instruction,r.score), (ref,r.tendency))
        if tendency != r.tendency then errors += ConflictingRules(other, ref)
      }
    normalized.foreach { d =>
      if d.rules.size > maxRules || d.runLimits.size > maxLimits then
        errors += TooManyDirectives(d.rules.size, d.runLimits.size)
    }
    NonEmptyVector.fromVector(errors.result()) match
      case Some(problems) => TacticReview.Rejected(problems)
      case None =>
        val d = normalized.toOption.get
        val ruleOrigins = rr.groupMap(_._2)(_._1)
        val limitOrigins = ll.groupMap { case (_, l) => (l.group, l.kind) }(_._1)
        val sources = DirectiveSources(
          d.rules.map(r => NonEmptyVector.fromVectorUnsafe(ruleOrigins(r))),
          d.runLimits.map(l => NonEmptyVector.fromVectorUnsafe(limitOrigins((l.group,l.kind)))))
        sources.rules.foreach(refs => refs.tail.foreach(ref => notes += DuplicateRule(ref, refs.head)))
        sources.limits.zip(d.runLimits).foreach { (refs, l) =>
          if refs.tail.nonEmpty then notes += CombinedLimits(refs, l)
        }
        TacticReview.Ready(t, notes.result(), d, sources)
