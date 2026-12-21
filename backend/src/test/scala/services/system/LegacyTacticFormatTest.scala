package services.system

import cats.effect.{IO, IOApp}
import io.circe.syntax.*
import scala.util.Using
import services.career.api.GetWorldMessage
import services.career.routes.CareerRoutes
import SmokeData.*

object LegacyTacticFormatTest extends IOApp.Simple:
  def run: IO[Unit] = SmokeDatabase.use { db =>
    val route = CareerRoutes.apiMessages.find(_.name == "getworld").get
    val request = GetWorldMessage(world, None).asJson.noSpaces
    val legacy = """{"revision":0,"events":[],"state":{"at":"2026-08-01T09:00:00Z","seed":1,
      "athletes":[],"teams":[],"coaches":[],"squads":[],"appointments":[],"seasons":[],
      "tactics":[{"id":"old","version":1,"positions":[],"instructions":{"buildUp":"Wide"}}],
      "matches":[],"training":[],"conversations":[]}}"""
    for
      _ <- db.run(c => IO.blocking {
        Using.resource(c.prepareStatement(
          "INSERT INTO football_world_frames(world_id,revision,world_second,world_nano,payload) VALUES (?,0,0,0,?)")) { q =>
          q.setString(1, world.value)
          q.setString(2, legacy)
          q.executeUpdate()
        }
      })
      result <- db.runRoute(c => route.run(request, c))
      _ <- IO(assert(result._1 == 409 && result._2.hcursor.get[String]("message").exists(_.contains("战术格式")), result))
    yield ()
  }
