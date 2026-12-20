package services.system

import cats.effect.{IO, Resource}
import java.nio.file.{Files, Path}
import java.sql.{Connection, DriverManager}
import org.sqlite.SQLiteConfig

private[system] final class Database(path: Path):
  private def open: Resource[IO, Connection] = Resource.fromAutoCloseable(IO.blocking {
    val config = new SQLiteConfig()
    config.enforceForeignKeys(true)
    config.setBusyTimeout(5000)
    config.setTransactionMode(SQLiteConfig.TransactionMode.IMMEDIATE)
    DriverManager.getConnection(s"jdbc:sqlite:$path", config.toProperties)
  })

  private[system] def initialize(init: Connection => IO[Unit]): IO[Unit] =
    IO.blocking(Files.createDirectories(path.toAbsolutePath.getParent)) *> open.use(init)

  /** The transaction owns the connection until the result has been classified.
    * Keep cancellation enabled for the business operation, never during commit/rollback.
    */
  private[system] def runTransaction[E, A](action: Connection => IO[Either[E, A]]): IO[Either[E, A]] =
    open.use { connection =>
      IO.uncancelable { poll =>
        val rollback = IO.blocking(connection.rollback())
        IO.blocking(connection.setAutoCommit(false)) *>
          poll(IO.defer(action(connection))).onCancel(rollback).flatMap {
            case rejected @ Left(_) => rollback.as(rejected)
            case accepted @ Right(_) => IO.blocking(connection.commit()).as(accepted)
          }.onError { case _ => rollback }
      }
    }

  private[system] def runRoute(action: Connection => IO[api.APIRoute.Result]): IO[(Int, io.circe.Json)] =
    runTransaction(action).map(_.fold(identity, value => 200 -> value))

  private[system] def run[A](action: Connection => IO[A])(using scala.util.NotGiven[A <:< Either[?, ?]]): IO[A] =
    runTransaction[Nothing, A](c => action(c).map(Right(_))).map(_.merge)
