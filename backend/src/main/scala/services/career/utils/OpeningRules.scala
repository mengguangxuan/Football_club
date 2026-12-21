package services.career.utils

import cats.data.EitherT
import cats.effect.IO
import java.sql.Connection
import services.career.objects.{CareerError, ImportedOpening}
import services.competition.api.ValidateSeasonMessage
import services.matches.objects.MatchState
import services.squad.api.ValidateSquadRegistrationMessage
import services.athlete.api.ValidateAthletesMessage

private[career] object OpeningRules:
  private def requireThat(ok: Boolean, message: => String): Either[CareerError, Unit] =
    Either.cond(ok, (), CareerError.InvalidInput(message))

  def validate(opening: ImportedOpening): Either[CareerError, Unit] =
    val season = opening.season
    for
      _ <- requireThat(opening.id.trim.nonEmpty && season.teams.size == 20 &&
        opening.setup.teams.map(_.id).toSet == season.teams, "Premier League opening requires all 20 teams")
      _ <- requireThat(season.initialStandings.exists { rows =>
        rows.nonEmpty && rows.map(_.played).sum % 2 == 0 &&
          rows.map(_.played).sum / 2 + opening.fixtures.size == 380 &&
          rows.map(_.goalsFor).sum == rows.map(_.goalsAgainst).sum &&
          rows.map(_.won).sum == rows.map(_.lost).sum &&
          rows.forall(row => row.played + opening.fixtures.count(f => f.home == row.teamId || f.away == row.teamId) == 38)
      }, "Opening standings and remaining fixtures must account for the complete league season")
      _ <- requireThat(!opening.fixtures.exists(_.state != MatchState.Scheduled), "Opening fixtures must be upcoming")
      _ <- requireThat(opening.fixtures.map(f => f.home -> f.away).distinct.size == opening.fixtures.size, "Duplicate fixtures")
    yield ()

  private[career] def validateImport(connection: Connection, opening: ImportedOpening): IO[Either[CareerError, Unit]] =
    val season = opening.season
    val state = opening.setup
    (for
      _ <- EitherT.fromEither[IO](validate(opening))
      _ <- EitherT(ValidateAthletesMessage(state.athletes).plan(connection))
      _ <- EitherT(ValidateSquadRegistrationMessage(state.teams, state.coaches, state.squads, state.appointments,
        state.athletes.map(_.id).toSet, state.at).plan(connection))
      _ <- EitherT(ValidateSeasonMessage(season).plan(connection))
    yield ()).value
