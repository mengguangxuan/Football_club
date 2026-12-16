package services.matches.api

import cats.effect.IO
import java.sql.Connection
import services.career.objects.{CareerError, CareerState}
import services.matches.objects.{Match, MatchState}
import services.matches.utils.FixtureRules
import services.system.api.APIMessage

final case class PrepareFixturesMessage(state: CareerState, fixtures: Vector[Match])
  extends APIMessage[Either[CareerError, CareerState]]:
  override def plan(connection: Connection): IO[Either[CareerError, CareerState]] = IO.delay {
    fixtures.foldLeft(Right(state): Either[CareerError, CareerState]) { (result, fixture) =>
      for
        current <- result
        _ <- FixtureRules.validateSchedule(current, fixture)
      yield current.copy(matches = current.matches :+ fixture.copy(state = MatchState.Scheduled))
    }
  }
