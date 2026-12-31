package services.system

import services.tactics.api.SaveTacticMessage
import services.tactics.objects.Tactic
import services.tactics.objects.apiTypes.TacticHistoryPage
import services.matches.objects.apiTypes.{MatchPlanUse, PlanUsage, TacticVersionRef}
import services.competition.objects.{CompetitionSeason, PointsRule, SeasonId}
import cats.effect.IO
import io.circe.{Decoder, Json}
import io.circe.syntax.*
import java.time.Instant
import services.career.objects.{CareerId, CareerSetup, ImportedOpening}
import services.squad.objects.{BoardAmbition, Coach, CoachAppointment, CoachControl, CoachId, Team, TeamId}
import services.accounts.objects.{Account, ClubLeague}
import services.accounts.objects.apiTypes.{AccountSession, ClubOption}
import java.net.URI
import java.net.http.{HttpClient, HttpRequest, HttpResponse}
import java.time.Duration
import services.accounts.tables.AccountTable.AccountTable
import services.career.api.CreateWorldMessage
import services.career.objects.apiTypes.{WorldUpdate, WorldWrite}
import services.timeline.api.ResolveRevisionMessage
import services.timeline.objects.ReadAt
import services.career.tables.OpeningTable.OpeningTable

private[system] object AccountBackendSmoke:
  private[system] def run(database: Database): IO[Unit] =
    Main.server(0, database).use { server =>
      cats.effect.Resource.fromAutoCloseable(IO.blocking(HttpClient.newHttpClient())).use { client =>
        check(database, server.getAddress.getPort, client)
      }
    }

  private def check(database: Database, port: Int, client: HttpClient): IO[Unit] =
    def body[A: Decoder](response: (Int, Json)): A =
      assert(response._1 == 200, response.toString)
      response._2.as[A].fold(error => throw error, identity)

    def career(name: String, token: Option[String], input: Json): IO[(Int, Json)] = IO.blocking {
      val request = HttpRequest.newBuilder(URI.create(s"http://127.0.0.1:$port/api/$name"))
        .timeout(Duration.ofSeconds(20)).header("Content-Type", "application/json")
        .POST(HttpRequest.BodyPublishers.ofString(input.noSpaces))
      token.foreach(value => request.header("Authorization", s"Bearer $value"))
      val response = client.send(request.build(), HttpResponse.BodyHandlers.ofString())
      response.statusCode() -> io.circe.parser.parse(response.body()).fold(throw _, identity)
    }
    def open(name: String, input: Json) = career(name, None, input)
    def account(name: String, token: String, input: Json) = career(name, Some(token), input)
    def startCareer(token: String) = account("startimportedcareer", token, Json.obj())

    val credential = Json.obj("username" -> "coach_test".asJson, "password" -> "fake-smoke-password".asJson)
    val choice = Json.obj("clubId" -> "man-utd".asJson, "accountId" -> "spoofed".asJson)
    val at = Instant.parse("2026-08-22T12:00:00Z")
    val united = TeamId("man-utd")
    val arsenal = TeamId("arsenal")
    val coach = CoachId("manager")
    val setup = CareerSetup(at, 1, Vector.empty, Vector(Team(united, "Manchester United"), Team(arsenal, "Arsenal")),
      Vector(Coach(coach, "Test coach")), Vector.empty,
      Vector(CoachAppointment(coach, united, at, None, CoachControl.Player)))
    val season = CompetitionSeason(SeasonId("account-smoke"), "Account smoke", at, at.plusSeconds(86400),
      Set(united, arsenal), PointsRule(3, 1, 0))
    val opening = ImportedOpening("account-smoke", setup, season, Vector.empty)
    val closedClub = Json.obj("clubId" -> "barcelona".asJson)

    def checkHistory(query: Json, tactic: Tactic, token: String, otherToken: String, world: CareerId): IO[Unit] =
      val history = query.mapObject(_.add("tacticId", tactic.id.asJson).add("limit", 1.asJson))
      for
        blocked <- career("gettactichistory", Some(otherToken), history)
        recent <- career("gettactichistory", Some(token), history).map(body[TacticHistoryPage])
        opening <- career("gettactichistory", Some(token),
          history.mapObject(_.add("revision", 0.asJson))).map(body[TacticHistoryPage])
        _ <- IO {
          assert(blocked._1 == 403 && recent.at.worldId == world && recent.at.revision == 1)
          assert(recent.entries.map(_.version) == Vector(2) && recent.nextBeforeVersion.contains(2))
          assert(opening.at.revision == 0 && opening.entries.map(_.version) == Vector(1) && opening.nextBeforeVersion.isEmpty)
        }
      yield ()

    def checkUses(query: Json, tactic: Tactic, token: String, otherToken: String, revision: Long,
        game: services.matches.objects.Match): IO[Unit] =
      val useQuery = query.mapObject(_.add("versions", Vector(TacticVersionRef(tactic.id, 1)).asJson)
        .add("from", at.asJson).add("until", at.plusNanos(1).asJson))
      for
        blocked <- account("findmatchplanuses", otherToken, useQuery)
        uses <- account("findmatchplanuses", token, useQuery).map(body[Vector[MatchPlanUse]])
        earlier <- account("findmatchplanuses", token,
          useQuery.mapObject(_.add("revision", revision.asJson))).map(body[Vector[MatchPlanUse]])
        excluded <- account("findmatchplanuses", token,
          useQuery.mapObject(_.remove("from").add("until", at.asJson))).map(body[Vector[MatchPlanUse]])
        empty <- account("findmatchplanuses", token, useQuery.mapObject(_.add("versions", Json.arr())))
        invalid <- account("findmatchplanuses", token, useQuery.mapObject(_.add("until", at.asJson)))
        _ <- IO {
          assert(blocked._1 == 403 && empty._1 == 400 && invalid._1 == 400)
          assert(uses == Vector(MatchPlanUse(game.id, at, united, arsenal, PlanUsage.NoDetail)))
          assert(earlier.isEmpty && excluded.isEmpty)
        }
      yield ()

    for
      _ <- Main.initialize(database) *> Main.initialize(database)
      catalogResponse <- open("listclubs", Json.obj())
      _ <- IO {
        val catalog = body[Vector[ClubOption]](catalogResponse)
        val byLeague = catalog.groupBy(_.club.league)
        val fields = Set("id", "name", "league", "ambition", "available")
        assert(catalogResponse._2.asArray.exists(_.forall(_.asObject.exists(_.keys.toSet == fields))))
        assert(byLeague.keySet == ClubLeague.values.toSet)
        assert(catalog.size == 20 && byLeague.values.forall(_.size == 4))
        assert(catalog.find(_.club.id == "man-utd").exists(_.club.ambition == BoardAmbition.AvoidRelegation))
        assert(catalog.forall(!_.available))
      }
      registered <- open("register", credential).map(body[AccountSession])
      world = CareerId(registered.account.id)
      worldQuery = ResolveRevisionMessage(world).asJson
      anonymous <- career("resolverevision", None, worldQuery)
      unchosen <- career("createworld", Some(registered.token), CreateWorldMessage(world, "start", setup).asJson)
      invalid <- account("chooseclub", registered.token, Json.obj("clubId" -> "unknown".asJson))
      unavailable <- account("chooseclub", registered.token, choice)
      _ <- IO(assert(anonymous._1 == 401 && unchosen._1 == 403 && invalid._1 == 400 && unavailable._1 == 409))
      _ <- database.run(connection => OpeningTable.insert(connection, opening))
      openedCatalog <- open("listclubs", Json.obj()).map(body[Vector[ClubOption]])
      unsupported <- account("chooseclub", registered.token, closedClub)
      _ <- IO(assert(openedCatalog.filter(_.available).map(_.club.id).toSet == Set("man-utd", "arsenal") &&
        unsupported._1 == 409))
      selected <- account("chooseclub", registered.token, choice).map(body[Account])
      changed <- account("chooseclub", registered.token, Json.obj("clubId" -> "arsenal".asJson))
      wrongTeam <- career("createworld", Some(registered.token), CreateWorldMessage(world, "wrong",
        setup.copy(appointments = setup.appointments.map(_.copy(teamId = arsenal)))).asJson)
      _ <- IO(assert(selected.id == registered.account.id && selected.clubId.contains("man-utd") &&
        changed._1 == 409 && wrongTeam._1 == 403))
      created <- career("createworld", Some(registered.token), CreateWorldMessage(world, "start", setup).asJson)
      _ <- IO(assert(created._1 == 200))
      teams <- career("getteams", Some(registered.token), worldQuery).map(body[Vector[Team]])
      _ <- IO(assert(teams.toSet == setup.teams.toSet))
      other <- open("register", credential.mapObject(_.add("username", "coach_other".asJson))).map(body[AccountSession])
      _ <- database.run(connection => AccountTable.selectClub(connection, other.account.id, "barcelona", None))
      noOpening <- startCareer(other.token).map(body[Boolean])
      recovered <- account("chooseclub", other.token, choice).map(body[Account])
      _ <- IO(assert(!noOpening && recovered.clubId.contains("man-utd")))
      denied <- career("resolverevision", Some(other.token), worldQuery)
      query = worldQuery.mapObject(_.add("teamId", united.asJson)
        .add("at", ReadAt(CareerId(other.account.id), 100, at).asJson))
      tactics <- career("getteamtactics", Some(registered.token), query).map(body[Vector[Tactic]])
      _ <- IO(assert(tactics.size == 1 && tactics.head.version == 1))
      change = SaveTacticMessage(WorldWrite(world, 0, "save"), other.account.id, united, SmokeData.proposalFor(tactics.head.copy(version = 2)))
      forbidden <- career("savetactic", Some(other.token), change.asJson)
      saved <- career("savetactic", Some(registered.token), change.asJson).map(body[WorldUpdate])
      replay <- career("savetactic", Some(registered.token), change.asJson.mapObject(_.remove("actor"))).map(body[WorldUpdate])
      _ <- IO(assert(forbidden._1 == 403 && saved == replay && saved.revision == 1))
      _ <- checkHistory(query, tactics.head, registered.token, other.token, world)
      retired <- account("getworld", registered.token, worldQuery)
      _ <- IO(assert(retired._1 == 404))
      added <- account("addseason", registered.token, Json.obj("write" -> WorldWrite(world, 1, "season").asJson,
        "season" -> season.asJson)).map(body[WorldUpdate])
      fixture = Json.obj("matchId" -> "first".asJson)
      scheduled <- account("schedulematch", registered.token, fixture.deepMerge(Json.obj(
        "write" -> WorldWrite(world, added.revision, "fixture").asJson, "seasonId" -> season.id.asJson,
        "home" -> united.asJson, "away" -> arsenal.asJson, "kickoff" -> at.asJson))).map(body[WorldUpdate])
      summary = fixture.mapObject(_.add("write", WorldWrite(world, scheduled.revision, "result").asJson))
      result <- account("resolvematchsummary", registered.token, summary).map(body[WorldUpdate])
      again <- account("resolvematchsummary", registered.token, summary).map(body[WorldUpdate])
      game <- account("getmatch", registered.token, fixture.deepMerge(worldQuery)).map(body[services.matches.objects.Match])
      _ <- IO(assert(result == again && game.state.isInstanceOf[services.matches.objects.MatchState.Finished]))
      _ <- checkUses(query, tactics.head, registered.token, other.token, scheduled.revision, game)
      wrongPassword <- open("login", credential.mapObject(_.add("password", "incorrect-password".asJson)))
      loggedIn <- open("login", credential).map(body[AccountSession])
      resumed <- career("resolverevision", Some(loggedIn.token), worldQuery).map(body[ReadAt])
      _ <- DeferredReadRegression.check(database, loggedIn, resumed, account("logout", loggedIn.token, Json.obj()).void)
      expired <- career("resolverevision", Some(loggedIn.token), worldQuery)
      _ <- IO(assert(denied._1 == 403 && wrongPassword._1 == 401 && expired._1 == 401 &&
        loggedIn.account == selected && resumed.worldId == world && resumed.revision == result.revision))
    yield ()
