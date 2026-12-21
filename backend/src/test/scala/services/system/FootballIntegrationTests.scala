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
      _ <- VersionedCoachTest.run
      _ <- VersionedTacticTest.run
      _ <- VersionedSeasonTest.run
      _ <- LegacyTacticFormatTest.run
      _ <- SmokeDatabase.use(_.run(services.dressingroom.TacticalRegression.verify))
      _ <- SmokeDatabase.use(MatchFatigueRegression.run)
      _ <- SmokeDatabase.use(ArchivedAnalysisRegression.run)
      _ <- SmokeDatabase.use(AccountBackendSmoke.run)
    yield ()
