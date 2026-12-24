package services.matches

import services.tactics.objects.{Formation, FormationPoint, TeamInstructions}
import io.circe.parser.{decode, parse}
import io.circe.syntax.*
import scala.util.Try
import services.matches.objects.*
import services.matches.utils.LineupRules
import services.matches.utils.grf.{GrfReportMapper, GrfRequestBuilder, GrfStateValidator}
import services.matches.utils.grf.protocol.*
import services.system.SmokeData.*

object GrfWireTest:
  def main(args: Array[String]): Unit =
    val game = Match(fixture, season, home, away, kickoff, MatchState.Scheduled)
    val plans = Vector(MatchPlan(home, None, tactic, a.lineup), MatchPlan(away, None, tactic, b.lineup))
    def shape(back: Double, front: Double) =
      val slots = tactic.formation.slots.zipWithIndex.map { (slot, i) =>
        val x = if i == 0 then 3.0 else if i == 1 then back else front
        slot.copy(point = FormationPoint(x, slot.point.y))
      }
      val plan = plans.head.copy(tactic = tactic.copy(formation = Formation(slots)))
      val result = GrfRequestBuilder.formation(plan)
      assert(result.map(s => (s.x, s.y)) == slots.map(s => (s.point.x, s.point.y)))
      assert(result.head.referenceX == 3.0 / 50 - 1)
      assert(GrfRequestBuilder.change(0, GrfRequestBuilder.roster(plans.head), plans.head, plan)
        .flatMap(_.formation).contains(result))
      (result(1).referenceX, result.last.referenceX)
    assert(shape(18, 49) == (-0.96875, 0.96875))
    assert(shape(25, 41) == (-0.5, 0.5))
    assert(shape(35, 35) == (0.0, 0.0))
    assert(shape(0, 100) == (-1.0, 1.0))
    val detail = LineupRules.start(game, plans, athletes).state.asInstanceOf[MatchState.Playing].detail
    val opening = GrfRequestBuilder.prepare(world, 91, game, detail, None, 2700000, false, None, false)
    val request = opening.request.asJson.hcursor
    assert(request.keys.get.toSet == Set("start", "targetMs", "sampleMs", "stopAtRestart", "changes"))
    val initial = request.downField("start")
    assert(initial.keys.get.toSet == Set("protocol", "world", "match", "seed", "teams", "statistics"))
    assert(initial.get[Int]("protocol").contains(15) && initial.get[String]("match").contains(fixture.value))
    val team = initial.downField("teams").downArray
    assert(team.keys.get.toSet == Set("team", "roster", "formation", "tactics", "squad", "directives"))
    assert(team.downField("formation").downArray.get[String]("role").contains("GK"))
    assert(team.downField("squad").focus.contains(homeRoster.map(_.attributes).asJson))

    val stored = """{"physicsTick":123,"nextEvent":8,"snapshot":{"version":12,"build":"native","key":"abc","state":"AQ=="}}"""
    val saved = GrfContinuation.read(stored)
    assert(parse(stored).contains(saved.asJson))
    assert(Try(GrfContinuation.read(stored.replace("123", "-1"))).isFailure)
    assert(Try(GrfContinuation.read(stored.replace("version\":12", "version\":11"))).isFailure)
    assert(Try(GrfContinuation.read(stored.replace("state", "missing"))).isFailure)
    val resume = GrfRequestBuilder.prepare(world, 91, game, detail.copy(windowId = Some(4)),
      Some(saved), 5400000, false, Some(4), true)
    val encoded = resume.request.asJson.hcursor
    assert(encoded.get[Int]("windowId").contains(4) && encoded.get[Int]("sampleMs").contains(1000))
    assert(encoded.get[GrfSnapshot]("snapshot").contains(saved.snapshot))
    assert(encoded.downField("start").focus == initial.focus)

    val wire = """{"status":{"phase":"HalfTime","reason":"HalfTime","windowId":1,"matchTimeMs":2700000,
      "physicsTick":123,"score":[0,0],"halfTime":[0,0],"teams":[],"protocol":15,"restart":1},
      "build":"native","events":[["HalfTime",-1,-1,-1,2700000,123,0]],"confirmedMs":null,"frames":[],
      "snapshot":{"version":12,"build":"native","key":"abc","state":"AQ=="},"report":null}"""
    val response = decode[GrfResponse](wire).toOption.get
    val side = GrfResponse.Side((0 to 10).toVector, 0, 0, 0, 0, Vector.empty, TeamInstructions.default,
      opening.request.start.teams.head.formation.map(_.lane), opening.request.start.teams.head.directives.asJson.asObject.get)
    val shortSide = """{"slots":[],"used":0,"shots":0,"ownGoalsFor":0,"uncreditedGoals":0,
      "players":[],"tactics":{"defenseWidth":0.7,"offenseDepth":0.34}}"""
    assert(decode[GrfResponse.Side](shortSide).isLeft)
    assert(Try(GrfStateValidator.verifyInstructions(TeamInstructions.default,
      TeamInstructions.default.copy(dribbleOffensiveness = .9))).isFailure)
    val half = response.copy(status = response.status.copy(teams = Vector(side, side)))
    GrfStateValidator.check(opening, half, detail)
    assert(Try(GrfStateValidator.check(opening, half.copy(build = "other"), detail)).isFailure)
    val continuing = opening.copy(request = opening.request.copy(snapshot = Some(saved.snapshot)))
    GrfStateValidator.check(continuing, half, detail)
    val otherKey = half.copy(snapshot = Some(saved.snapshot.copy(key = "other")))
    assert(Try(GrfStateValidator.check(continuing, otherKey, detail)).isFailure)
    assert(Try(GrfStateValidator.check(opening, half.copy(snapshot = None), detail)).isFailure)
    assert(GrfContinuation.read(GrfContinuation.save(half, 7).get) == saved)
    assert(decode[GrfResponse](wire.replace("\"reason\":\"HalfTime\"", "\"reason\":\"Unsupported\"")).isLeft)
    val malformedReport = wire.replace("null}", "{}}")
    val empty = decode[GrfResponse](malformedReport).toOption.get
    assert(Try(GrfReportMapper.officialReport(empty, opening, 1)).isFailure)
    assert(Try(GrfStateValidator.check(opening, half.copy(report = empty.report), detail)).isFailure)
    val finished = half.copy(status = half.status.copy(phase = ManagerPhase.FullTime,
      reason = GrfResponse.Reason.FullTime, matchTimeMs = 5400000, physicsTick = 246,
      windowId = 0, restart = -1), snapshot = None,
      events = Vector(GrfEvent(EventKind.FullTime, -1, -1, -1, 5400000, 246, 1)))
    val resumed = continuing.copy(nextEvent = 1)
    val raw = parse("""{"schemaVersion":9,"rulesVersion":11,"score":[0,0],"halfTime":[0,0],
      "events":[["HalfTime",-1,-1,-1,2700000,123,0],["FullTime",-1,-1,-1,5400000,246,1]],"custom":{"value":[42,null]}}""").toOption.get.asObject.get
    val report = GrfReportMapper.officialReport(finished.copy(report = Some(raw)), resumed, 1).get
    assert(report.statistics.keys.toSet == Set("custom") && report.statistics("custom") == raw("custom"))
    assert(report.teamIds == opening.teams && report.squads == opening.squads && report.matchId == fixture)
    assert(Try(GrfReportMapper.officialReport(finished.copy(report = Some(raw)), opening, 1)).isFailure)
    for bad <- Vector(raw.add("schemaVersion", 8.asJson), raw.add("score", Vector(1, 0).asJson),
        raw.add("events", io.circe.Json.arr()), raw.remove("rulesVersion")) do
      assert(Try(GrfReportMapper.officialReport(finished.copy(report = Some(bad)), resumed, 1)).isFailure)
    assert(decode[GrfResponse](wire.replace("\"AQ==\"", "17")).isLeft)
    println("GRF wire format, snapshot and window checks passed")
