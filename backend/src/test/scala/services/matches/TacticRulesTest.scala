package services.matches

import io.circe.Json
import io.circe.parser.decode
import io.circe.syntax.*
import services.matches.objects.*
import services.matches.utils.TacticRules
import services.matches.utils.grf.GrfRequestBuilder
import services.athlete.objects.Position
import services.squad.objects.TeamId

object TacticRulesTest:
  def main(args: Array[String]): Unit = verify()

  def verify(): Unit =
    val first = TacticRules.opening(TeamId("home"))
    val slots = first.formation.slots
    assert(first.instructions == TeamInstructions(.70, .34))
    val inputs = first.instructions.asJson
    val keys = inputs.asObject.get.keys.toList
    assert(keys.size == 16 && first.instructions.values.size == keys.size)
    assert(decode[TeamInstructions]("""{"defenseWidth":0.7,"offenseDepth":0.34}""").contains(first.instructions))
    for key <- keys do
      val changed = inputs.mapObject(_.add(key, Json.fromInt(0)))
      val instructions = changed.as[TeamInstructions].toOption.get
      assert(instructions.asJson == changed && instructions.values.count(_ == 0) == 1)
      assert(TeamInstructions.acknowledgement.decodeJson(inputs.mapObject(_.remove(key))).isLeft)
      for bad <- List(Json.Null, Json.True, Json.fromString("0.4"), Json.fromInt(-1), Json.fromInt(2)) do
        assert(inputs.mapObject(_.add(key, bad)).as[TeamInstructions].isLeft)
    assert(TacticRules.validate(first.copy(instructions = first.instructions.copy(dribbleCenterMagnet = Double.NaN)), None).isLeft)
    assert(first.asJson.as[Tactic] == Right(first))
    assert(first.asJson.mapObject(_.add("positions", Json.arr())).as[Tactic].isLeft)
    assert(slots.head.asJson.mapObject(_.add("outOfPossession", Json.obj())).as[FormationSlot].isLeft)
    assert(TacticRules.validate(first, None).isRight)
    assert(TacticRules.validate(first, Some(first)).isLeft)
    val next = first.copy(version = 2, instructions = TeamInstructions(0, 1))
    assert(next.asJson.as[Tactic] == Right(next))
    assert(TacticRules.validate(next, Some(first)).isRight)
    assert(TacticRules.validate(next.copy(formation = Formation(slots.reverse)), Some(first)).isLeft)
    for bad <- List(slots.tail, slots.updated(1, slots.head), slots.updated(1, slots(1).copy(position = Position.Goalkeeper)),
        slots.updated(0, slots.head.copy(point = PitchPoint(-1, 20)))) do
      assert(TacticRules.validate(first.copy(formation = Formation(bad)), None).isLeft)
    for value <- List(-0.1, 1.1, Double.NaN, Double.PositiveInfinity) do
      val invalid = first.copy(instructions = TeamInstructions(value, .4))
      assert(TacticRules.validate(invalid, None).isLeft && invalid.asJson.as[Tactic].isLeft)
    for json <- List("{}", """{"defenseWidth":"0.7","offenseDepth":0.34}""", """{"defenseWidth":0.5}""", """{"defenseWidth":0,"offenseDepth":1,"width":"Wide"}""",
        """{"buildUp":"Wide","defence":"HighPress","transition":"Counter"}""") do
      assert(decode[TeamInstructions](json).isLeft)
    assert(slots.map(GrfRequestBuilder.role(_).toString) == Vector("GK","LB","CB","CB","RB","DM","CM","CM","LM","RM","CF"))
    assert(GrfRequestBuilder.role(slots(1).copy(point = PitchPoint(20, 50))).toString == "RB")
