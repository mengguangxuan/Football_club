package services.system

import cats.effect.{IO, IOApp}

object FootballBackendSmoke extends IOApp.Simple:
  def run: IO[Unit] =
    for
      _ <- IO.println("Unit tests")
      _ <- IO(BoundaryRegression.verify())
      _ <- FootballUnitTests.run
      _ <- IO.println("Integration tests")
      _ <- FootballIntegrationTests.run
      _ <- IO.println("Full career with GRF")
      _ <- SmokeDatabase.use(CareerSmoke.run)
    yield ()
