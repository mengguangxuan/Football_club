package services.matches.api

import cats.effect.IO
import java.sql.Connection
import services.career.objects.{CareerError, CareerState}
import services.matches.objects.Match
import services.matches.utils.MatchRules
import services.system.api.APIMessage

final case class PrepareFixturesMessage(state: CareerState, fixtures: Vector[Match])
  extends APIMessage[Either[CareerError, CareerState]]:
  override def plan(connection: Connection): IO[Either[CareerError, CareerState]] = IO.delay {
    fixtures.foldLeft(Right(state): Either[CareerError, CareerState]) { (result, fixture) =>
      result.flatMap(MatchRules.scheduleMatch(_, fixture.id, fixture.seasonId, fixture.home, fixture.away, fixture.kickoff))
    }
  }
