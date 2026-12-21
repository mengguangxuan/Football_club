package services.matches.utils

import java.time.Instant
import services.competition.objects.CompetitionSeason
import services.career.objects.CareerError
import services.career.objects.CareerError.*
import services.matches.objects.{DetailedMatch, Match, MatchState}

private[matches] object FixtureRules:
  private[matches] def validateSchedule(at: Instant, seasons: Vector[CompetitionSeason], matches: Vector[Match], fixture: Match): Either[CareerError, Unit] =
    val Match(id, seasonId, home, away, kickoff, _) = fixture
    def requireThat(ok: Boolean, message: => String): Either[CareerError, Unit] =
      Either.cond(ok, (), InvalidInput(message))

    for
      _ <- requireThat(fixture.state == MatchState.Scheduled, "Expected a scheduled fixture")
      season <- seasons.find(_.id == seasonId).toRight(Missing("Season not found"))
      _ <- requireThat(id.value.trim.nonEmpty && !matches.exists(_.id == id), "Invalid or duplicate match ID")
      _ <- requireThat(home != away && season.teams.contains(home) && season.teams.contains(away), "Teams must be distinct season participants")
      _ <- requireThat(!kickoff.isBefore(at) && !kickoff.isBefore(season.startsAt) && kickoff.isBefore(season.endsAt), "Kickoff is outside the available season dates")
      _ <- requireThat(!matches.exists(m => m.kickoff == kickoff && Set(m.home, m.away).intersect(Set(home, away)).nonEmpty), "A team already plays at this kickoff")
    yield ()

  def checkKickoff(at: Instant, fixture: Match, playing: Boolean): Either[CareerError, Unit] =
    for
      _ <- Either.cond(fixture.state == MatchState.Scheduled && fixture.kickoff == at, (),
        InvalidState("Match must be scheduled at the current kickoff"))
      _ <- Either.cond(!playing, (),
        InvalidState("Finish the current match first"))
    yield ()

  private[matches] def current(fixture: Match): Either[CareerError, DetailedMatch] = fixture.state match
    case MatchState.Playing(detail) => Right(detail)
    case _ => Left(InvalidState("Match is not in progress"))
