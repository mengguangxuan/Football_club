package services.matches.utils

import services.career.objects.CareerError
import services.career.objects.CareerError.InvalidInput
import services.matches.objects.*
import services.athlete.objects.Position
import services.squad.objects.TeamId

private[matches] object TacticRules:
  private[matches] def requireThat(ok: Boolean, message: => String): Either[CareerError, Unit] =
    Either.cond(ok, (), InvalidInput(message))

  private def unique[A](values: Vector[A]): Boolean = values.distinct.size == values.size

  def opening(team: TeamId): Tactic =
    import Position.*
    val points = Vector(
      (Goalkeeper, 3, 50), (FullBack, 21, 13), (CentreBack, 18, 36), (CentreBack, 18, 64),
      (FullBack, 21, 87), (DefensiveMidfield, 29, 50), (CentralMidfield, 36, 35),
      (CentralMidfield, 36, 65), (Winger, 43, 12), (Winger, 43, 88), (Striker, 49, 50))
    val formation = Formation(points.zipWithIndex.map { case ((position, x, y), i) =>
      FormationSlot(s"s$i", position, PitchPoint(x, y))
    })
    Tactic(TacticId(s"opening-${team.value}"), 1, formation, TeamInstructions.default)

  def validate(tactic: Tactic, previous: Option[Tactic]): Either[CareerError, Unit] =
    val slots = tactic.formation.slots
    val ids = slots.map(_.id)
    val points = slots.map(_.point)
    val instructions = tactic.instructions
    for
      _ <- requireThat(tactic.id.value.trim.nonEmpty && tactic.version > 0 && tactic.version == previous.fold(1)(_.version + 1), "Tactic version must be the next version")
      _ <- requireThat(slots.size == 11 && unique(ids) && ids.forall(_.trim.nonEmpty) && slots.count(_.position == Position.Goalkeeper) == 1, "Formation requires eleven unique slots and one goalkeeper")
      _ <- requireThat(points.forall(p => p.x >= 0 && p.x <= 100 && p.y >= 0 && p.y <= 100), "Pitch coordinates must be between 0 and 100")
      _ <- requireThat(previous.forall(_.formation.slots.map(_.id) == ids), "Keep stable slot IDs in the same order")
      _ <- requireThat(List(instructions.defenseWidth, instructions.offenseDepth).forall(v => v >= 0 && v <= 1),
        "GRF instructions must be between 0 and 1")
    yield ()
