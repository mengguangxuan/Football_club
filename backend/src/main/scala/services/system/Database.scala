package services.system

import cats.effect.{IO, Resource}
import java.nio.file.{Files, Path}
import java.sql.{Connection, DriverManager}
import org.sqlite.SQLiteConfig

private[system] final class Database(path: Path):
  private def open: Resource[IO, Connection] = Resource.fromAutoCloseable(IO.blocking {
    val config = new SQLiteConfig()
    config.setBusyTimeout(5000)
    config.setTransactionMode(SQLiteConfig.TransactionMode.IMMEDIATE)
    DriverManager.getConnection(s"jdbc:sqlite:$path", config.toProperties)
  })

  private[system] def initialize(init: Connection => IO[Unit]): IO[Unit] =
    IO.blocking(Files.createDirectories(path.toAbsolutePath.getParent)) *> open.use(init)

  private[system] def run[A](action: Connection => IO[A]): IO[A] =
    open.use { connection =>
      Resource.makeCase(IO.blocking(connection.setAutoCommit(false))) { (_, exit) =>
        exit match
          case Resource.ExitCase.Succeeded => IO.blocking(connection.commit())
          case _ => IO.blocking(connection.rollback())
      }.use(_ => action(connection))
    }
