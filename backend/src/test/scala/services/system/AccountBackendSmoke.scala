package services.system

import cats.effect.IO
import io.circe.{Decoder, Json}
import io.circe.syntax.*
import java.time.Instant
import services.career.objects.{CareerId, CareerSetup, CareerSnapshot, CompetitionSeason, ImportedOpening, PointsRule, SeasonId}
import services.squad.objects.{BoardAmbition, Coach, CoachAppointment, CoachControl, CoachId, Team, TeamId}
import services.accounts.objects.{Account, ClubLeague}
import services.accounts.objects.apiTypes.{AccountSession, ClubOption}
import services.accounts.routes.AccountRoutes
import services.accounts.tables.AccountTable.{AccountTable, AccountTableInitializer}
import services.accounts.tables.ClubCatalogTable.ClubCatalogTableInitializer
import services.accounts.tables.SessionTable.SessionTableInitializer
import services.career.api.CreateWorldMessage
import services.career.api.GetWorldMessage
import services.career.routes.CareerRoutes
import services.career.tables.OpeningTable.{OpeningTable, OpeningTableInitializer}

private[system] object AccountBackendSmoke:
  private val public = AccountRoutes.publicMessages.map(route => route.name -> route).toMap
  private val secured = AccountRoutes.signedInMessages.map(route => route.name -> route).toMap
  private val starts = CareerRoutes.signedInMessages.map(route => route.name -> route).toMap
  private val careers = CareerRoutes.apiMessages.map(route => route.name -> route).toMap

  private[system] def run(database: Database): IO[Unit] =
    def initialize = database.initialize(connection =>
      AccountTableInitializer.initialize(connection) *> SessionTableInitializer.initialize(connection) *>
        ClubCatalogTableInitializer.initialize(connection) *> OpeningTableInitializer.initialize(connection))

    def body[A: Decoder](response: (Int, Json)): A =
      assert(response._1 == 200, response.toString)
      response._2.as[A].fold(error => throw error, identity)

    def open(name: String, input: Json) =
      database.runRoute(connection => public(name).run(input.noSpaces, connection))
    def account(name: String, token: String, input: Json) =
      database.runRoute(connection => RouteAccess.signedIn(secured(name), input.noSpaces, Some(token), connection))
    def career(name: String, token: Option[String], input: Json) =
      database.runRoute(connection => RouteAccess.career(careers(name), input.noSpaces, token, connection))
    def startCareer(token: String) =
      val input = Json.obj("tactics" -> Json.arr())
      database.runRoute(connection => RouteAccess.signedIn(starts("startimportedcareer"), input.noSpaces, Some(token), connection))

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

    for
      _ <- initialize *> initialize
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
      worldQuery = GetWorldMessage(world, None).asJson
      anonymous <- career("getworld", None, worldQuery)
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
      other <- open("register", credential.mapObject(_.add("username", "coach_other".asJson))).map(body[AccountSession])
      _ <- database.run(connection => AccountTable.selectClub(connection, other.account.id, "barcelona", None))
      noOpening <- startCareer(other.token).map(body[Boolean])
      recovered <- account("chooseclub", other.token, choice).map(body[Account])
      _ <- IO(assert(!noOpening && recovered.clubId.contains("man-utd")))
      denied <- career("getworld", Some(other.token), worldQuery)
      wrongPassword <- open("login", credential.mapObject(_.add("password", "incorrect-password".asJson)))
      loggedIn <- open("login", credential).map(body[AccountSession])
      resumed <- career("getworld", Some(loggedIn.token), worldQuery).map(body[CareerSnapshot])
      _ <- account("logout", loggedIn.token, Json.obj())
      expired <- career("getworld", Some(loggedIn.token), worldQuery)
      _ <- IO(assert(denied._1 == 403 && wrongPassword._1 == 401 && expired._1 == 401 &&
        loggedIn.account == selected && resumed.state.appointments.head.teamId == united))
    yield ()
