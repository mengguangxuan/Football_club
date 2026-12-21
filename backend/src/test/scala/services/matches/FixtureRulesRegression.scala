package services.matches

import services.competition.objects.{CompetitionSeason, PointsRule, SeasonId}
import java.time.Instant
import services.career.objects.CareerError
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
    val fixture = Match(MatchId("first"), season.id, home, away, at, MatchState.Scheduled)
    assert(FixtureRules.validateSchedule(at, Vector(season), Vector.empty, fixture).isRight)
    assert(FixtureRules.validateSchedule(at, Vector(season), Vector.empty, fixture.copy(kickoff = season.endsAt)).isLeft)
    assert(FixtureRules.validateSchedule(at, Vector(season), Vector.empty, fixture.copy(away = home)).isLeft)
    val scheduled = Vector(fixture)
    assert(FixtureRules.validateSchedule(at, Vector(season), scheduled, fixture.copy(id = MatchId("clash"))).isLeft)
    assert(FixtureRules.validateSchedule(at, Vector(season), scheduled, fixture.copy(kickoff = at.plusSeconds(1))).isLeft)
    assert(FixtureRules.checkKickoff(at, fixture, false).isRight)
    assert(FixtureRules.checkKickoff(at.minusSeconds(1), fixture, false).isLeft)
    val finished = fixture.copy(state = MatchState.Finished(MatchResult(1, 0), None))
    assert(FixtureRules.checkKickoff(at, fixture, true).isLeft)
    assert(FixtureRules.checkKickoff(at, finished, false).left.exists(_.isInstanceOf[CareerError.InvalidState]))
