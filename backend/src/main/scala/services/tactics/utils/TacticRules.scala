package services.tactics.utils

import services.career.objects.CareerError
import services.career.objects.CareerError.InvalidInput
import services.tactics.objects.*
import services.athlete.objects.Position
import services.squad.objects.TeamId

private[tactics] object TacticRules:
  private[tactics] def requireThat(ok: Boolean, message: => String): Either[CareerError, Unit] =
    Either.cond(ok, (), InvalidInput(message))

  private def unique[A](values: Vector[A]): Boolean = values.distinct.size == values.size

  def opening(team: TeamId): Tactic =
    import Position.*
    val points = Vector(
      (Goalkeeper, 3, 50), (FullBack, 21, 13), (CentreBack, 18, 36), (CentreBack, 18, 64),
      (FullBack, 21, 87), (DefensiveMidfield, 29, 50), (CentralMidfield, 36, 35),
      (CentralMidfield, 36, 65), (Winger, 43, 12), (Winger, 43, 88), (Striker, 49, 50))
    val formation = Formation(points.zipWithIndex.map { case ((position, x, y), i) =>
      FormationSlot(FormationPositionId.opening(i), position, FormationPoint(x, y))
    })
    Tactic(TacticId(s"opening-${team.value}"), 1, formation, TeamInstructions.default)

  def validate(tactic: Tactic, previous: Option[Tactic]): Either[CareerError, Unit] =
    val slots = tactic.formation.slots
    val ids = slots.map(_.id)
    val points = slots.map(_.point)
    val instructions = tactic.instructions
    for
      _ <- requireThat(tactic.id.value.trim.nonEmpty && tactic.version > 0 && tactic.version == previous.fold(1)(_.version + 1), "Tactic version must be the next version")
      _ <- requireThat(slots.size == 11 && unique(ids) && slots.count(_.position == Position.Goalkeeper) == 1, "Formation requires eleven unique slots and one goalkeeper")
      _ <- requireThat(points.forall(p => p.x >= 0 && p.x <= 100 && p.y >= 0 && p.y <= 100), "Pitch coordinates must be between 0 and 100")
      _ <- requireThat(previous.forall(_.formation.slots.map(_.id) == ids), "Keep stable slot IDs in the same order")
      _ <- requireThat(instructions.inRange,
        "GRF instructions must be between 0 and 1")
      _ <- validateEntries(tactic, ids.toSet)
    yield ()

  private def validateEntries(tactic: Tactic, slots: Set[FormationPositionId]): Either[CareerError, Unit] =
    def known(target: Target): Boolean = target match
      case Target.FormationPositions(ids) => ids.toSortedSet.forall(slots.contains)
      case _ => true
    def valid(rule: Rule): Boolean = known(rule.target) && (rule.instruction match
      case Instruction.Support(_, when) => when.carrier.forall(c => known(c.who))
      case _ => true)
    for
      _ <- requireThat(unique(tactic.entries.map(_.id)), "Duplicate coaching entry")
      _ <- requireThat(tactic.entries.forall(e => e.name.trim.nonEmpty && e.instruction.trim.nonEmpty &&
        (e.rules.nonEmpty || e.runLimits.nonEmpty)), "Empty coaching entry")
      d <- tactic.directives.left.map(InvalidInput(_))
      _ <- requireThat(d.rules.forall(valid) && d.runLimits.forall(l => known(l.group)), "Unknown formation position")
      _ <- requireThat(d.rules.size <= 128 && d.runLimits.size <= 64, "Too many GRF directives")
    yield ()
