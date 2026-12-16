package services.matches

import java.time.Instant
import services.career.objects.{CareerError, CareerState, CompetitionSeason, PointsRule, SeasonId}
import services.matches.objects.{Match, MatchId, MatchResult, MatchState}
import services.matches.utils.FixtureRules
import services.squad.objects.TeamId

object FixtureRulesRegression:
  def verify(): Unit =
    val at = Instant.EPOCH
    val home = TeamId("home")
    val away = TeamId("away")
    val season = CompetitionSeason(SeasonId("season"), "League", at, at.plusSeconds(3600),
      Set(home, away), PointsRule(3, 1, 0))
    val state = CareerState(at, 1, Vector.empty, Vector.empty, Vector.empty, Vector.empty, Vector.empty,
      Vector(season), Vector.empty, Vector.empty, Vector.empty, Vector.empty)
    val fixture = Match(MatchId("first"), season.id, home, away, at, MatchState.Scheduled)
    assert(FixtureRules.validateSchedule(state, fixture).isRight)
    assert(FixtureRules.validateSchedule(state, fixture.copy(kickoff = season.endsAt)).isLeft)
    assert(FixtureRules.validateSchedule(state, fixture.copy(away = home)).isLeft)
    val scheduled = state.copy(matches = Vector(fixture))
    assert(FixtureRules.validateSchedule(scheduled, fixture.copy(id = MatchId("clash"))).isLeft)
    assert(FixtureRules.validateSchedule(scheduled, fixture.copy(kickoff = at.plusSeconds(1))).isLeft)
    assert(FixtureRules.ready(scheduled, fixture.id) == Right(fixture))
    assert(FixtureRules.ready(scheduled.copy(at = at.minusSeconds(1)), fixture.id).isLeft)
    val finished = fixture.copy(state = MatchState.Finished(MatchResult(1, 0), None))
    val after = scheduled.copy(matches = Vector(finished))
    assert(FixtureRules.ready(after, fixture.id).left.exists(_.isInstanceOf[CareerError.InvalidState]))
