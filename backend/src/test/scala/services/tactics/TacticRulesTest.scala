package services.tactics

import io.circe.Json
import io.circe.parser.decode
import io.circe.syntax.*
import services.tactics.objects.*
import services.tactics.utils.TacticRules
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
      for bad <- List(Json.Null, Json.True, Json.fromString("0.4"), Json.fromInt(-1), Json.fromInt(2)) do
        assert(inputs.mapObject(_.add(key, bad)).as[TeamInstructions].isLeft)
    assert(TacticRules.validate(first.copy(instructions = first.instructions.copy(dribbleCenterMagnet = Double.NaN)), None).isLeft)
    assert(first.asJson.as[Tactic] == Right(first))
    assert(first.asJson.mapObject(_.add("positions", Json.arr())).as[Tactic].isLeft)
    assert(slots.head.asJson.mapObject(_.add("outOfPossession", Json.obj())).as[FormationSlot].isLeft)
    assert(TacticRules.validate(first, None).isRight)
    val rule = Rule(Target.Everyone, Instruction.WithBall(BallAction.Cross), Tendency.Often)
    val entry = CoachTactic(CoachTacticId.from("cross").toOption.get, "传中", "多传中", Vector(rule), Vector.empty)
    def accepts(entries: CoachTactic*) = TacticRules.validate(first.copy(entries = entries.toVector), None).isRight
    assert(accepts(entry) && !accepts(entry, entry) && !accepts(entry.copy(rules = Vector.empty)))
    assert(!accepts(entry.copy(rules = Vector(rule, rule.copy(tendency = Tendency.Rarely)))))
    val missing = FormationPositionId.from("missing").toOption.get
    assert(!accepts(entry.copy(rules = Vector(rule.copy(target =
      Target.FormationPositions(cats.data.NonEmptySet.of(missing)))))))
    assert(TacticRules.validate(first, Some(first)).isLeft)
    val next = first.copy(version = 2, instructions = TeamInstructions(0, 1))
    assert(next.asJson.as[Tactic] == Right(next))
    assert(TacticRules.validate(next, Some(first)).isRight)
    assert(TacticRules.validate(next.copy(formation = Formation(slots.reverse)), Some(first)).isLeft)
    for bad <- List(slots.tail, slots.updated(1, slots.head), slots.updated(1, slots(1).copy(position = Position.Goalkeeper)),
        slots.updated(0, slots.head.copy(point = FormationPoint(-1, 20)))) do
      assert(TacticRules.validate(first.copy(formation = Formation(bad)), None).isLeft)
    for value <- List(-0.1, 1.1, Double.NaN, Double.PositiveInfinity) do
      val invalid = first.copy(instructions = TeamInstructions(value, .4))
      assert(TacticRules.validate(invalid, None).isLeft && invalid.asJson.as[Tactic].isLeft)
    for json <- List("{}", """{"defenseWidth":"0.7","offenseDepth":0.34}""", """{"defenseWidth":0.5}""", """{"defenseWidth":0,"offenseDepth":1,"width":"Wide"}""",
        """{"buildUp":"Wide","defence":"HighPress","transition":"Counter"}""") do
      assert(decode[TeamInstructions](json).isLeft)
