package services.matches.api

import cats.data.EitherT
import cats.effect.IO
import io.circe.{Decoder, Encoder, Json}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import io.circe.syntax.*
import java.sql.Connection
import services.career.objects.{CareerError, CareerEvent}
import services.matches.objects.{MatchId, MatchState}
import services.career.objects.apiTypes.{CareerChange, WorldUpdate, WorldWrite}
import services.squad.api.GetSquadAtMessage
import services.matches.utils.{FixtureRules, SummaryRules}
import services.career.tables.WorldFrameTable.WorldFrameTable
import services.system.api.APIMessage
import services.matches.tables.MatchVersionTable.MatchVersionTable
import services.timeline.objects.ReadAt

final case class ResolveMatchSummaryMessage(
  write: WorldWrite,
  matchId: MatchId
) extends APIMessage[Either[CareerError, WorldUpdate]]:
  override def plan(connection: Connection): IO[Either[CareerError, WorldUpdate]] =
    val request = Json.obj(getClass.getSimpleName -> this.asJson)
    WorldFrameTable.writeChanges(connection, write, request) { state =>
      val at = ReadAt(write.worldId, write.expectedRevision, state.at)
      (for
        fixture <- EitherT(GetMatchMessage(at, matchId).plan(connection))
        playing <- EitherT.liftF(MatchVersionTable.hasPlaying(connection, at))
        _ <- EitherT.fromEither[IO](FixtureRules.checkKickoff(at.instant, fixture, playing))
        homeRoster <- EitherT.liftF(GetSquadAtMessage(state.squads, state.appointments, state.athletes, fixture.home, state.at).plan(connection))
        awayRoster <- EitherT.liftF(GetSquadAtMessage(state.squads, state.appointments, state.athletes, fixture.away, state.at).plan(connection))
      yield
        val result = SummaryRules.simulateScore(state.seed, matchId, state.athletes, homeRoster, awayRoster)
        val finished = fixture.copy(state = MatchState.Finished(result, None))
        Vector(CareerChange(state, Vector(CareerEvent.MatchFinished(matchId)))) -> finished
      ).value
    } { (revision, fixture) =>
      MatchVersionTable.append(connection, write.worldId, revision, Vector(fixture))
    }

object ResolveMatchSummaryMessage:
  given Encoder[ResolveMatchSummaryMessage] = deriveEncoder
  given Decoder[ResolveMatchSummaryMessage] = deriveDecoder
