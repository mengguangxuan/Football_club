package services.system

import cats.effect.IO
import io.circe.Json
import io.circe.syntax.*
import scala.util.Using
import services.career.api.GetWorldMessage
import services.career.objects.{CareerId, CareerSnapshot, CareerState}
import services.career.objects.apiTypes.WorldWrite
import services.matches.objects.*
import services.matches.api.{AdvanceMatchMessage, GetMatchMessage, GetMatchReportMessage}
import SmokeData.*

private[system] object ArchivedAnalysisRegression:
  def run(database: Database): IO[Unit] =
    val routes = new SmokeRoutes(database)
    val id = CareerId("archived-analysis")
    val game = Match(fixture, season, home, away, kickoff, MatchState.Scheduled)
    val state = CareerState(kickoff, 91, athletes, setup.teams, setup.coaches, setup.squads, setup.appointments,
      Vector.empty, Vector(tactic), Vector.empty, Vector.empty)
    val legacy = Json.obj("Playing" -> Json.obj("detail" -> Json.obj("manager" -> Json.Null, "frames" -> Json.arr())))
    val payload = CareerSnapshot(0, Vector.empty, state).asJson.hcursor.downField("state")
      .withFocus(_.mapObject(_.add("matches", Json.arr(game.asJson.mapObject(_.add("state", legacy)))))).top.get.noSpaces
    for
      _ <- database.run { connection => IO.blocking {
        Using.resource(connection.prepareStatement(
          "INSERT INTO football_world_frames(world_id,revision,world_second,world_nano,payload) VALUES (?,0,0,0,?)")) { q =>
          q.setString(1, id.value)
          q.setString(2, payload)
          q.executeUpdate()
        }
      }}
      failed <- database.runTransaction(GetWorldMessage(id, None).plan)
      _ <- IO(assert(failed == Left(services.career.objects.CareerError.InvalidState(DetailedMatch.incompatible))))
      _ <- routes.reject("getworld", GetWorldMessage(id, None), 409)
      _ <- routes.reject("getmatch", GetMatchMessage(id, fixture, None), 409)
      _ <- routes.reject("getmatchreport", GetMatchReportMessage(id, fixture), 409)
      _ <- routes.reject("advancematch", AdvanceMatchMessage(WorldWrite(id, 0, "advance"), fixture), 409)
    yield ()
