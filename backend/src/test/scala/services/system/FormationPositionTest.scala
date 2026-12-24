package services.system

import cats.data.NonEmptySet
import io.circe.parser.decode
import io.circe.syntax.*
import scala.compiletime.testing.typeChecks
import services.matches.objects.{LineupAssignment, LineupStatus}
import services.tactics.objects.{FormationSlot, Target}
import services.training.objects.{TacticalExercise, TrainingContent}
import SmokeData.*

object FormationPositionTest:
  def main(args: Array[String]): Unit = verify()

  def verify(): Unit =
    val slot = slots(1)
    val player = homeRoster(1).id
    val assignment = LineupAssignment(slot.id, player)
    val status: LineupStatus = LineupStatus.OnField(slot.id)
    val training: TrainingContent =
      TrainingContent.Tactical(TacticalExercise.BuildUp, tactic.id, tactic.version, Set(slot.id))
    val target: Target = Target.FormationPositions(NonEmptySet.of(slot.id))

    assert(slot.id.asJson == "s1".asJson)
    assert(slot.asJson.as[FormationSlot].contains(slot))
    assert(assignment.asJson.as[LineupAssignment].contains(assignment))
    assert(status.asJson.as[LineupStatus].contains(status))
    assert(training.asJson.as[TrainingContent].contains(training))
    assert(target.asJson.as[Target].contains(target))
    assert(decode[LineupAssignment]("""{"slotId":"  ","athleteId":"home-1"}""").isLeft)
    assert(decode[LineupStatus]("""{"OnField":{"slotId":""}}""").isLeft)
    assert(slot.asJson.mapObject(_.add("id", " ".asJson)).as[FormationSlot].isLeft)
    val invalidTraining = training.asJson.hcursor.downField("Tactical").downField("slots")
      .withFocus(_ => Vector("").asJson).top.get
    assert(invalidTraining.as[TrainingContent].isLeft)
    assert(typeChecks("LineupAssignment(slot.id, player)"))
    assert(!typeChecks("LineupAssignment(slot.id.value, player)"))
    assert(!typeChecks("LineupAssignment(player.value, player)"))
    assert(!typeChecks("LineupAssignment(player, player)"))
    assert(!typeChecks("LineupStatus.OnField(tactic.id)"))
    assert(!typeChecks("slot.copy(id = slot.position)"))
    assert(!typeChecks("TrainingContent.Tactical(TacticalExercise.BuildUp, tactic.id, 1, Set(player))"))
