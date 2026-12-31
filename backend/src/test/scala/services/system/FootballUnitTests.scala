package services.system

import cats.effect.{IO, IOApp}
import services.matches.TimelineRegression
import services.matches.objects.*
import services.athlete.objects.AthleteId
import services.squad.objects.TeamId

object FootballUnitTests extends IOApp.Simple:
  private val home = TeamId("home")

  def run: IO[Unit] = IO {
    services.accounts.ListClubsTest.verify()
    services.athlete.AttributeRegression.verify()
    services.squad.DepthRulesTest.verify()
    services.matches.LineupBenchTest.verify()
    services.dressingroom.PlayerReplyTest.verify()
    val player = AthleteId("passer")
    val frame = MatchFrame(MatchClock(0, 0), PitchPoint(50, 50), Some(1.25),
      Vector(PlayerPosition(player, PitchPoint(12, 34))))
    services.tactics.TacticRulesTest.verify()
    services.matches.GrfTacticProtocolTest.verify()
    services.matches.GrfDirectiveTest.verify()
    services.tactics.TacticValueTest.verify()
    services.tactics.DirectiveTypesTest.verify()
    services.tactics.SituationTest.verify()
    services.tactics.TranslationTest.verify()
    services.matches.PlanAssignmentsTest.verify()
    services.matches.MatchPlanHistoryTest.verify()
    FormationPositionTest.verify()
    services.matches.FixtureRulesRegression.verify()
    TimelineRegression.verify(frame, home, player)
  } *> services.athlete.PositionSuitabilityTest.run *> services.tactics.TranslationTest.corrections
