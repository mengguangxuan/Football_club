package services.system

import services.competition.objects.Standing
import cats.effect.IO
import io.circe.syntax.*
import services.matches.objects.*
import services.career.api.*
import services.matches.api.*
import SmokeData.*
import services.matches.objects.apiTypes.MatchReport
import services.athlete.objects.AthleteId
import io.circe.Json
import services.timeline.objects.ReadAt
import services.timeline.objects.apiTypes.RevisionPage
import services.timeline.api.GetRevisionPageMessage
import services.athlete.objects.Athlete
import services.dressingroom.objects.CoachConversation

private[system] object MatchReportSmoke:
  // Exercise the client lookup across substitutions without production statistics DTOs.
  def durations(report: MatchReport): Map[AthleteId, Int] =
    val rows = report.statistics("players").get.asArray.get
    val pairs = rows.map { row =>
      val c = row.hcursor
      val id = report.squads(c.get[Int]("side").toOption.get)(c.get[Int]("squadIndex").toOption.get)
      id -> c.get[Int]("playedMs").toOption.get
    }
    assert(pairs.toMap.size == pairs.size)
    pairs.toMap

  def verify(routes: SmokeRoutes, past: ReadAt, played: GrfMatchSmoke.Played): IO[Unit] =
    import routes.*
    val GrfMatchSmoke.Played(finished, result, firstSnapshot) = played
    for
      report <- send[GetMatchReportMessage, MatchReport]("getmatchreport", GetMatchReportMessage(world, fixture))
      historical <- send[GetMatchMessage, Match]("getmatch", GetMatchMessage(world, fixture, Some(firstSnapshot.revision)))
      _ <- reject("getmatchreport", GetMatchReportMessage(world, fixture, Some(firstSnapshot.revision)), 409)
      _ <- reject("getmatch", GetMatchMessage(world, fixture, Some(finished.revision + 1)), 404)
      fixed <- send[GetMatchReportMessage, MatchReport]("getmatchreport", GetMatchReportMessage(world, fixture, Some(finished.revision)))
      _ <- IO(assert(fixed == report))
      table <- read[Vector[Standing]]("getstandings", "seasonId" -> season.asJson)
      history <- send[GetRevisionPageMessage, RevisionPage]("getrevisionpage", GetRevisionPageMessage(world, -1, 100))
      players <- read[Vector[Athlete]]("getathletes", "ids" -> athletes.map(_.id).asJson)
      talks <- read[Vector[CoachConversation]]("getconversations", "teamId" -> home.asJson)
      prior <- read[Vector[CoachConversation]]("getconversations", "teamId" -> home.asJson, "revision" -> past.revision.asJson)
      _ <- IO {
        assert(report.matchId == fixture && report.revision < finished.revision)
        assert(history.entries.find(_.revision == report.revision).exists(
          _.events.contains(services.career.objects.CareerEvent.MatchFinished(fixture))))
        assert(report.schemaVersion == 9 && report.rulesVersion == 11 && report.build.nonEmpty)
        assert(report.teamIds == Vector(home, away))
        assert(report.squads == Vector(homeRoster, awayRoster).map(_.map(_.id)))
        val data = Json.fromJsonObject(report.statistics).hcursor
        assert(data.downField("coverage").get[String]("passes").contains("partial"))
        assert(data.downField("coverage").get[String]("shotLocations").contains("complete"))
        assert(data.get[Vector[Json]]("teams").exists(_.size == 2))
        val byPlayer = durations(report)
        assert(byPlayer.size == 23 && byPlayer(homeRoster.head.id) == 5400000)
        assert(byPlayer(homeRoster(10).id) == 2700000 && byPlayer(substitute) == 2700000)
        assert(!byPlayer.contains(awayBench) && byPlayer(awayOff) == 5400000)
        val fitness = players.map(a => a.id -> a.condition.fitness).toMap
        assert(fitness(awayBench) == 80 && fitness(awayOff) == 68 && fitness(substitute) == 87)
        result.state match
          case MatchState.Finished(score, Some(detail)) =>
            assert(detail.clock.minute == 90)
            val attempts = detail.events.collect { case Timed(_, Shot(_, id)) => id }
            val counted = data.get[Vector[Json]]("teams").toOption.get.map(_.hcursor.get[Int]("shots").toOption.get).sum
            assert(attempts.size == counted && attempts.forall(id => detail.participants.exists(_.id == id)))
            assert(score == report.score)
            assert(detail.currentPlan(home).exists(_.tactic == tactic))
            assert(detail.substitutions(home) == 1 && detail.substitutions(away) == 0)
            assert(detail.appearances.map(_.athleteId).toSet == byPlayer.keySet)
            assert(detail.events.count(_.fact == HalfTime) == 1)
            assert(detail.events.last.fact == FullTime)
            assert(table.find(_.teamId == home).exists(row => row.played == 1 && row.goalsFor == score.homeGoals))
          case _ => throw new AssertionError("Match did not finish with confirmed details")
        assert(history.entries.map(_.revision) == (0L to finished.revision).toVector)
        assert(talks == prior)
        assert(history.entries.find(_.revision == firstSnapshot.revision).exists(_.instant == firstSnapshot.instant))
        val detail = historical.state.asInstanceOf[MatchState.Playing].detail
        val fields = detail.asJson.asObject.get.keys.toSet
        assert(fields.intersect(Set("plans", "manager", "frames", "dismissed", "appearances", "physicsTick", "nextEvent", "build")).isEmpty)
        assert(detail.clock.asJson.asObject.get.keys.toSet == Set("matchTimeMs", "sequence"))
        assert(detail.clock.matchTimeMs == 2700000 && detail.phase == ManagerPhase.HalfTime)
        assert(detail.asJson.as[DetailedMatch] == Right(detail))
      }
    yield ()
