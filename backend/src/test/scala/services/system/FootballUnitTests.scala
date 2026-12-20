package services.system

import cats.effect.{IO, IOApp}
import services.matches.{DirectScoringRegression, PassingRegression, PossessionRegression, TimelineRegression}
import services.matches.objects.*
import services.squad.objects.{AthleteId, TeamId}

object FootballUnitTests extends IOApp.Simple:
  private val home = TeamId("home")

  def run: IO[Unit] = IO {
    services.squad.AttributeRegression.verify()
    val player = AthleteId("passer")
    val frame = MatchFrame(MatchClock(0, 0, Some(0)), 0, 1,
      BallMotion(PitchPoint(50, 50), None, None, None), Vector(PlayerPosition(player, PitchPoint(12, 34))),
      phase = Some(PlayPhase.OpenPlay), engineStep = Some(0))
    services.dressingroom.TacticalRegression.verifyCodecs()
    services.matches.FixtureRulesRegression.verify()
    services.matches.FieldRegression.verify()
    TimelineRegression.verify(frame, home, player)
    PassingRegression.verify(frame)
    DirectScoringRegression.verify(frame)
    PossessionRegression.verify(frame)
  }
