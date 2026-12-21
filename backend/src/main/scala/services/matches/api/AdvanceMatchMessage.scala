package services.matches.api

import cats.data.EitherT
import cats.effect.IO
import io.circe.{Decoder, Encoder, Json}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import io.circe.syntax.*
import java.sql.Connection
import services.career.objects.CareerError
import services.matches.tables.MatchReportTable.MatchReportTable
import services.matches.objects.MatchId
import services.career.objects.apiTypes.{WorldUpdate, WorldWrite}
import services.career.tables.WorldFrameTable.WorldFrameTable
import services.matches.tables.MatchPlaybackTable.MatchPlaybackTable
import services.matches.tables.MatchEngineStateTable.MatchEngineStateTable
import services.dressingroom.api.{PrepareTeamRelationshipsMessage, ReviewMatchParticipationMessage}
import services.matches.utils.{FixtureRules, ManagerMatchEngine}
import services.athlete.api.CalculateMatchFatigueMessage
import services.system.api.APIMessage
import services.matches.tables.MatchVersionTable.MatchVersionTable
import services.timeline.objects.ReadAt

final case class AdvanceMatchMessage(
  write: WorldWrite,
  matchId: MatchId,
  targetMs: Option[Int] = None,
  stopAtRestart: Option[Boolean] = None,
  confirmWindow: Option[Int] = None,
  recordPlayback: Option[Boolean] = None
) extends APIMessage[Either[CareerError, WorldUpdate]]:
  override def plan(connection: Connection): IO[Either[CareerError, WorldUpdate]] =
    val request = Json.obj(getClass.getSimpleName -> this.asJson)
    WorldFrameTable.writeChanges(connection, write, request) { state =>
      val at = ReadAt(write.worldId, write.expectedRevision, state.at)
      (for
        snapshot <- EitherT.liftF[IO, CareerError, Option[String]](MatchEngineStateTable.read(connection, write.worldId, matchId))
        fixture <- EitherT(GetMatchMessage(at, matchId).plan(connection))
        detail <- EitherT.fromEither[IO](FixtureRules.current(fixture))
        teams = Vector(fixture.home, fixture.away)
        result <- EitherT(ManagerMatchEngine.advance(write.worldId, state.seed, fixture, detail, snapshot,
            targetMs.getOrElse(5400000), stopAtRestart.contains(true), confirmWindow, recordPlayback.contains(true)))
        prepared <- EitherT.liftF(PrepareTeamRelationshipsMessage(state, teams).plan(connection))
        athletes <- if result.finished then
          EitherT(CalculateMatchFatigueMessage(prepared.athletes, result.appearances).plan(connection))
        else EitherT.rightT[IO, CareerError](prepared.athletes)
        updated = prepared.copy(athletes = athletes)
        review <- EitherT.liftF(ReviewMatchParticipationMessage(state, updated, result.fixture, at).plan(connection))
      yield Vector(review.copy(events = result.event +: review.events)) -> result
      ).value
    } { (revision, result) =>
      MatchVersionTable.append(connection, write.worldId, revision, Vector(result.fixture)) *>
        MatchEngineStateTable.save(connection, write.worldId, matchId, result.snapshot) *>
        MatchPlaybackTable.append(connection, write.worldId, matchId, revision, result.frames) *>
        result.report.fold(IO.unit) { (native, analysis) =>
          MatchReportTable.insert(connection, write.worldId, matchId, native, analysis(revision))
        }
    }

object AdvanceMatchMessage:
  given Encoder[AdvanceMatchMessage] = deriveEncoder
  given Decoder[AdvanceMatchMessage] = deriveDecoder
