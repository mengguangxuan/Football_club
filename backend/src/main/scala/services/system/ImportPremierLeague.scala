package services.system

import cats.effect.{ExitCode, IO, IOApp}
import io.circe.parser.decode
import java.nio.file.{Files, Path}
import services.career.objects.ImportedOpening
import services.career.api.ImportOpeningMessage
import services.career.tables.OpeningTable.OpeningTableInitializer

object ImportPremierLeague extends IOApp:
  override def run(args: List[String]): IO[ExitCode] = args match
    case List(input) =>
      val database = new Database(Path.of(sys.env.getOrElse("FOOTBALL_DB_PATH", "data/football.sqlite3")))
      for
        json <- IO.blocking(Files.readString(Path.of(input)))
        opening <- IO.fromEither(decode[ImportedOpening](json))
        _ <- database.initialize(OpeningTableInitializer.initialize)
        result <- database.runTransaction(connection => ImportOpeningMessage(opening).plan(connection))
        status <- result match
          case Left(error) => IO.println(error.toString).as(ExitCode.Error)
          case Right(inserted) => IO.println(s"${if inserted then "Imported" else "Already imported"} ${opening.id}").as(ExitCode.Success)
      yield status
    case _ => IO.println("Usage: ImportPremierLeague <opening.json>").as(ExitCode.Error)
