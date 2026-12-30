package services.system

import cats.data.EitherT
import cats.effect.{ExitCode, IO, IOApp}
import io.circe.Decoder
import io.circe.parser.decode
import java.nio.file.{Files, Path}
import services.athlete.api.{ImportInitialRatingsMessage, InitializeAthleteMessage}
import services.athlete.objects.apiTypes.RatingImport
import services.career.api.{ImportOpeningMessage, InitializeCareerMessage}
import services.career.objects.ImportedOpening
import services.squad.api.{ImportSquadsMessage, InitializeRecruitmentMessage}
import services.squad.objects.apiTypes.SquadImport

/** Local import only. Existing careers and their frozen registrations are untouched. */
object ImportRatedOpening extends IOApp:
  private def load[A: Decoder](file: String): IO[A] =
    IO.blocking(Files.readString(Path.of(file))).flatMap(raw => IO.fromEither(decode[A](raw)))

  def run(args: List[String]): IO[ExitCode] = args match
    case List(openingFile, squadsFile, ratingsFile) =>
      val db = new Database(Path.of(sys.env.getOrElse("FOOTBALL_DB_PATH", "data/football.sqlite3")))
      for
        opening <- load[ImportedOpening](openingFile)
        squads <- load[SquadImport](squadsFile)
        ratings <- load[RatingImport](ratingsFile)
        people = ratings.players.map(p => p.athleteId -> p).toMap
        ids = squads.squads.flatMap(_.players.map(_.athleteId)).toSet ++ opening.setup.athletes.map(_.id)
        _ <- IO.raiseUnless(ids == people.keySet && people.size == ratings.players.size &&
          squads.seasonStart == ratings.seasonStart &&
          opening.setup.athletes.forall(a => people(a.id).attributes == a.attributes))(
          new IllegalArgumentException("Rating snapshot does not match opening and recruitment rosters"))
        _ <- db.initialize(c => InitializeCareerMessage().plan(c) *> InitializeAthleteMessage().plan(c) *>
          InitializeRecruitmentMessage().plan(c))
        result <- db.runTransaction { c =>
          (for
            inserted <- EitherT(ImportOpeningMessage(opening).plan(c)).leftMap(_.toString)
            _ <- EitherT.cond[IO](inserted, (), "Opening already exists. No data changed.")
            count <- EitherT(ImportSquadsMessage(squads).plan(c))
            _ <- EitherT.cond[IO](count == squads.squads.size, (), "A newer roster exists")
            _ <- EitherT(ImportInitialRatingsMessage(opening.id, ratings).plan(c))
          yield count).value
        }
        code <- result match
          case Left(message) => IO.println(message).as(ExitCode.Error)
          case Right(count) => IO.println(s"Imported ${opening.id}, ${people.size} players, $count recruitment clubs").as(ExitCode.Success)
      yield code
    case _ => IO.println("Usage: ImportRatedOpening <opening.json> <squads.json> <ratings.json>").as(ExitCode.Error)
