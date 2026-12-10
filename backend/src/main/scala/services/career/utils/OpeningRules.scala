package services.career.utils

import cats.data.EitherT
import cats.effect.IO
import cats.syntax.all.*
import java.sql.Connection
import services.career.objects.{CareerError, CareerState, ImportedOpening}
import services.matches.api.PrepareFixturesMessage
import services.matches.objects.MatchState
import services.squad.api.GetSquadAtMessage

private[career] object OpeningRules:
  private[career] def assemble(connection: Connection, opening: ImportedOpening): IO[Either[CareerError, CareerState]] =
    val season = opening.season
    val setup = for
      _ <- WorldRules.requireThat(opening.id.trim.nonEmpty && season.teams.size == 20 &&
        opening.setup.teams.map(_.id).toSet == season.teams, "Premier League opening requires all 20 teams")
      _ <- WorldRules.requireThat(season.initialStandings.exists { rows =>
        rows.nonEmpty && rows.map(_.played).sum % 2 == 0 &&
          rows.map(_.played).sum / 2 + opening.fixtures.size == 380 &&
          rows.map(_.goalsFor).sum == rows.map(_.goalsAgainst).sum &&
          rows.map(_.won).sum == rows.map(_.lost).sum &&
          rows.forall(row => row.played + opening.fixtures.count(f => f.home == row.teamId || f.away == row.teamId) == 38)
      }, "Opening standings and remaining fixtures must account for the complete league season")
      _ <- WorldRules.requireThat(!opening.fixtures.exists(_.state != MatchState.Scheduled), "Opening fixtures must be upcoming")
      _ <- WorldRules.requireThat(opening.fixtures.map(f => f.home -> f.away).distinct.size == opening.fixtures.size, "Duplicate fixtures")
      state <- WorldRules.setup(opening.setup)
    yield state

    (for
      state <- EitherT.fromEither[IO](setup)
      rosters <- EitherT.liftF(season.teams.toVector.traverse(team => GetSquadAtMessage(state, team, state.at).plan(connection)))
      _ <- EitherT.fromEither[IO](WorldRules.requireThat(rosters.forall(_.members.size >= 11),
        "Opening requires a usable roster for every team"))
      initial <- EitherT.fromEither[IO](WorldRules.addSeason(state, season))
      schedule <- EitherT(PrepareFixturesMessage(initial, opening.fixtures).plan(connection))
      ready <- EitherT.liftF(WorldRules.initializeRelationships(connection, schedule))
    yield ready).value
