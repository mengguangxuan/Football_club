package services.squad

import io.circe.syntax.*
import services.athlete.objects.{AthleteId, Position}
import services.athlete.objects.apiTypes.PositionSuitability
import services.matches.objects.LineupAssignment
import services.squad.objects.apiTypes.SquadDepth
import services.squad.utils.DepthRules
import services.system.SmokeData.slots
import services.tactics.objects.Formation

object DepthRulesTest:
  def main(args: Array[String]): Unit = verify()

  def verify(): Unit =
    val middle = slots(5).copy(position = Position.CentralMidfield)
    val wing = slots(6).copy(position = Position.Winger)
    val formation = Formation(Vector(middle, wing))
    val a = AthleteId("a")
    val b = AthleteId("b")
    def fit(id: AthleteId, position: Position, rating: Int) =
      PositionSuitability(id, position, Some(rating), Vector.empty, Some(rating))
    val rows = Vector(fit(a, middle.position, 95), fit(a, wing.position, 75), fit(b, middle.position, 65))
    val result = DepthRules.assign(formation, rows, Vector.empty)
    assert(result.covered == 2 && result.vacancies.isEmpty)
    assert(result.slots.map(_.assigned) == Vector(Some(b), Some(a)))
    assert(result.slots == DepthRules.assign(formation, rows.reverse, Vector.empty).slots)
    assert(result.asJson.as[SquadDepth].contains(result))
    val fixed = DepthRules.assign(formation, rows, Vector(LineupAssignment(middle.id, a)))
    assert(fixed.covered == 1 && fixed.vacancies == Vector(wing.id))
    assert(fixed.slots.head.assigned.contains(a) && fixed.slots.last.assigned.isEmpty)
    val same = Formation(Vector(middle, wing.copy(position = middle.position)))
    val one = DepthRules.assign(same, rows.take(2), Vector.empty)
    assert(one.covered == 1 && one.slots.forall(_.candidates == Vector(a)))
    val optimum = DepthRules.assign(formation, rows :+ fit(b, wing.position, 100), Vector.empty)
    assert(optimum.slots.map(_.assigned) == Vector(Some(a), Some(b)))
    assert(DepthRules.assign(formation, Vector.empty, Vector.empty).covered == 0)
