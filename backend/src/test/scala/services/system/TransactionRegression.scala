package services.system

import cats.effect.{Deferred, IO, IOApp}
import java.sql.Connection
import scala.util.Using

object TransactionRegression extends IOApp.Simple:
  def run: IO[Unit] = SmokeDatabase.empty(verify)

  private def execute(c: Connection, sql: String): IO[Unit] = IO.blocking {
    Using.resource(c.createStatement())(_.executeUpdate(sql))
    ()
  }

  private[system] def verify(db: Database): IO[Unit] =
    def write(c: Connection) = execute(c, "INSERT INTO tx_probe VALUES (1)")
    def check(expected: Int, scenario: String) = db.run { c => IO.blocking {
      Using.resource(c.createStatement()) { stmt =>
        Using.resource(stmt.executeQuery("SELECT COUNT(*) FROM tx_probe")) { rows =>
          require(rows.next())
          assert(rows.getInt(1) == expected, scenario)
        }
      }
    }}
    for
      _ <- db.initialize(c =>
        execute(c, "CREATE TABLE tx_probe(n INTEGER)") *>
        execute(c, "CREATE TABLE parent(id INTEGER PRIMARY KEY)") *>
        execute(c, "CREATE TABLE child(p INTEGER REFERENCES parent(id) DEFERRABLE INITIALLY DEFERRED)"))
      result <- db.runTransaction(c => write(c).as[Either[String, Int]](Left("rejected")))
      _ <- IO(assert(result == Left("rejected")))
      _ <- check(0, "a rejected command committed changes")
      success <- db.runTransaction(c => write(c).as[Either[String, Int]](Right(1)))
      _ <- IO(assert(success == Right(1)))
      _ <- check(1, "success")
      failure <- db.runTransaction(c => write(c) *> IO.raiseError[Either[String, Int]](new Exception("abort"))).attempt
      _ <- IO(assert(failure.left.exists(_.getMessage == "abort")))
      _ <- check(1, "exception")
      ready <- Deferred[IO, Unit]
      fiber <- db.runTransaction(c => write(c) *> ready.complete(()) *> IO.never[Either[String, Int]]).start
      _ <- ready.get *> fiber.cancel
      _ <- check(1, "cancellation")
      fk <- db.runTransaction(c => write(c) *> execute(c, "INSERT INTO child VALUES (42)").as[Either[String, Int]](Right(2))).attempt
      _ <- IO(assert(fk.left.exists(_.getMessage.contains("FOREIGN KEY")), fk))
      _ <- check(1, "deferred constraint")
      _ <- IO.println("Transaction regression passed")
    yield ()
