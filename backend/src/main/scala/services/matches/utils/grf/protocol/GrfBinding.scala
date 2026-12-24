package services.matches.utils.grf.protocol

import cats.data.NonEmptyVector
import services.athlete.objects.{AthleteAttributes, AthleteId}
import services.tactics.objects.*
import services.matches.utils.grf.protocol.GrfDirective.*

private[matches] final class GrfBinding(formation: Formation, roster: Vector[AthleteId],
    frozen: Map[AthleteId, AthleteAttributes]):
  private def positions(test: FormationSlot => Boolean): Vector[SlotIndex] =
    formation.slots.zipWithIndex.collect { case (s, i) if test(s) => SlotIndex.at(i) }

  private def players(test: AthleteId => Boolean): Vector[SquadIndex] =
    roster.zipWithIndex.collect { case (id, i) if test(id) => SquadIndex.at(i) }

  def selector(target: Target): Selector = target match
    case Target.Everyone => Selector.Everyone
    case Target.Players(ids) => Selector.Players(players(ids.toSortedSet.contains))
    case Target.Positions(kinds) => Selector.Positions(positions(s => kinds.toSortedSet.contains(s.position)))
    case Target.FormationPositions(ids) =>
      val indices = positions(s => ids.toSortedSet.contains(s.id))
      require(indices.size == ids.toSortedSet.size, "Unknown GRF formation position")
      Selector.FormationPositions(NonEmptyVector.fromVectorUnsafe(indices))

  private def carrier(filter: CarrierFilter): Carrier =
    val qualified = Option.when(filter.minimums.nonEmpty) {
      players(id => filter.minimums.forall((attr, minimum) => attr.read(frozen(id)) >= minimum.value))
    }
    Carrier(selector(filter.who), qualified)

  def instruction(input: Instruction): Decision = input match
    case Instruction.WithBall(a, phase) => Decision.WithBall(a, phase)
    case Instruction.Defend(a, w) => Decision.Defend(a, w)
    case Instruction.Support(a, w) => Decision.Support(a, w.phase, w.self, w.carrier.map(carrier))
