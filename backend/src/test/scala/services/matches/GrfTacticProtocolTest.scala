package services.matches

import io.circe.Json
import io.circe.syntax.*
import services.athlete.objects.Position
import services.matches.utils.grf.GrfRequestBuilder
import services.matches.utils.grf.protocol.GrfResponse
import services.tactics.objects.{FormationPoint, FormationPositionId, FormationSlot, TeamInstructions}

object GrfTacticProtocolTest:
  def main(args: Array[String]): Unit = verify()

  def verify(): Unit =
    def role(position: Position, y: Double) =
      GrfRequestBuilder.role(FormationSlot(FormationPositionId.from("s").toOption.get, position, FormationPoint(20, y))).toString
    val roles = Vector("GK", "CB", "LB", "DM", "CM", "AM", "LM", "CF")
    assert(Position.values.toVector.map(role(_, 20)) == roles)
    assert(role(Position.FullBack, 50) == "RB" && role(Position.Winger, 80) == "RM")

    val inputs = TeamInstructions.default.asJson
    def side(tactics: Json) = Json.obj(
      "slots" -> Json.arr(), "used" -> 0.asJson, "shots" -> 0.asJson, "ownGoalsFor" -> 0.asJson,
      "uncreditedGoals" -> 0.asJson, "players" -> Json.arr(), "tactics" -> tactics, "lanes" -> Json.arr(), "directives" -> Json.obj()
    ).as[GrfResponse.Side]
    assert(side(inputs).exists(_.tactics == TeamInstructions.default))
    for key <- inputs.asObject.get.keys do
      assert(side(inputs.mapObject(_.remove(key))).isLeft, key)
