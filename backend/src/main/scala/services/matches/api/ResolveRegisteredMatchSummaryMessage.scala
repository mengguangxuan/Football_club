package services.matches.api

import cats.data.EitherT
import cats.effect.IO
import io.circe.syntax.*
import java.sql.Connection
import services.athlete.api.GetAthletesMessage
import services.career.api.GetCareerMessage
import services.career.objects.{CareerError, CareerEvent}
import services.career.objects.apiTypes.{WorldUpdate, WorldWrite}
import services.matches.objects.{MatchId, MatchState}
import services.matches.tables.MatchVersionTable.MatchVersionTable
import services.matches.utils.{FixtureRules, SummaryRules}
import services.squad.api.GetRegisteredSquadMessage
import services.system.api.APIMessage
import services.timeline.api.{AppendEventsMessage, BeginOperationMessage, FinishOperationMessage, ReserveRevisionMessage}
import services.timeline.objects.{Operation, TimelineCommand}

/** Internal calendar command. A summary has no appearances, detailed report or replay. */
final case class ResolveRegisteredMatchSummaryMessage(write: WorldWrite, actor: String, matchId: MatchId)
    extends APIMessage[Either[CareerError, WorldUpdate]]:
  def plan(connection: Connection): IO[Either[CareerError, WorldUpdate]] =
    (for
      career <- EitherT(GetCareerMessage(write.worldId, actor).plan(connection))
      operation <- EitherT(BeginOperationMessage(write, actor, TimelineCommand.ResolveMatchSummary, matchId.asJson).plan(connection))
      receipt <- operation match
        case Operation.Replay(previous) => EitherT.rightT[IO, CareerError](previous)
        case op: Operation.Pending => resolve(connection, op, career.seed)
    yield receipt).value

  private def resolve(c: Connection, op: Operation.Pending, seed: Long): EitherT[IO, CareerError, WorldUpdate] =
    val at = op.base
    for
      current <- EitherT.liftF(MatchVersionTable.getAt(c, at, matchId))
      fixture <- EitherT.fromOption[IO](current, CareerError.Missing("Match not found"))
      playing <- EitherT.liftF(MatchVersionTable.hasPlaying(c, at))
      _ <- EitherT.fromEither[IO](FixtureRules.checkKickoff(at.instant, fixture, playing))
      home <- EitherT(GetRegisteredSquadMessage(at, fixture.home, at.instant).plan(c))
      away <- EitherT(GetRegisteredSquadMessage(at, fixture.away, at.instant).plan(c))
      athletes <- EitherT(GetAthletesMessage(at, home.available ++ away.available).plan(c))
      score = SummaryRules.simulateScore(seed, matchId, athletes, home, away)
      finished = fixture.copy(state = MatchState.Finished(score, None))
      step <- EitherT(ReserveRevisionMessage(op, at.instant).plan(c))
      _ <- EitherT.liftF(MatchVersionTable.append(c, step, Vector(finished)))
      _ <- EitherT(AppendEventsMessage(step, Vector(CareerEvent.MatchFinished(matchId))).plan(c))
      update <- EitherT(FinishOperationMessage(op).plan(c))
    yield update
