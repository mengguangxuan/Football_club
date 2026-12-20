package services.system

import cats.effect.{IO, IOApp}
import io.circe.Decoder
import io.circe.generic.semiauto.deriveDecoder
import java.sql.Connection
import scala.util.Using
import services.career.objects.CareerError
import services.system.api.{APIMessage, APIRoute}

object RouteTransactionRegression extends IOApp.Simple:
  private final case class ProbeMessage(reject: Boolean) extends APIMessage[Either[CareerError, Int]]:
    def plan(connection: Connection): IO[Either[CareerError, Int]] = IO.blocking {
      Using.resource(connection.createStatement())(_.executeUpdate("INSERT INTO probe VALUES (1)"))
      Either.cond(!reject, 1, CareerError.Conflict("refused after insert"))
    }
  private given Decoder[ProbeMessage] = deriveDecoder

  def run: IO[Unit] = SmokeDatabase.empty { database =>
    val route = APIRoute[ProbeMessage, Int]
    def call(body: String) = database.runRoute(c => route.run(body, c))
    for
      _ <- database.initialize(c => IO.blocking {
        Using.resource(c.createStatement())(_.executeUpdate("CREATE TABLE probe (id INTEGER PRIMARY KEY)"))
        ()
      })
      invalid <- call("{}")
      refused <- call("""{"reject":true}""")
      saved <- call("""{"reject":false}""")
      _ <- IO {
        assert(invalid._1 == 400 && refused._1 == 409)
        assert(refused._2.hcursor.get[String]("message").contains("refused after insert"))
        assert(saved._1 == 200 && saved._2.as[Int].contains(1))
      }
    yield ()
  }
