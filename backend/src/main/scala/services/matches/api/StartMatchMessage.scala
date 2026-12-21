package services.matches.api

import cats.data.EitherT
import cats.effect.IO
import io.circe.{Decoder, Encoder, Json}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import io.circe.syntax.*
import java.sql.Connection
import services.career.objects.{CareerError, CareerEvent}
import services.matches.objects.{MatchClock, MatchId, MatchSelection}
import services.career.objects.apiTypes.{CareerChange, WorldUpdate, WorldWrite}
import services.squad.api.GetSquadAtMessage
import services.matches.utils.{FixtureRules, LineupRules}
import services.career.tables.WorldFrameTable.WorldFrameTable
import services.system.api.APIMessage

final case class StartMatchMessage(
  write: WorldWrite,
  matchId: MatchId,
  home: MatchSelection,
  away: MatchSelection
) extends APIMessage[Either[CareerError, WorldUpdate]]:
  override def plan(connection: Connection): IO[Either[CareerError, WorldUpdate]] =
    val request = Json.obj(getClass.getSimpleName -> this.asJson)
    WorldFrameTable.writeSteps(connection, write, request) { state =>
      (for
        fixture <- EitherT.fromEither[IO](FixtureRules.ready(state.at, state.matches, matchId))
        homeRoster <- EitherT.liftF(GetSquadAtMessage(state.squads, state.appointments, state.athletes, fixture.home, state.at).plan(connection))
        awayRoster <- EitherT.liftF(GetSquadAtMessage(state.squads, state.appointments, state.athletes, fixture.away, state.at).plan(connection))
        clock = MatchClock(0, 0)
        homePlan <- EitherT.fromEither[IO](LineupRules.validatePlan(state.tactics, fixture.home, clock, home, homeRoster))
        awayPlan <- EitherT.fromEither[IO](LineupRules.validatePlan(state.tactics, fixture.away, clock, away, awayRoster))
        plans = Vector(homePlan, awayPlan)
        registered <- EitherT.fromEither[IO](LineupRules.registration(plans))
      yield
        val opened = LineupRules.start(fixture, plans, state.athletes.filter(a => registered(a.id)))
        val next = state.copy(matches = FixtureRules.replace(state.matches, opened))
        Vector(CareerChange(next, Vector(CareerEvent.MatchStarted(matchId))))
      ).value
    }

object StartMatchMessage:
  given Encoder[StartMatchMessage] = deriveEncoder
  given Decoder[StartMatchMessage] = deriveDecoder
