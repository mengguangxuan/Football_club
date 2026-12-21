package services.matches

import io.circe.parser.decode
import io.circe.syntax.*
import scala.util.Try
import services.matches.objects.*
import services.matches.utils.ManagerProtocol.*
import services.matches.utils.LineupRules
import services.system.SmokeData.*

object ManagerProtocolTest:
  def main(args: Array[String]): Unit =
    val plan = MatchPlan(home, None, MatchClock(0, 0), tactic, a.lineup.copy(starters = a.lineup.starters.reverse))
    assert(roster(plan) == homeRoster.map(_.id))
    assert(LineupRules.managerFormation(plan).isRight)
    assert(LineupRules.managerFormation(plan.copy(lineup = a.lineup.copy(starters = a.lineup.starters.tail))).isLeft)
    val player = Player(fixture, home, substitute, false, 1234, LineupStatus.Dismissed,
      Some(10001), Some(11235), Some(0.8), Some(2))
    assert(player.playedSeconds == 1 && player.asJson.as[Player].contains(player))
    val legacy = player.asJson.mapObject(_.remove("playedMs").remove("enteredMs").remove("leftMs")
      .remove("fitness").remove("cards")).as[Player]
    assert(legacy.exists(p => p.playedMs == 1000 && p.enteredMs.isEmpty && p.fitness.isEmpty))
    val zero = player.copy(playedMs = 0, leftMs = player.enteredMs)
    assert(zero.asJson.as[Player].exists(p => p.enteredMs.isDefined && p.playedMs == 0))
    val before = ManagerProgress.initial
    assert(decode[ManagerProgress](before.asJson.noSpaces).contains(before))
    assert(decode[ManagerPhase]("\"extra\"").isLeft)
    val team = Side((0 to 10).toVector, 0, 0, 0, 0, Vector.empty)
    val half = Status(ManagerPhase.HalfTime, "HalfTime", 1, 2700000, 123, Vector(0, 0), Vector(0, 0), Vector(team, team))
    val event: Event = ("HalfTime", -1, -1, -1, 2700000, 123, 0)
    validate(half, before, Vector(event), 5400000)
    assert(Try(validate(half, before, Vector.empty, 5400000)).isFailure)
    assert(Try(validate(half.copy(windowId = 0), before, Vector(event), 5400000)).isFailure)
    assert(Try(validate(half, before, Vector(event), 1000)).isFailure)
    assert(Try(validate(half, before.copy(nextEvent = 1), Vector(event), 5400000)).isFailure)
    assert(Try(validate(half.copy(phase = ManagerPhase.FullTime), before, Vector(event), 5400000)).isFailure)
    println("Manager protocol checks passed")
