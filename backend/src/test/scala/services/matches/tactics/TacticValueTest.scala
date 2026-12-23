package services.matches

import cats.data.NonEmptySet
import io.circe.parser.decode
import io.circe.syntax.*
import services.athlete.objects.{AthleteId, Position, Rating}
import services.matches.objects.*

object TacticValueTest:
  def main(args: Array[String]): Unit = verify()

  def verify(): Unit =
    assert(Metres.from(0).isRight && Metres.from(105.5).isRight)
    for bad <- List(-1.0, Double.NaN, Double.PositiveInfinity) do assert(Metres.from(bad).isLeft)
    assert(Rating.from(.01f).isRight && Rating.from(1f).isRight)
    for bad <- List(0f, 1.01f, Float.NaN, Float.PositiveInfinity) do assert(Rating.from(bad).isLeft)
    assert(PlayerCount.from(0).isRight && PlayerCount.from(11).isRight)
    for bad <- List(-1, 12) do assert(PlayerCount.from(bad).isLeft)
    for bad <- List("null", "true", "\"1\"", "1.5", "-1", "12") do
      assert(decode[PlayerCount](bad).isLeft, bad)
    for bad <- List("null", "true", "\"0.5\"", "-1") do
      assert(decode[Metres](bad).isLeft && decode[Rating](bad).isLeft, bad)
    assert(decode[Rating]("0").isLeft && decode[Rating]("1.1").isLeft)
    assert(FormationPositionId.from("  ").isLeft && decode[FormationPositionId]("\"\"").isLeft)

    val place = FormationPositionId.from("s1").toOption.get
    val targets = Vector(Target.Everyone, Target.Players(NonEmptySet.of(AthleteId("s1"))),
      Target.FormationPositions(NonEmptySet.of(place)), Target.Positions(NonEmptySet.of(Position.FullBack)))
    targets.foreach(t => assert(t.asJson.as[Target].contains(t)))
    assert(decode[Target]("""{"Positions":{"kinds":["FullBack","FullBack"]}}""").contains(targets.last))
    for bad <- List("""{"Players":{"ids":[]}}""", """{"FormationPositions":{"ids":[" "]}}""",
        """{"Players":{"ids":[" "]}}""", """{"Positions":{"kinds":["unknown"]}}""",
        """{"Positions":{"kinds":[]}}""", """{"Everyone":{"ids":["s1"]}}""",
        """{"Everyone":{},"Players":{"ids":["s1"]}}""", """{"AnyOf":{}}""") do
      assert(decode[Target](bad).isLeft, bad)
