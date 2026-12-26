package services.squad

import io.circe.syntax.*
import services.athlete.objects.AthleteId
import services.squad.objects.{SquadMembership, TeamId}
import services.squad.utils.SquadNumbers
import services.system.SmokeData.start

object SquadNumbersTest:
  def main(args: Array[String]): Unit =
    val united = TeamId("man-utd")
    def player(id: Int) = SquadMembership(AthleteId(s"api-football-$id"), united, start, None)
    val expected = Map(1485 -> 8, 1165 -> 10, 19220 -> 7, 383770 -> 38, 284382 -> 45, 402330 -> 56)
    val starting = expected.keys.map(player).toVector
    val shirts = SquadNumbers.current(united, starting)
    assert(shirts == SquadNumbers.current(united, starting.reverse))
    expected.foreach { (id, number) =>
      assert(shirts.exists(s => s.athleteId == player(id).athleteId && s.number == number && !s.assigned))
    }
    val signing = player(123456789)
    val number = SquadNumbers.incoming(united, signing.athleteId, Some(8), shirts)
    assert(number.nonEmpty && !number.contains(8))
    assert(SquadNumbers.incoming(united, signing.athleteId, Some(21), shirts).contains(21))
    val after = SquadNumbers.current(united, starting :+ signing.copy(assignedNumber = number))
    assert(after.map(_.number).distinct.size == after.size && after.size == shirts.size + 1)
    assert(after.exists(s => s.athleteId == signing.athleteId && number.contains(s.number) && s.assigned))
    assert(signing.asJson.mapObject(_.remove("assignedNumber")).as[SquadMembership] == Right(signing))
    assert(!SquadNumbers.current(TeamId("arsenal"), Vector(player(1485).copy(teamId = TeamId("arsenal"))))
      .exists(s => s.number == 8 && !s.assigned))
    println("Club shirt numbers, transfers and existing registrations passed")
