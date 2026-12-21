package services.matches.api

import cats.effect.IO
import java.sql.Connection
import java.time.Instant
import services.career.objects.CareerError
import services.competition.objects.CompetitionSeason
import services.matches.objects.Match
import services.matches.utils.FixtureRules
import services.system.api.APIMessage

final case class ValidateFixturesMessage(at: Instant, season: CompetitionSeason, fixtures: Vector[Match])
    extends APIMessage[Either[CareerError, Unit]]:
  def plan(connection: Connection): IO[Either[CareerError, Unit]] = IO.delay {
    fixtures.foldLeft[Either[CareerError, Vector[Match]]](Right(Vector.empty)) { (acc, fixture) =>
      acc.flatMap(previous => FixtureRules.validateSchedule(at, Vector(season), previous, fixture).map(_ => previous :+ fixture))
    }.map(_ => ())
  }
