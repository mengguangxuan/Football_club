package services.matches.api

import cats.data.EitherT
import cats.effect.IO
import io.circe.{Decoder, Encoder, Json}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import io.circe.syntax.*
import java.sql.Connection
import services.career.objects.{CareerError, CareerEvent, CareerState}
import services.matches.tables.MatchReportTable.MatchReportTable
import services.matches.objects.{ManagerPhase, LineupStatus, MatchId, MatchState, Player}
import services.career.objects.apiTypes.{WorldUpdate, WorldWrite}
import services.career.tables.WorldFrameTable.WorldFrameTable
import services.matches.tables.MatchEngineStateTable.MatchEngineStateTable
import services.dressingroom.api.{PrepareTeamRelationshipsMessage, ReviewMatchParticipationMessage}
import services.matches.utils.{FixtureRules, ManagerMatchEngine, MatchFitness, MatchParticipation}
import services.athlete.objects.AthleteId
import services.system.api.APIMessage

final case class AdvanceMatchMessage(
  write: WorldWrite,
  matchId: MatchId,
  targetMs: Option[Int] = None,
  stopAtRestart: Option[Boolean] = None,
  confirmWindow: Option[Int] = None
) extends APIMessage[Either[CareerError, WorldUpdate]]:
  override def plan(connection: Connection): IO[Either[CareerError, WorldUpdate]] =
    val request = Json.obj(getClass.getSimpleName -> this.asJson)
    WorldFrameTable.writeChanges(connection, write, request) { state =>
      (for
        snapshot <- EitherT.liftF[IO, CareerError, Option[String]](MatchEngineStateTable.read(connection, write.worldId, matchId))
        fixture <- EitherT.fromEither[IO](FixtureRules.find(state.matches, matchId))
        detail <- EitherT.fromEither[IO](FixtureRules.current(fixture))
        _ <- EitherT.cond[IO](detail.manager.isDefined, (), CareerError.InvalidState("旧版比赛仅支持查看。"))
        teams = Vector(fixture.home, fixture.away)
        prepared <- EitherT.liftF(PrepareTeamRelationshipsMessage(state, teams).plan(connection))
        result <- EitherT(ManagerMatchEngine.advance(write.worldId, prepared.seed, fixture, detail, snapshot,
            targetMs.getOrElse(5400000), stopAtRestart.contains(true), confirmWindow))
        (stepped, saved, report) = result
        played = teams.flatMap(team => MatchParticipation.players(matchId, stepped, team))
          .filter(p => p.status != LineupStatus.Substitute)
          .map(player => player.athleteId -> player).toMap
        recorded = stepped.copy(appearances = played.keySet)
        finished = recorded.manager.exists(_.phase == ManagerPhase.FullTime)
        next = if finished then MatchState.Finished(recorded.score, Some(recorded)) else MatchState.Playing(recorded)
        settled = fixture.copy(state = next)
        updated = prepared.copy(matches = FixtureRules.replace(prepared.matches, settled))
        after = if finished then applyFatigue(updated, played) else updated
        review <- EitherT.liftF(ReviewMatchParticipationMessage(state, after, settled).plan(connection))
      yield
        val event = if finished then CareerEvent.MatchFinished(matchId) else CareerEvent.MatchChanged(matchId)
        Vector(review.copy(events = event +: review.events)) -> (saved, report)
      ).value
    } { (revision, extra) =>
      val (snapshot, report) = extra
      MatchEngineStateTable.save(connection, write.worldId, matchId, snapshot) *>
        report.fold(IO.unit) { (native, analysis) =>
          MatchReportTable.insert(connection, write.worldId, matchId, native, analysis(revision))
        }
    }

  private def applyFatigue(state: CareerState, played: Map[AthleteId, Player]): CareerState =
    state.copy(athletes = state.athletes.map { player =>
      played.get(player.id).fold(player) { appearance =>
        val remaining = MatchFitness.after(player.condition.fitness, appearance.started)
        player.copy(condition = player.condition.copy(fitness = remaining))
      }
    })

object AdvanceMatchMessage:
  given Encoder[AdvanceMatchMessage] = deriveEncoder
  given Decoder[AdvanceMatchMessage] = deriveDecoder
