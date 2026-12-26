package services.system

import cats.effect.{IO, IOApp}

object FootballBackendSmoke extends IOApp.Simple:
  def run: IO[Unit] =
    for
      _ <- IO.println("Unit tests")
      _ <- IO(BoundaryRegression.verify())
      _ <- IO(services.finance.BoardPolicyTest.main(Array.empty))
      _ <- IO(services.finance.SellerBriefTest.verify())
      _ <- IO(services.squad.RegistrationRulesTest.main(Array.empty))
      _ <- IO(services.squad.SquadNumbersTest.main(Array.empty))
      _ <- FootballUnitTests.run
      _ <- services.ai.AIRegression.run
      _ <- IO.println("Integration tests")
      _ <- FootballIntegrationTests.run
      _ <- IO.println("Read-only open-play rehearsal with GRF")
      _ <- PracticeSmoke.run
      _ <- IO.println("Full career with GRF")
      _ <- SmokeDatabase.use(CareerSmoke.run)
    yield ()
