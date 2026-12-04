package services.football.utils

import services.football.objects.*

private[football] object OpeningRules:
  private[football] def assemble(opening: ImportedOpening): Either[CareerError, CareerState] =
    val season = opening.season
    for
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
      _ <- WorldRules.requireThat(season.teams.forall { team =>
        state.squads.count(membership => membership.teamId == team &&
          WorldRules.active(membership.startsAt, membership.endsAt, state.at)) >= 11
      }, "Opening requires a usable roster for every team")
      initial <- WorldRules.addSeason(state, season)
      schedule <- opening.fixtures.foldLeft(Right(initial): Either[CareerError, CareerState]) { (result, fixture) =>
        result.flatMap(state => WorldRules.scheduleMatch(state, fixture.id, fixture.seasonId, fixture.home, fixture.away, fixture.kickoff))
      }
    yield schedule
