package services.system

import cats.effect.{IO, IOApp}

object FootballIntegrationTests extends IOApp.Simple:
  def run: IO[Unit] =
    for
      _ <- TransactionRegression.run
      _ <- RouteTransactionRegression.run
      _ <- services.timeline.TimelineTableTest.run
      _ <- TimelineRegression.run
      _ <- services.matches.PlayingMatchTest.run
      _ <- VersionedCareerSmoke.run
      _ <- FinanceRegression.run
      _ <- ActivityTimeRegression.run
      _ <- VersionedCoachTest.run
      _ <- TacticServiceTest.run
      _ <- CoachApiTest.run
      _ <- VersionedTacticTest.run
      _ <- VersionedSeasonTest.run
      _ <- TrainingRevisionTest.run
      _ <- ReplayStorageRegression.rejectLegacy
      _ <- services.dressingroom.TacticalRegression.verify
      _ <- SmokeDatabase.use(MatchFatigueRegression.run)
      _ <- SmokeDatabase.use(AccountBackendSmoke.run)
    yield ()
