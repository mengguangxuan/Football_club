package services.matches.utils

import services.career.objects.{CareerError, CareerState}
import services.career.objects.CareerError.*
import services.matches.objects.{DetailedMatch, Match, MatchId, MatchState}

private[matches] object FixtureRules:
  private[matches] def validateSchedule(state: CareerState, fixture: Match): Either[CareerError, Unit] =
    val Match(id, seasonId, home, away, kickoff, _) = fixture
    def requireThat(ok: Boolean, message: => String): Either[CareerError, Unit] =
      Either.cond(ok, (), InvalidInput(message))

    for
      season <- state.seasons.find(_.id == seasonId).toRight(Missing("Season not found"))
      _ <- requireThat(id.value.trim.nonEmpty && !state.matches.exists(_.id == id), "Invalid or duplicate match ID")
      _ <- requireThat(home != away && season.teams.contains(home) && season.teams.contains(away), "Teams must be distinct season participants")
      _ <- requireThat(!kickoff.isBefore(state.at) && !kickoff.isBefore(season.startsAt) && kickoff.isBefore(season.endsAt), "Kickoff is outside the available season dates")
      _ <- requireThat(!state.matches.exists(m => m.kickoff == kickoff && Set(m.home, m.away).intersect(Set(home, away)).nonEmpty), "A team already plays at this kickoff")
    yield ()

  private[matches] def find(state: CareerState, id: MatchId): Either[CareerError, Match] =
    state.matches.find(_.id == id).toRight(Missing("Match not found"))

  private[matches] def ready(state: CareerState, id: MatchId): Either[CareerError, Match] =
    for
      fixture <- find(state, id)
      _ <- Either.cond(fixture.state == MatchState.Scheduled && fixture.kickoff == state.at, (),
        InvalidState("Match must be scheduled at the current kickoff"))
      _ <- Either.cond(!state.matches.exists(_.state.isInstanceOf[MatchState.Playing]), (),
        InvalidState("Finish the current match first"))
    yield fixture

  private[matches] def current(fixture: Match): Either[CareerError, DetailedMatch] = fixture.state match
    case MatchState.Playing(detail) => Right(detail)
    case _ => Left(InvalidState("Match is not in progress"))

  private[matches] def replace(state: CareerState, fixture: Match): CareerState =
    state.copy(matches = state.matches.map(m => if m.id == fixture.id then fixture else m))
