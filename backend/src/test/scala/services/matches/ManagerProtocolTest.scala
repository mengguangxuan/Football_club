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
    assert(LineupRules.registration(Vector(plan, plan.copy(teamId = away))).isLeft)
    assert(LineupRules.registration(Vector(plan)).contains(homeRoster.map(_.id).toSet))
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
    val changed = plan.copy(tactic = tactic.copy(version = 2, instructions = TeamInstructions(.85, .34)))
    assert(change(0, roster(plan), plan, plan.copy(lineup = a.lineup)).isEmpty)
    val delta = change(0, roster(plan), plan, changed).get.hcursor
    assert(delta.get[TeamInstructions]("tactics").contains(changed.tactic.instructions))
    assert(!delta.downField("formation").succeeded)
    val swapped = plan.copy(lineup = a.lineup.copy(starters = a.lineup.starters.updated(10, LineupAssignment("s10", substitute))))
    val onlyPlayers = change(0, roster(plan), plan, swapped).get.hcursor
    assert(onlyPlayers.keys.get.toSet == Set("side", "slots"))
    assert(onlyPlayers.get[Vector[Int]]("slots").exists(_.last == 11))
    val slots = tactic.formation.slots
    val moved = changed.copy(tactic = changed.tactic.copy(formation = Formation(slots.updated(1, slots(1).copy(point = PitchPoint(21, 33))))))
    assert(change(0, roster(plan), plan, moved).get.hcursor.keys.get.toSet == Set("side", "slots", "formation", "tactics"))
    assert(Try(verifyInstructions(TeamInstructions.default, changed.tactic.instructions)).isFailure)
    val before = ManagerProgress.initial
    assert(decode[ManagerProgress](before.asJson.noSpaces).contains(before))
    assert(decode[ManagerPhase]("\"extra\"").isLeft)
    val team = Side((0 to 10).toVector, 0, 0, 0, 0, Vector.empty, TeamInstructions.default)
    val half = Status(ManagerPhase.HalfTime, "HalfTime", 1, 2700000, 123, Vector(0, 0), Vector(0, 0), Vector(team, team), protocolVersion, 1)
    val event: Event = ("HalfTime", -1, -1, -1, 2700000, 123, 0)
    validate(half, before, Vector(event), 5400000)
    assert((1 to 6).flatMap(restartKind) == RestartKind.values.toVector)
    assert(restartKind(0).isEmpty && restartKind(-1).isEmpty)
    assert(Try(validate(half.copy(restart = 7), before, Vector(event), 5400000)).isFailure)
    assert(Try(validate(half.copy(restart = -1), before, Vector(event), 5400000)).isFailure)
    assert(Try(validate(half.copy(protocol = 1), before, Vector(event), 5400000)).isFailure)
    assert(Try(validate(half, before, Vector.empty, 5400000)).isFailure)
    assert(Try(validate(half.copy(windowId = 0), before, Vector(event), 5400000)).isFailure)
    assert(Try(validate(half, before, Vector(event), 1000)).isFailure)
    assert(Try(validate(half, before.copy(nextEvent = 1), Vector(event), 5400000)).isFailure)
    assert(Try(validate(half.copy(phase = ManagerPhase.FullTime), before, Vector(event), 5400000)).isFailure)
    println("Manager protocol checks passed")
