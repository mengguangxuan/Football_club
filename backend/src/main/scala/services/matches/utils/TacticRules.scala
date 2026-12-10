package services.matches.utils

import services.career.objects.{CareerError, CareerState}
import services.career.objects.CareerError.InvalidInput
import services.matches.objects.Tactic
import services.squad.objects.Position

private[matches] object TacticRules:
  private[matches] def requireThat(ok: Boolean, message: => String): Either[CareerError, Unit] =
    Either.cond(ok, (), InvalidInput(message))

  private def unique[A](values: Vector[A]): Boolean = values.distinct.size == values.size

  private[matches] def saveTactic(state: CareerState, tactic: Tactic): Either[CareerError, CareerState] =
    val slots = tactic.formation.slots
    val ids = slots.map(_.id)
    val points = slots.flatMap(slot => Vector(slot.inPossession, slot.outOfPossession))
    val previous = state.tactics.filter(_.id == tactic.id).map(_.version).maxOption.getOrElse(0)
    for
      _ <- requireThat(tactic.id.value.trim.nonEmpty && tactic.version == previous + 1, "Tactic version must be the next version")
      _ <- requireThat(slots.size == 11 && unique(ids) && ids.forall(_.trim.nonEmpty) && slots.count(_.position == Position.Goalkeeper) == 1, "Formation requires eleven unique slots and one goalkeeper")
      _ <- requireThat(points.forall(p => p.x >= 0 && p.x <= 100 && p.y >= 0 && p.y <= 100), "Pitch coordinates must be between 0 and 100")
      _ <- requireThat(unique(tactic.positions.map(_.slotId)) && tactic.positions.forall(p => ids.contains(p.slotId)), "Invalid position instruction")
    yield state.copy(tactics = state.tactics :+ tactic)
