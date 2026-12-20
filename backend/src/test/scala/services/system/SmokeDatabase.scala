package services.system

import cats.effect.{IO, Resource}
import services.career.api.InitializeCareerMessage
import services.matches.api.InitializeMatchesMessage
import java.nio.file.{Files, Path}

private[system] object SmokeDatabase:
  def use(test: Database => IO[Unit]): IO[Unit] =
    empty(database => database.initialize(c => InitializeCareerMessage.plan(c) *> InitializeMatchesMessage.plan(c)) *> test(database))

  def empty(test: Database => IO[Unit]): IO[Unit] =
    val databaseFile = Resource.make(IO.blocking {
      // sbt may use a fresh class loader for each runMain in the same JVM.
      Class.forName("org.sqlite.JDBC")
      val target = Files.createDirectories(Path.of("target"))
      Files.createTempFile(target, "football-smoke-", ".sqlite3")
    })(path => IO.blocking(Files.deleteIfExists(path)).void)
    databaseFile.use { path =>
      val database = new Database(path)
      test(database)
    }
