package services.matches.utils

import cats.effect.IO
import io.circe.Json
import io.circe.parser.decode
import io.circe.syntax.*
import java.nio.file.{Files, Path}
import java.util.concurrent.TimeUnit
import scala.jdk.CollectionConverters.*
import scala.util.Using
import services.career.objects.{CareerError, CareerId}
import services.matches.objects.*
import services.matches.objects.apiTypes.{Discipline, MatchPlayerAnalysis, MatchReport, Passing, StatCoverage, TeamAnalysis}
import services.athlete.objects.AthleteId
import ManagerProtocol.*

private[matches] object ManagerMatchEngine:
  final case class Result(fixture: Match, snapshot: Option[String], frames: Vector[MatchFrame],
      report: Option[MatchReport])

  def advance(world: CareerId, revision: Long, seed: Long, fixture: Match, detail: DetailedMatch, saved: Option[String],
      target: Int, stop: Boolean, confirm: Option[Int], recordPlayback: Boolean): IO[Either[CareerError, Result]] =
    if confirm != detail.windowId || target <= detail.clock.matchTimeMs || target > 5400000 then
      IO.pure(Left(CareerError.InvalidInput("请检查推进时间及当前换人窗口。")))
    else if saved.isDefined != (detail.phase != ManagerPhase.PreMatch) then
      IO.pure(Left(CareerError.InvalidState("GRF 快照与比赛阶段不符。")))
    else IO.blocking {
      val teams = Vector(fixture.home, fixture.away)
      val initial = teams.map(team => detail.openingPlans.find(_.teamId == team).get)
      val squads = initial.map(roster)
      val frozen = detail.participants.map(a => a.id -> a.attributes).toMap
      val start = Json.obj("protocol" -> protocolVersion.asJson, "world" -> world.value.asJson, "match" -> fixture.id.value.asJson,
        "seed" -> ((seed ^ fixture.id.value.hashCode.toLong) & 0x7fffffffL).toInt.asJson,
        "teams" -> initial.zip(squads).map { (plan, ids) =>
          Json.obj("team" -> plan.teamId.asJson, "roster" -> ids.asJson, "formation" -> formation(plan),
            "tactics" -> plan.tactic.instructions.asJson, "squad" -> ids.map(frozen).asJson)
        }.asJson, "statistics" -> true.asJson)
      val continuation = saved.map(s => decode[Continuation](s).fold(throw _, identity))
      val priorTick = continuation.fold(0)(_.physicsTick)
      val nextEvent = continuation.fold(0)(_.nextEvent)
      require(priorTick >= 0 && nextEvent >= 0)
      val snapshot = continuation.map(_.snapshot)
      val current = teams.map(team => detail.currentPlan(team).get)
      val applied = if confirm.isDefined then detail.pending else Vector.empty
      val changes = applied.flatMap { plan =>
        val side = teams.indexOf(plan.teamId)
        change(side, squads(side), current(side), plan)
      }
      val request = Json.obj("start" -> start, "snapshot" -> snapshot.asJson, "targetMs" -> target.asJson,
        "sampleMs" -> (if recordPlayback then 5000 else 0).asJson,
        "stopAtRestart" -> (stop || (confirm.isEmpty && detail.pending.nonEmpty)).asJson,
        "changes" -> changes.asJson, "windowId" -> confirm.asJson).dropNullValues
      val response = decode[Response](invoke(request)).fold(throw _, identity)
      val status = response.status
      validate(status, detail, response.events, target, priorTick, nextEvent)
      require(response.confirmedMs == confirm.map(_ => detail.clock.matchTimeMs), "GRF window time mismatch")
      require(recordPlayback == response.frames.nonEmpty)
      val frames = playback(response.frames, squads, detail.clock.matchTimeMs, priorTick, status)
      val finished = status.phase == ManagerPhase.FullTime
      require(response.build.nonEmpty && snapshot.forall(_.hcursor.get[String]("build").contains(response.build)))
      require(response.snapshot.isDefined != finished && response.report.isDefined == finished)
      val eventEnd = nextEvent + response.events.size
      val nextSnapshot = response.snapshot.map { json =>
        require(json.hcursor.get[String]("build").contains(response.build) && json.hcursor.get[Int]("version").contains(snapshotVersion))
        Continuation(status.physicsTick, eventEnd, json).asJson.noSpaces
      }
      val plans = current.map(previous => applied.find(_.teamId == previous.teamId).getOrElse(previous))
      val players = confirmedPlayers(detail, response, squads, plans)
      val dismissed = players.filter(_.status == LineupStatus.Dismissed).map(_.athleteId).toSet
      val newlyDismissed = dismissed -- detail.dismissed
      val waiting = if finished || confirm.isDefined then Vector.empty else detail.pending.filter { p =>
        !p.lineup.athleteIds.exists(dismissed) && !squads(teams.indexOf(p.teamId)).exists(newlyDismissed)
      }
      val facts = timeline(response.events, detail, squads, current, applied)
      val result = detail.copy(clock = MatchClock(status.matchTimeMs, detail.events.size + facts.size),
        phase = status.phase, score = MatchResult(status.score.head, status.score.last),
        playerStates = players, windowId = Option.when(status.windowId > 0)(status.windowId),
        pending = waiting, restart = restartKind(status.restart),
        events = detail.events ++ facts)
      teams.zip(status.teams).foreach { (team, side) =>
        require(result.substitutions(team) == side.used, "GRF substitution count disagrees with confirmed entries")
      }
      val report = response.report.map(json => officialReport(json, response, nextEvent, revision, result.score, teams, squads))
      val state = if finished then MatchState.Finished(result.score, Some(result)) else MatchState.Playing(result)
      Result(fixture.copy(state = state), nextSnapshot, frames, report)
    }.attempt.map(_.left.map { error =>
      System.err.println(s"GRF manager ${fixture.id.value}: $error at ${error.getStackTrace.take(3).mkString(", ")}")
      CareerError.InvalidState("GRF 未确认本次推进，比赛进度已保留。")
    })

  private def confirmedPlayers(detail: DetailedMatch, response: Response,
      squads: Vector[Vector[AthleteId]], plans: Vector[MatchPlan]): Vector[PlayerState] =
    val status = response.status
    val teams = plans.map(_.teamId)
    val finished = status.phase == ManagerPhase.FullTime
    status.teams.zipWithIndex.flatMap { (side, i) =>
      val plan = plans(i)
      verifyInstructions(side.tactics, plan.tactic.instructions)
      val ids = squads(i)
      val prior = detail.substitutions(teams(i))
      val substitutions = response.events.count(e => e.side == i && e.kind == EventKind.In)
      require(side.used == prior + substitutions && side.used <= 5)
      require(side.players.map(_.squadIndex) == ids.indices.toVector)
      require(side.slots.size == 11 && side.slots.count(_ == -1) == side.players.count(_.dismissed))
      val expected = ordered(plan).map(_.fold(-1)(id => ids.indexOf(id)))
      require(expected.zip(side.slots).forall { (id, actual) =>
        id == actual || (actual == -1 && id >= 0 && side.players(id).dismissed)
      })
      val scored = if i == 0 then detail.score.homeGoals else detail.score.awayGoals
      require(status.score(i) == scored + response.events.count(e => e.side == i && e.goal))
      require(status.score(i) == side.players.flatMap(_.goals).sum + side.ownGoalsFor + side.uncreditedGoals)
      require(side.shots == side.players.flatMap(_.shots).sum)
      side.players.map { p =>
        val slot = side.slots.indexOf(p.squadIndex)
        val entered = p.entered >= 0
        val end = if p.left < 0 then status.matchTimeMs else p.left
        require(p.entered >= -1 && p.left >= -1 && (entered || p.left == -1) && (!p.dismissed || entered))
        require(p.fitness.isFinite && p.cards >= 0)
        require(p.playedMs == (if entered then end - p.entered else 0) && p.playedMs >= 0 && end <= status.matchTimeMs)
        require(entered == p.goals.isDefined && entered == p.shots.isDefined)
        require((slot >= 0) == (entered && !p.dismissed && (p.left < 0 || (finished && end == status.matchTimeMs))))
        val state = if slot >= 0 then LineupStatus.OnField(plan.tactic.formation.slots(slot).id)
          else if p.dismissed then LineupStatus.Dismissed
          else if entered then LineupStatus.Withdrawn else LineupStatus.Substitute
        require(p.squadIndex >= 11 || p.entered == 0, "Missing starter confirmation")
        require(!p.dismissed || p.left >= 0)
        PlayerState(ids(p.squadIndex), state, Option.when(entered)(p.entered),
          Option.when(p.left >= 0)(p.left), p.fitness, p.cards)
      }
    }

  private def officialReport(json: Json, response: Response, nextEvent: Int, revision: Long,
      score: MatchResult, teams: Vector[services.squad.objects.TeamId], squads: Vector[Vector[AthleteId]]): MatchReport =
    val status = response.status
    val cursor = json.hcursor
    require(cursor.get[Int]("schemaVersion").contains(MatchReport.schemaVersion))
    require(cursor.get[Int]("rulesVersion").contains(MatchReport.rulesVersion))
    require(cursor.get[Vector[Int]]("score").contains(status.score) && cursor.get[Vector[Int]]("halfTime").contains(status.halfTime))
    val all = cursor.get[Vector[Event]]("events").fold(throw _, identity)
    require(all.size == nextEvent + response.events.size && all.drop(nextEvent) == response.events)
    validateEvents(all, status, 0, 0, 0)
    val goals = all.filter(_.goal)
    val scoredBy = goals.filter(e => e.kind == EventKind.Goal && e.actor >= 0)
      .groupMapReduce(e => (e.side, e.actor))(_ => 1)(_ + _)
    val shots = all.filter(_.kind == EventKind.Shot)
    require(shots.size == status.teams.map(_.shots).sum)
    val shotsByPlayer = shots.groupMapReduce(e => (e.side, e.actor))(_ => 1)(_ + _)
    val decisions = all.filter(e => e.kind == EventKind.Foul || e.kind == EventKind.Yellow ||
      e.kind == EventKind.Red || e.kind == EventKind.Offside)
    require(decisions.forall(e => status.teams(e.side).players(e.actor).entered >= 0))
    val byPlayer = decisions.groupBy(e => (e.side, e.actor))
    val rows = cursor.get[Vector[Json]]("players").fold(throw _, identity)
    val expected = status.teams.zipWithIndex.flatMap { (side, i) =>
      side.players.filter(_.entered >= 0).map(p => (i, p))
    }
    require(rows.size == expected.size)
    val analysis = rows.zip(expected).map { case (row, (i, p)) =>
      val c = row.hcursor
      def field(name: String) = c.get[Int](name).fold(throw _, identity)
      require(field("side") == i && field("squadIndex") == p.squadIndex && field("playedMs") == p.playedMs)
      require(p.goals.contains(field("goals")) && p.shots.contains(field("shots")))
      require(field("goals") == scoredBy.getOrElse((i, p.squadIndex), 0))
      require(field("shots") == shotsByPlayer.getOrElse((i, p.squadIndex), 0))
      val discipline = c.get[Discipline]("discipline").fold(throw _, identity)
      verifyDiscipline(discipline, byPlayer.getOrElse((i, p.squadIndex), Vector.empty), if p.dismissed then 1 else 0)
      val passing = c.get[Passing]("passing").fold(throw _, identity)
      MatchPlayerAnalysis(squads(i)(p.squadIndex), teams(i), p.playedMs, field("goals"), field("shots"),
        discipline, passing)
    }
    val teamRows = cursor.get[Vector[Json]]("teams").fold(throw _, identity)
    require(teamRows.size == 2)
    val totals = teams.zipWithIndex.map { (team, i) =>
      val c = teamRows(i).hcursor
      val side = status.teams(i)
      require(side.ownGoalsFor == goals.count(e => e.side == i && e.kind == EventKind.OwnGoal && e.actor >= 0))
      require(side.uncreditedGoals == goals.count(e => e.side == i && e.actor == -1))
      require(c.get[Int]("side").contains(i) && c.get[Int]("shots").contains(side.shots))
      require(c.get[Int]("ownGoalsFor").contains(side.ownGoalsFor) &&
        c.get[Int]("uncreditedGoals").contains(side.uncreditedGoals))
      val attribution = c.get[StatCoverage]("attribution").fold(throw _, identity)
      require(attribution == (if side.uncreditedGoals > 0 then StatCoverage.Partial else StatCoverage.Complete))
      val discipline = c.get[Discipline]("discipline").fold(throw _, identity)
      verifyDiscipline(discipline, decisions.filter(_.side == i), side.players.count(_.dismissed))
      val corners = c.get[Int]("cornersAwarded").fold(throw _, identity)
      require(corners == all.count(e => e.side == i && e.kind == EventKind.CornerAwarded))
      val passing = c.get[Passing]("passing").fold(throw _, identity)
      val players = analysis.filter(_.teamId == team).map(_.passing)
      def sum(field: Passing => Int) = players.map(field).sum
      require(passing == Passing(sum(_.touches), sum(_.attempts), sum(_.completed), sum(_.failed),
        sum(_.unresolved), sum(_.keyPasses), sum(_.assists)))
      require(passing.assists <= side.players.flatMap(_.goals).sum && passing.keyPasses <= side.shots)
      val controlled = c.get[Int]("controlledMs").fold(throw _, identity)
      val losses = c.get[Int]("openPlayTurnovers").fold(throw _, identity)
      require(controlled >= 0 && losses >= 0)
      TeamAnalysis(team, side.shots, side.ownGoalsFor, side.uncreditedGoals, attribution, discipline,
        corners, passing, controlled, losses)
    }
    val coverage = cursor.get[Map[String, StatCoverage]]("coverage").fold(throw _, identity)
    require(coverage == MatchReport.expectedCoverage)
    val half = MatchResult(status.halfTime.head, status.halfTime.last)
    val openPlay = cursor.get[Int]("openPlayMs").fold(throw _, identity)
    val contested = cursor.get[Int]("contestedMs").fold(throw _, identity)
    require(contested >= 0 && openPlay.toLong == contested + totals.map(_.controlledMs.toLong).sum)
    MatchReport(MatchReport.schemaVersion, MatchReport.rulesVersion, response.build, revision,
      score, half, coverage, analysis, totals, openPlay, contested)

  private[matches] def verifyDiscipline(row: Discipline, events: Vector[Event], dismissed: Int): Unit =
    require(row.foulsCommitted == events.count(_.kind == EventKind.Foul) &&
      row.yellowCards == events.count(_.kind == EventKind.Yellow) &&
      row.straightReds == events.count(_.kind == EventKind.Red) &&
      row.offsides == events.count(_.kind == EventKind.Offside) && row.dismissals == dismissed,
      "GRF discipline disagrees with confirmed events or player status")

  private def timeline(events: Vector[Event], detail: DetailedMatch,
      squads: Vector[Vector[AthleteId]], current: Vector[MatchPlan], applied: Vector[MatchPlan]): Vector[Timed[TimelineFact]] =
    val teams = current.map(_.teamId)
    val substitutions = events.filter(e => e.kind == EventKind.In || e.kind == EventKind.Out)
    require(substitutions.forall(e => e.ms == detail.clock.matchTimeMs && applied.exists(_.teamId == teams(e.side))))
    val changes = applied.flatMap { plan =>
      val i = teams.indexOf(plan.teamId)
      def ids(kind: EventKind) = substitutions.filter(e => e.kind == kind && e.side == i).map(e => squads(i)(e.actor))
      val in = ids(EventKind.In)
      val out = ids(EventKind.Out)
      val previous = ordered(current(i)).flatten.toSet -- detail.dismissed
      val next = ordered(plan).flatten.toSet
      require(in.size == out.size && in.distinct == in && out.distinct == out)
      require(in.toSet == next -- previous && out.toSet == previous -- next)
      val substitution = Option.when(in.nonEmpty)(Timed(detail.clock, Substitution(plan.teamId, out, in)))
      substitution.toVector :+ Timed(detail.clock, plan)
    }
    // The private cursor counts all native events, including shots omitted from the public timeline.
    val recorded = events.flatMap { event =>
      val Event(kind, side, actor, other, time, _, _) = event
      def player = squads(side)(actor)
      def opponent = squads(1 - side)
      val fact: Option[TimelineFact] = kind match
        case EventKind.HalfTime => Some(HalfTime)
        case EventKind.FullTime => Some(FullTime)
        case EventKind.Goal => Some(Goal(teams(side), Option.when(actor >= 0)(GoalCredit.ScoredBy(player))))
        case EventKind.OwnGoal => Some(Goal(teams(side), Option.when(actor >= 0)(GoalCredit.OwnGoalBy(opponent(actor)))))
        case EventKind.Foul => Some(Foul(teams(side), player, Option.when(other >= 0)(opponent(other))))
        case EventKind.Yellow => Some(CardShown(player, CardColor.Yellow))
        case EventKind.Red => Some(CardShown(player, CardColor.Red))
        case EventKind.In | EventKind.Out | EventKind.Shot | EventKind.Offside | EventKind.CornerAwarded => None
      fact.map(Timed(MatchClock(time, 0), _))
    }
    (changes ++ recorded).zipWithIndex.map { (entry, index) =>
      entry.copy(clock = entry.clock.copy(sequence = detail.events.size + index + 1))
    }

  private def invoke(request: Json): String =
    val directory = Files.createTempDirectory(Files.createDirectories(Path.of("target")), "grf-match-")
    try
      val input = Files.writeString(directory.resolve("request.json"), request.noSpaces)
      val output = directory.resolve("result.json")
      val log = directory.resolve("worker.log")
      val distro = sys.env.get("FOOTBALL_GRF_WSL_DISTRO").filter(_.nonEmpty)
      val python = sys.env.getOrElse("FOOTBALL_GRF_PYTHON", if distro.isDefined then "python3" else "python")
      val prefix = distro.toVector.flatMap(value => Vector("wsl.exe", "--distribution", value, "--exec"))
      val paths = Vector(Path.of("tools", "grf_manager.py"), input, output).map(_.toString.replace('\\', '/'))
      val worker = new ProcessBuilder((prefix ++ Vector(python) ++ paths).asJava)
        .redirectErrorStream(true).redirectOutput(log.toFile).start()
      try
        if !worker.waitFor(45, TimeUnit.SECONDS) then throw new IllegalStateException("GRF worker timed out")
        if worker.exitValue() != 0 then throw new IllegalStateException(Files.readString(log).takeRight(2000))
      finally
        if worker.isAlive then worker.destroyForcibly()
      Files.readString(output)
    finally
      Using.resource(Files.walk(directory)) { paths =>
        paths.iterator().asScala.toVector.reverseIterator.foreach(Files.deleteIfExists)
      }
