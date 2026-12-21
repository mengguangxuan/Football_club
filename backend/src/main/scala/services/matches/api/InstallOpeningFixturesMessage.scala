package services.matches.api

import cats.effect.IO
import java.sql.Connection
import services.career.objects.CareerError
import services.competition.objects.CompetitionSeason
import services.matches.objects.Match
import services.matches.tables.MatchVersionTable.MatchVersionTable
import services.system.api.APIMessage
import services.timeline.objects.ReadAt

final case class InstallOpeningFixturesMessage(at: ReadAt, season: CompetitionSeason, fixtures: Vector[Match])
    extends APIMessage[Either[CareerError, Unit]]:
  def plan(connection: Connection): IO[Either[CareerError, Unit]] =
    if at.revision != 0 then IO.pure(Left(CareerError.InvalidState("Expected opening revision")))
    else MatchVersionTable.hasFixtures(connection, at.worldId).flatMap {
      case true => IO.pure(Left(CareerError.Conflict("Schedule already installed")))
      case false => ValidateFixturesMessage(at.instant, season, fixtures).plan(connection).flatMap {
        case Left(error) => IO.pure(Left(error))
        case Right(_) => MatchVersionTable.append(connection, at.worldId, at.revision, fixtures).as(Right(()))
      }
    }
