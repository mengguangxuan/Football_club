package services.matches

import io.circe.parser.decode
import io.circe.syntax.*
import scala.util.Try
import services.matches.objects.*
import services.matches.utils.grf.protocol.{GrfEvent as Event, EventKind}
import services.matches.utils.grf.protocol.GrfRequest.protocolVersion
import services.matches.utils.grf.protocol.GrfResponse.*
import services.matches.utils.grf.GrfRequestBuilder.{change, roster}
import services.matches.utils.grf.GrfStateValidator.*
import services.matches.utils.grf.GrfPlaybackMapper.playback
import services.matches.utils.grf.{GrfReportMapper, GrfMovementMapper}
import services.matches.utils.LineupRules
import services.matches.objects.apiTypes.{BallMovement, BallSample, Defense, Discipline, PassAttempt, PassLink, PassOutcome, Passing, Shooting, Turnover, TurnoverCause}
import services.system.SmokeData.*

object ManagerProtocolTest:
  def main(args: Array[String]): Unit =
    val plan = MatchPlan(home, None, tactic, a.lineup.copy(starters = a.lineup.starters.reverse))
    assert(LineupRules.registration(Vector(plan, plan.copy(teamId = away))).isLeft)
    assert(LineupRules.registration(Vector(plan)).contains(homeRoster.map(_.id).toSet))
    assert(roster(plan) == homeRoster.map(_.id))
    assert(LineupRules.managerFormation(plan).isRight)
    assert(LineupRules.managerFormation(plan.copy(lineup = a.lineup.copy(starters = a.lineup.starters.tail))).isLeft)
    val player = PlayerState(substitute, LineupStatus.Dismissed, Some(10001), Some(11235), 0.8, 2)
    assert(player.durationAt(12000).contains(1234) && player.asJson.as[PlayerState].contains(player))
    assert(player.asJson.asObject.get.keys.toSet == Set("athleteId", "status", "enteredMs", "leftMs", "fitness", "cards"))
    val zero = player.copy(leftMs = player.enteredMs)
    assert(zero.durationAt(12000).contains(0))
    assert(player.copy(leftMs = Some(1)).asJson.as[PlayerState].isLeft)
    assert(player.copy(status = LineupStatus.Substitute).asJson.as[PlayerState].isLeft)
    val changed = plan.copy(tactic = tactic.copy(version = 2, instructions = TeamInstructions(.85, .34)))
    assert(change(0, roster(plan), plan, plan.copy(lineup = a.lineup)).isEmpty)
    val delta = change(0, roster(plan), plan, changed).get.asJson.hcursor
    assert(delta.get[TeamInstructions]("tactics").contains(changed.tactic.instructions))
    assert(!delta.downField("formation").succeeded)
    val swapped = plan.copy(lineup = a.lineup.copy(starters = a.lineup.starters.updated(10, LineupAssignment("s10", substitute))))
    val onlyPlayers = change(0, roster(plan), plan, swapped).get.asJson.hcursor
    assert(onlyPlayers.keys.get.toSet == Set("side", "slots"))
    assert(onlyPlayers.get[Vector[Int]]("slots").exists(_.last == 11))
    val slots = tactic.formation.slots
    val moved = changed.copy(tactic = changed.tactic.copy(formation = Formation(slots.updated(1, slots(1).copy(point = PitchPoint(21, 33))))))
    assert(change(0, roster(plan), plan, moved).get.asJson.hcursor.keys.get.toSet == Set("side", "slots", "formation", "tactics"))
    assert(Try(verifyInstructions(TeamInstructions.default, changed.tactic.instructions)).isFailure)
    val fixtureData = Match(fixture, season, home, away, kickoff, MatchState.Scheduled)
    val before = LineupRules.start(fixtureData, Vector(plan), homeRoster).state.asInstanceOf[MatchState.Playing].detail
    val starters = plan.lineup.starters.map(p =>
      PlayerState(p.athleteId, LineupStatus.OnField(p.slotId), Some(0), None, 0.9, 0))
    val unused = PlayerState(substitute, LineupStatus.Substitute, None, None, 1, 0)
    val playing = before.copy(clock = MatchClock(12000, 0), phase = ManagerPhase.FirstHalf, playerStates = starters :+ unused)
    val observed = playing.copy(playerStates = starters.updated(0,
      starters.head.copy(status = LineupStatus.Withdrawn, leftMs = player.enteredMs)) :+ player)
    assert(observed.substitutions(home) == 1 && observed.substitutions(away) == 0)
    assert(!observed.asJson.asObject.get.keys.exists(_.startsWith("substitutions")))
    assert(observed.dismissed == Set(substitute) && observed.appearances.size == 12)
    assert(decode[DetailedMatch](observed.asJson.noSpaces).contains(observed))
    assert(playing.copy(playerStates = starters).asJson.as[DetailedMatch].isLeft)
    assert(playing.copy(playerStates = starters :+ starters.head).asJson.as[DetailedMatch].isLeft)
    assert(observed.copy(clock = MatchClock(11000, 0)).asJson.as[DetailedMatch].isLeft)
    assert(!plan.asJson.asObject.get.contains("effectiveAt"))
    for legacy <- List("plans", "players") do
      assert(before.asJson.mapObject(_.add(legacy, Vector(plan).asJson)).as[DetailedMatch].isLeft)
    val registered = homeRoster.map(_.id).toSet
    val rosterAt = services.squad.objects.apiTypes.SquadAt(None, registered, registered)
    val reordered = LineupRules.change(fixtureData, playing, plan, tactic, a.lineup, rosterAt).toOption.get
    assert(reordered.state == MatchState.Playing(playing))
    val ten = a.lineup.copy(starters = a.lineup.starters.dropRight(1))
    val red = playing.copy(playerStates = playing.playerStates.map(p =>
      if p.athleteId == homeRoster(10).id then p.copy(status = LineupStatus.Dismissed, leftMs = Some(100)) else p))
    val reducedPlan = plan.copy(lineup = ten)
    assert(LineupRules.change(fixtureData, red, plan, tactic, ten, rosterAt).isRight)
    val confirmed = red.copy(events = Vector(Timed(MatchClock(100, 1), reducedPlan)))
    assert(confirmed.currentPlan(home).contains(reducedPlan) && confirmed.currentPlan(away).isEmpty)
    assert(LineupRules.change(fixtureData, confirmed, reducedPlan, revised, ten, rosterAt).isRight)
    val refill = ten.copy(starters = ten.starters :+ LineupAssignment("s10", substitute), substitutes = Vector.empty)
    assert(LineupRules.change(fixtureData, confirmed, reducedPlan, revised, refill, rosterAt).isLeft)
    val finalDetail = playing.copy(phase = ManagerPhase.FullTime, clock = MatchClock(5400000, 0),
      playerStates = starters.map(_.copy(leftMs = Some(5400000))) :+ unused)
    val invalid: MatchState = MatchState.Finished(MatchResult(1, 0), Some(finalDetail))
    assert(invalid.asJson.as[MatchState].isLeft)
    assert(decode[ManagerPhase]("\"extra\"").isLeft)
    val team = Side((0 to 10).toVector, 0, 0, 0, 0, Vector.empty, TeamInstructions.default)
    val half = Status(ManagerPhase.HalfTime, Reason.HalfTime, 1, 2700000, 123, Vector(0, 0), Vector(0, 0), Vector(team, team), protocolVersion, 1)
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
    val defense = Defense(1, 2, 3, 4, 5, 6)
    assert(defense.asJson.as[Defense].contains(defense))
    assert(defense.copy(tackles = 5).asJson.as[Defense].isLeft)
    assert(defense.copy(interceptions = -1).asJson.as[Defense].isLeft)
    assert(Defense.sum(Vector(defense, defense)).duels == 30)
    val shooting = Shooting(2, 1, 1, 1, 2, 1, 1, 0)
    assert(shooting.asJson.as[Shooting].contains(shooting))
    assert(shooting.copy(held = -1).asJson.as[Shooting].isLeft)
    assert(shooting.copy(woodwork = 6).asJson.as[Shooting].isLeft)
    assert(Shooting.sum(Vector(shooting, shooting)).attempts == 10)
    val passing = Passing(12, 9, 5, 3, 1, 2, 1, 4, 3, 2, 1)
    assert(passing.asJson.as[Passing].contains(passing))
    assert(passing.copy(progressive = 5).asJson.as[Passing].isLeft)
    val start = BallSample(-10, 5, 180, 1)
    val end = BallSample(12, 5, 1800, 10)
    import services.matches.objects.apiTypes.{PassContext, PassGroup, PlayerSpatialStats, RunningStats}
    val run = RunningStats(0.7, 0, 0, 0, 100, Some(7), 1, 1, 0, 0)
    val space = PlayerSpatialStats(11, 11 +: Vector.fill(59)(0), Some(0), Some(2), Some(0.2), 0.6, 0, run)
    assert(space.asJson.as[PlayerSpatialStats].contains(space))
    assert(space.copy(samples = 10).asJson.as[PlayerSpatialStats].isLeft)
    assert(space.copy(carryMeters = 5).asJson.as[PlayerSpatialStats].isLeft)
    assert(run.copy(peakMps = Some(16)).asJson.as[RunningStats].isLeft)
    val successful = PassAttempt(1, Some(11), PassOutcome.Completed, start, Some(end), true)
    val emptyGroup = PassGroup(0, 0, 0)
    val onePass = PassGroup(1, 1, 0)
    val groups = PassContext(emptyGroup, onePass, emptyGroup, onePass)
    services.matches.utils.grf.GrfSpatialValidator.verifyPasses(0, Vector(successful), groups)
    assert(Try(services.matches.utils.grf.GrfSpatialValidator.verifyPasses(0, Vector(successful),
      groups.copy(nearby = emptyGroup))).isFailure)
    val failed = PassAttempt[Int](11, None, PassOutcome.OpponentControl, end, Some(end), false)
    val movement = BallMovement(Vector(successful, failed), Vector(PassLink(1, 11, 1)),
      Vector(Turnover(11, 3, TurnoverCause.Interception, end, end, false)))
    assert(movement.asJson.as[BallMovement[Int]].contains(movement))
    GrfMovementMapper.verifyNetwork(movement)
    assert(Try(GrfMovementMapper.verifyNetwork(movement.copy(network = Vector(PassLink(1, 11, 2))))).isFailure)
    assert(Try(GrfMovementMapper.verifyNetwork(movement.copy(turnovers = Vector.empty))).isFailure)
    assert(Try(GrfMovementMapper.verifyNetwork(movement.copy(passes = Vector(successful.copy(finish = None))))).isFailure)
    assert(start.copy(physicsTick = -1).asJson.as[BallSample].isLeft)
    assert(passing.copy(attempts = 8).asJson.as[Passing].isLeft)
    assert(passing.copy(assists = 3).asJson.as[Passing].isLeft)
    val corner = goal.copy(kind = EventKind.CornerAwarded)
    validateEvents(Vector(corner), half, 0, 0, 0)
    assert(Try(validateEvents(Vector(corner.copy(actor = 0)), half, 0, 0, 0)).isFailure)
    assert(Try(validateEvents(Vector(goal.copy(kind = EventKind.Offside)), half, 0, 0, 0)).isFailure)
    val yellow = goal.copy(kind = EventKind.Yellow, actor = 0)
    val twoYellows = Vector(yellow, yellow.copy(sequence = 1))
    GrfReportMapper.verifyDiscipline(Discipline(0, 2, 0, 1, 0), twoYellows, 1)
    GrfReportMapper.verifyDiscipline(Discipline(0, 0, 1, 1, 0), Vector(yellow.copy(kind = EventKind.Red)), 1)
    assert(Try(GrfReportMapper.verifyDiscipline(Discipline(0, 2, 1, 1, 0), twoYellows, 1)).isFailure)
    assert(Try(GrfReportMapper.verifyDiscipline(Discipline(0, 2, 0, 1, 0), twoYellows, 0)).isFailure)
    assert(Discipline(-1, 0, 0, 0, 0).asJson.as[Discipline].isLeft)
    assert(Try(validateEvents(Vector(goal.copy(side = 2)), half, 0, 0, 0)).isFailure)
    assert(Try(validateEvents(Vector(goal.copy(kind = EventKind.Foul)), half, 0, 0, 0)).isFailure)
    assert(Try(validateEvents(Vector(goal, goal.copy(sequence = 1, ms = 99)), half, 0, 0, 0)).isFailure)
    assert(Try(validateEvents(Vector(goal, goal.copy(sequence = 1, tick = 1)), half, 0, 0, 0)).isFailure)
    validate(half, before, Vector(event), 5400000, 0, 0)
    assert((1 to 6).flatMap(restartKind) == RestartKind.values.toVector)
    assert(restartKind(0).isEmpty && restartKind(-1).isEmpty)
    assert(Try(validate(half.copy(restart = 7), before, Vector(event), 5400000, 0, 0)).isFailure)
    assert(Try(validate(half.copy(restart = -1), before, Vector(event), 5400000, 0, 0)).isFailure)
    assert(Try(validate(half.copy(protocol = 8), before, Vector(event), 5400000, 0, 0)).isFailure)
    assert(Try(validate(half, before, Vector.empty, 5400000, 0, 0)).isFailure)
    assert(Try(validate(half.copy(windowId = 0), before, Vector(event), 5400000, 0, 0)).isFailure)
    assert(Try(validate(half, before, Vector(event), 1000, 0, 0)).isFailure)
    assert(Try(validate(half, before, Vector(event), 5400000, 0, 1)).isFailure)
    assert(Try(validate(half.copy(phase = ManagerPhase.FullTime), before, Vector(event), 5400000, 0, 0)).isFailure)
    println("Manager protocol checks passed")
