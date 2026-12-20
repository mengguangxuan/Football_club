package services.system

import cats.effect.{IO, IOApp}

object FootballIntegrationTests extends IOApp.Simple:
  def run: IO[Unit] =
    for
      _ <- TransactionRegression.run
      _ <- RouteTransactionRegression.run
      _ <- SmokeDatabase.use(_.run(services.dressingroom.TacticalRegression.verify))
      _ <- SmokeDatabase.use(ArchivedAnalysisRegression.run)
      _ <- SmokeDatabase.use(AccountBackendSmoke.run)
    yield ()
