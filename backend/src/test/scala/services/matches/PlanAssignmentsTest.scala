package services.matches

import cats.data.NonEmptySet
import services.athlete.objects.{Attribute, Rating}
import services.matches.objects.*
import services.matches.objects.apiTypes.{TargetAssignment, TargetGap}
import services.matches.utils.PlanAssignments
import services.system.SmokeData.*
import services.tactics.objects.*

object PlanAssignmentsTest:
  def verify(): Unit =
    val individual = Target.Players(NonEmptySet.of(homeRoster(9).id))
    val slot = Target.FormationPositions(NonEmptySet.of(slots(9).id))
    val minimum = Rating.from(.9f).toOption.get
    val filter = CarrierFilter(Target.Players(NonEmptySet.of(homeRoster(6).id)), Map(Attribute.Vision -> minimum))
    val instruction = Instruction.Support(SupportAction.Run(RunKind.RunInBehind), SupportWhen(carrier = Some(filter)))
    val personal = Rule(individual, instruction, Tendency.Often)
    val item = CoachTactic(CoachTacticId.from("run").toOption.get, "前插", "打身后",
      Vector(personal, personal.copy(target = slot)), Vector.empty)
    val changed = a.lineup.starters.updated(9, LineupAssignment(slots(9).id, substitute))
    val rows = PlanAssignments.resolve(tactic.copy(entries = Vector(item)), Lineup(changed, Vector.empty),
      homeRoster, Vector.empty)
    assert(rows.head.asInstanceOf[TargetAssignment.Executor].candidates.unavailable ==
      Vector(TargetGap.Substitute(homeRoster(9).id)))
    val carrier = rows(1).asInstanceOf[TargetAssignment.Carrier]
    assert(carrier.candidates.eligible.isEmpty && carrier.shortfalls.head.attribute == Attribute.Vision)
    assert(rows(2).asInstanceOf[TargetAssignment.Executor].candidates.eligible == Vector(changed(9)))
