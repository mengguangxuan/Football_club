package services.matches.utils

import cats.effect.IO
import io.circe.Json
import io.circe.parser.decode
import io.circe.syntax.*
import java.nio.file.{Files, Path}
import java.util.concurrent.TimeUnit
import scala.jdk.CollectionConverters.*
import scala.util.Using
import services.career.objects.{CareerError, CareerEvent, CareerId}
import services.matches.objects.*
import services.matches.objects.apiTypes.{MatchPlayerAnalysis, MatchReport, StatCoverage, TeamAnalysis}
import services.athlete.objects.AthleteId
import ManagerProtocol.*

private[matches] object ManagerMatchEngine:
  final case class Result(fixture: Match, appearances: Vector[Player], snapshot: Option[String], frames: Vector[MatchFrame],
      report: Option[(Json, Long => MatchReport)]):
    def finished: Boolean = fixture.state.isInstanceOf[MatchState.Finished]
    def event: CareerEvent = if finished then CareerEvent.MatchFinished(fixture.id) else CareerEvent.MatchChanged(fixture.id)

  def advance(world: CareerId, seed: Long, fixture: Match, detail: DetailedMatch, saved: Option[String],
      target: Int, stop: Boolean, confirm: Option[Int], recordPlayback: Boolean): IO[Either[CareerError, Result]] =
    if confirm != detail.windowId || target <= detail.clock.matchTimeMs || target > 5400000 then
      IO.pure(Left(CareerError.InvalidInput("请检查推进时间及当前换人窗口。")))
    else if saved.isDefined != (detail.phase != ManagerPhase.PreMatch) then
      IO.pure(Left(CareerError.InvalidState("GRF 快照与比赛阶段不符。")))
    else IO.blocking {
      val teams = Vector(fixture.home, fixture.away)
      val initial = teams.map(team => detail.plans.find(_.teamId == team).get)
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
      val applied = detail.pending.filter(_ => confirm.isDefined).map(_.copy(effectiveAt = detail.clock))
      val changes = applied.flatMap { plan =>
        val side = teams.indexOf(plan.teamId)
        val previous = detail.plans.findLast(_.teamId == plan.teamId).get
        change(side, squads(side), previous, plan)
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
        require(json.hcursor.get[String]("build").contains(response.build) && json.hcursor.get[Int]("version").contains(1))
        Continuation(status.physicsTick, eventEnd, json).asJson.noSpaces
      }
      val plans = detail.plans ++ applied
      val players = status.teams.zipWithIndex.flatMap { (side, i) =>
        val plan = plans.findLast(_.teamId == teams(i)).get
        verifyInstructions(side.tactics, plan.tactic.instructions)
        val ids = squads(i)
        val prior = if i == 0 then detail.substitutionsHome else detail.substitutionsAway
        val substitutions = response.events.filter(e => e._2 == i && e._1 == "In")
        require(side.used == prior + substitutions.size && side.used <= 5)
        require(side.players.map(_.squadIndex) == ids.indices.toVector)
        require(side.slots.size == 11 && side.slots.count(_ == -1) == side.players.count(_.dismissed))
        val expected = ordered(plan).map(_.fold(-1)(id => ids.indexOf(id)))
        require(expected.zip(side.slots).forall { (id, actual) =>
          id == actual || (actual == -1 && id >= 0 && side.players(id).dismissed)
        })
        val scored = if i == 0 then detail.score.homeGoals else detail.score.awayGoals
        require(status.score(i) == scored + response.events.count(e => e._2 == i && (e._1 == "Goal" || e._1 == "OwnGoal")))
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
          Player(fixture.id, teams(i), ids(p.squadIndex), p.squadIndex < 11, p.playedMs, state,
            Option.when(entered)(p.entered), Option.when(p.left >= 0)(p.left), Some(p.fitness), Some(p.cards))
        }
      }
      val dismissed = players.filter(_.status == LineupStatus.Dismissed).map(_.athleteId).toSet
      val newlyDismissed = dismissed -- detail.dismissed
      val waiting = if finished || confirm.isDefined then Vector.empty else detail.pending.filter { p =>
        !LineupRules.players(p.lineup).exists(dismissed) && !players.exists(a =>
          a.teamId == p.teamId && newlyDismissed(a.athleteId))
      }
      val facts = timeline(response.events, fixture, detail, squads, applied)
      val result = detail.copy(clock = MatchClock(status.matchTimeMs, detail.events.size + facts.size),
        phase = status.phase, score = MatchResult(status.score.head, status.score.last), plans = plans,
        players = players, windowId = Option.when(status.windowId > 0)(status.windowId),
        pending = waiting, restart = restartKind(status.restart),
        substitutionsHome = status.teams.head.used, substitutionsAway = status.teams.last.used,
        events = detail.events ++ facts)
      val report = response.report.map { json =>
        val cursor = json.hcursor
        require(cursor.get[Int]("schemaVersion").contains(1) && cursor.get[Int]("rulesVersion").contains(1))
        require(cursor.get[Vector[Int]]("score").contains(status.score) && cursor.get[Vector[Int]]("halfTime").contains(status.halfTime))
        val all = cursor.get[Vector[Event]]("events").fold(throw _, identity)
        require(all.size == eventEnd && all.drop(nextEvent) == response.events)
        val shots = all.filter(_._1 == "Shot")
        require(shots.size == status.teams.map(_.shots).sum)
        val shotsByPlayer = shots.groupMapReduce(e => (e._2, e._3))(_ => 1)(_ + _)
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
          require(field("shots") == shotsByPlayer.getOrElse((i, p.squadIndex), 0))
          MatchPlayerAnalysis(squads(i)(p.squadIndex), teams(i), p.playedMs, field("goals"), field("shots"))
        }
        val teamRows = cursor.get[Vector[Json]]("teams").fold(throw _, identity)
        require(teamRows.size == 2)
        val totals = teams.zipWithIndex.map { (team, i) =>
          val c = teamRows(i).hcursor
          val side = status.teams(i)
          require(c.get[Int]("side").contains(i) && c.get[Int]("shots").contains(side.shots))
          require(c.get[Int]("ownGoalsFor").contains(side.ownGoalsFor) &&
            c.get[Int]("uncreditedGoals").contains(side.uncreditedGoals))
          val attribution = c.get[StatCoverage]("attribution").fold(throw _, identity)
          require(attribution == (if side.uncreditedGoals > 0 then StatCoverage.Partial else StatCoverage.Complete))
          TeamAnalysis(team, side.shots, side.ownGoalsFor, side.uncreditedGoals, attribution)
        }
        val coverage = cursor.get[Map[String, StatCoverage]]("coverage").fold(throw _, identity)
        require(coverage == MatchReport.coverageV1)
        val half = MatchResult(status.halfTime.head, status.halfTime.last)
        json -> ((revision: Long) => MatchReport(1, 1, response.build, revision, result.score, half, coverage, analysis, totals))
      }
      val state = if finished then MatchState.Finished(result.score, Some(result)) else MatchState.Playing(result)
      Result(fixture.copy(state = state), result.appearances, nextSnapshot, frames, report)
    }.attempt.map(_.left.map { error =>
      System.err.println(s"GRF manager ${fixture.id.value}: $error at ${error.getStackTrace.take(3).mkString(", ")}")
      CareerError.InvalidState("GRF 未确认本次推进，比赛进度已保留。")
    })

  private def timeline(events: Vector[Event], fixture: Match, detail: DetailedMatch,
      squads: Vector[Vector[AthleteId]], applied: Vector[MatchPlan]): Vector[Timed[TimelineFact]] =
    val teams = Vector(fixture.home, fixture.away)
    val changes = applied.zipWithIndex.flatMap { (plan, index) =>
      val i = teams.indexOf(plan.teamId)
      def ids(kind: String) = events.filter(e => e._1 == kind && e._2 == i).map(e => squads(i)(e._3))
      val in = ids("In")
      val out = ids("Out")
      require(in.size == out.size)
      val substitution = Option.when(in.nonEmpty)(Timed(detail.clock, Substitution(plan.teamId, out, in)))
      substitution.toVector :+ Timed(detail.clock, PlanApplied(plan.teamId, detail.plans.size + index))
    }
    // The private cursor counts all native events, including shots omitted from the public timeline.
    val recorded = events.filterNot(e => e._1 == "In" || e._1 == "Out" || e._1 == "Shot").map {
      case (kind, side, actor, other, time, _, _) =>
        def player = squads(side)(actor)
        def opponent = squads(1 - side)
        val fact: TimelineFact = kind match
          case "HalfTime" => HalfTime
          case "FullTime" => FullTime
          case "Goal" => Goal(teams(side), Option.when(actor >= 0)(GoalCredit.ScoredBy(player)))
          case "OwnGoal" => Goal(teams(side), Option.when(actor >= 0)(GoalCredit.OwnGoalBy(opponent(actor))))
          case "Foul" => Foul(teams(side), Some(player), Option.when(other >= 0)(opponent(other)), None)
          case "Yellow" => CardShown(player, CardColor.Yellow)
          case "Red" => CardShown(player, CardColor.Red)
          case _ => throw new IllegalArgumentException("Unknown manager event")
        Timed(MatchClock(time, 0), fact)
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
