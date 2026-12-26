package services.system

import cats.effect.IO
import io.circe.{Decoder, Encoder}
import io.circe.syntax.*

private[system] final class SmokeRoutes(database: Database):
  private val routes = Main.careerMessages.map(route => route.name -> route).toMap

  def read[R: Decoder](name: String, fields: (String, io.circe.Json)*): IO[R] =
    send[io.circe.Json, R](name, io.circe.Json.obj(("worldId" -> SmokeData.world.asJson) +: fields*))

  def send[A: Encoder, R: Decoder](name: String, message: A): IO[R] =
    dispatch(name, message.asJson.noSpaces).map { case (status, json) =>
      assert(status == 200, s"$name returned $status: $json")
      json.as[R].fold(throw _, identity)
    }

  def reject[A: Encoder](name: String, message: A, expected: Int): IO[Unit] =
    dispatch(name, message.asJson.noSpaces).map { case (status, json) =>
      assert(status == expected, s"$name returned $status: $json")
    }

  private def dispatch(name: String, body: String): IO[(Int, io.circe.Json)] =
    val route = routes(name)
    route.prepare match
      case None => database.runRoute(route.run(body, _))
      case Some(prepare) =>
        database.runTransaction(prepare(body, _)).flatMap {
          case Left(error) => IO.pure(error)
          case Right(job) => job.flatMap(commit => database.runRoute(commit.run(body, _)))
        }
