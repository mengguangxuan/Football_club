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
    val plan = MatchPlan(home, None, tactic, a.lineup.copy(starters = a.lineup.starters.reverse))
    assert(LineupRules.registration(Vector(plan, plan.copy(teamId = away))).isLeft)
    assert(LineupRules.registration(Vector(plan)).contains(homeRoster.map(_.id).toSet))
    assert(roster(plan) == homeRoster.map(_.id))
    assert(LineupRules.managerFormation(plan).isRight)
    assert(LineupRules.managerFormation(plan.copy(lineup = a.lineup.copy(starters = a.lineup.starters.tail))).isLeft)
    val player = Player(fixture, home, substitute, false, 1234, LineupStatus.Dismissed,
      Some(10001), Some(11235), Some(0.8), Some(2))
    assert(player.playedSeconds == 1 && player.asJson.as[Player].contains(player))
    assert(!player.asJson.asObject.get.contains("playedSeconds"))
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
    val before = DetailedMatch(MatchClock(0, 0), ManagerPhase.PreMatch, MatchResult(0, 0), Vector(plan),
      homeRoster, Vector(player, zero.copy(athleteId = homeRoster.head.id, status = LineupStatus.Withdrawn)), Vector.empty)
    assert(before.substitutions(home) == 2 && before.substitutions(away) == 0)
    assert(!before.asJson.asObject.get.keys.exists(_.startsWith("substitutions")))
    assert(before.dismissed == Set(substitute) && before.appearances.size == 2)
    assert(decode[DetailedMatch](before.asJson.noSpaces).contains(before))
    assert(!plan.asJson.asObject.get.contains("effectiveAt"))
    assert(before.asJson.mapObject(_.add("plans", Vector(plan).asJson)).as[DetailedMatch].isLeft)
    val fixtureData = Match(fixture, season, home, away, kickoff, MatchState.Scheduled)
    val opening = LineupRules.start(fixtureData, Vector(plan), homeRoster).state.asInstanceOf[MatchState.Playing].detail
    val playing = opening.copy(phase = ManagerPhase.FirstHalf)
    val registered = homeRoster.map(_.id).toSet
    val rosterAt = services.squad.objects.apiTypes.SquadAt(None, registered, registered)
    val reordered = LineupRules.change(fixtureData, playing, plan, tactic, a.lineup, rosterAt).toOption.get
    assert(reordered.state == MatchState.Playing(playing))
    val ten = a.lineup.copy(starters = a.lineup.starters.dropRight(1))
    val red = playing.copy(players = playing.players.map(p =>
      if p.athleteId == homeRoster(10).id then p.copy(status = LineupStatus.Dismissed) else p))
    val reducedPlan = plan.copy(lineup = ten)
    assert(LineupRules.change(fixtureData, red, plan, tactic, ten, rosterAt).isRight)
    val confirmed = red.copy(events = Vector(Timed(MatchClock(100, 1), reducedPlan)))
    assert(confirmed.currentPlan(home).contains(reducedPlan) && confirmed.currentPlan(away).isEmpty)
    assert(LineupRules.change(fixtureData, confirmed, reducedPlan, revised, ten, rosterAt).isRight)
    val refill = ten.copy(starters = ten.starters :+ LineupAssignment("s10", substitute), substitutes = Vector.empty)
    assert(LineupRules.change(fixtureData, confirmed, reducedPlan, revised, refill, rosterAt).isLeft)
    val finalDetail = before.copy(phase = ManagerPhase.FullTime)
    val invalid: MatchState = MatchState.Finished(MatchResult(1, 0), Some(finalDetail))
    assert(invalid.asJson.as[MatchState].isLeft)
    assert(decode[ManagerPhase]("\"extra\"").isLeft)
    val team = Side((0 to 10).toVector, 0, 0, 0, 0, Vector.empty, TeamInstructions.default)
    val half = Status(ManagerPhase.HalfTime, "HalfTime", 1, 2700000, 123, Vector(0, 0), Vector(0, 0), Vector(team, team), protocolVersion, 1)
    val sample = Sample(1000, 1, Vector(-1, .42, .5), Vector(Vector(PositionSample(0, 0, 0)), Vector.empty))
    val squads = Vector(Vector(substitute), Vector.empty)
    val frames = playback(Vector(sample), squads, 0, 0, half)
    assert(frames.head.ball == PitchPoint(0, 100) && frames.head.ballHeight.contains(.5))
    assert(frames.head.players == Vector(PlayerPosition(substitute, PitchPoint(50, 50))))
    assert(Try(playback(Vector(sample), squads, 1001, 0, half)).isFailure)
    assert(Try(playback(Vector(sample), squads, 0, 2, half)).isFailure)
    assert(Try(playback(Vector(sample), squads.reverse, 0, 0, half)).isFailure)
    assert(decode[Event]("""["Unknown",-1,-1,-1,2700000,123,0]""").isLeft)
    val event = Event(EventKind.HalfTime, -1, -1, -1, 2700000, 123, 0)
    assert(decode[Event]("""["HalfTime",-1,-1,-1,2700000,123,0]""").contains(event))
    val goal = Event(EventKind.Goal, 0, -1, -1, 100, 2, 0)
    validateEvents(Vector(goal), half, 0, 0, 0)
    assert(Try(validateEvents(Vector(goal.copy(side = 2)), half, 0, 0, 0)).isFailure)
    assert(Try(validateEvents(Vector(goal.copy(kind = EventKind.Foul)), half, 0, 0, 0)).isFailure)
    assert(Try(validateEvents(Vector(goal, goal.copy(sequence = 1, ms = 99)), half, 0, 0, 0)).isFailure)
    assert(Try(validateEvents(Vector(goal, goal.copy(sequence = 1, tick = 1)), half, 0, 0, 0)).isFailure)
    validate(half, before, Vector(event), 5400000, 0, 0)
    assert((1 to 6).flatMap(restartKind) == RestartKind.values.toVector)
    assert(restartKind(0).isEmpty && restartKind(-1).isEmpty)
    assert(Try(validate(half.copy(restart = 7), before, Vector(event), 5400000, 0, 0)).isFailure)
    assert(Try(validate(half.copy(restart = -1), before, Vector(event), 5400000, 0, 0)).isFailure)
    assert(Try(validate(half.copy(protocol = 1), before, Vector(event), 5400000, 0, 0)).isFailure)
    assert(Try(validate(half, before, Vector.empty, 5400000, 0, 0)).isFailure)
    assert(Try(validate(half.copy(windowId = 0), before, Vector(event), 5400000, 0, 0)).isFailure)
    assert(Try(validate(half, before, Vector(event), 1000, 0, 0)).isFailure)
    assert(Try(validate(half, before, Vector(event), 5400000, 0, 1)).isFailure)
    assert(Try(validate(half.copy(phase = ManagerPhase.FullTime), before, Vector(event), 5400000, 0, 0)).isFailure)
    println("Manager protocol checks passed")
