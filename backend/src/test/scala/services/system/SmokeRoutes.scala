package services.system

import cats.effect.IO
import io.circe.{Decoder, Encoder}
import io.circe.syntax.*
import services.career.routes.CareerRoutes
import services.dressingroom.routes.DressingRoomRoutes
import services.matches.routes.MatchRoutes
import services.squad.routes.SquadRoutes
import services.training.routes.TrainingRoutes

private[system] final class SmokeRoutes(database: Database):
  private val routes = (CareerRoutes.apiMessages ++ MatchRoutes.apiMessages ++ TrainingRoutes.apiMessages ++
    DressingRoomRoutes.apiMessages ++ SquadRoutes.apiMessages).map(route => route.name -> route).toMap

  def send[A: Encoder, R: Decoder](name: String, message: A): IO[R] =
    database.runRoute(connection => routes(name).run(message.asJson.noSpaces, connection)).map { case (status, json) =>
      assert(status == 200, s"$name returned $status: $json")
      json.as[R].fold(throw _, identity)
    }

  def reject[A: Encoder](name: String, message: A, expected: Int): IO[Unit] =
    database.runRoute(connection => routes(name).run(message.asJson.noSpaces, connection)).map { case (status, json) =>
      assert(status == expected, s"$name returned $status: $json")
    }
