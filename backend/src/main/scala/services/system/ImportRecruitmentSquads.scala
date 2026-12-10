package services.system

import cats.effect.{ExitCode, IO, IOApp}
import io.circe.parser.decode
import java.nio.file.{Files, Path}
import services.squad.api.ImportRecruitmentSquadsMessage
import services.squad.objects.RecruitmentImport
import services.squad.tables.RecruitmentClubTable.RecruitmentClubTableInitializer
import services.squad.tables.RecruitmentRosterTable.RecruitmentRosterTableInitializer

object ImportRecruitmentSquads extends IOApp:
  override def run(args: List[String]): IO[ExitCode] = args match
    case List(input) =>
      val database = new Database(Path.of(sys.env.getOrElse("FOOTBALL_DB_PATH", "data/football.sqlite3")))
      for
        json <- IO.blocking(Files.readString(Path.of(input)))
        snapshot <- IO.fromEither(decode[RecruitmentImport](json))
        _ <- database.initialize(connection =>
          RecruitmentClubTableInitializer.initialize(connection) *> RecruitmentRosterTableInitializer.initialize(connection))
        result <- database.run(connection => ImportRecruitmentSquadsMessage(snapshot).plan(connection))
        status <- result match
          case Left(error) => IO.println(error).as(ExitCode.Error)
          case Right(count) => IO.println(s"Imported recruitment rosters for $count clubs").as(ExitCode.Success)
      yield status
    case _ => IO.println("Usage: ImportRecruitmentSquads <squads.json>").as(ExitCode.Error)
