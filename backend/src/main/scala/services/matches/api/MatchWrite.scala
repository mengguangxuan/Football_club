package services.matches.api

import cats.data.EitherT
import cats.effect.IO
import io.circe.Json
import java.sql.Connection
import services.athlete.api.{ApplyMatchFatigueMessage, GetAthletesMessage}
import services.athlete.objects.{Athlete, AthleteId}
import services.career.api.{GetCareerMessage, WriteMatchFrameMessage}
import services.career.objects.{CareerError, CareerEvent}
import services.career.objects.apiTypes.{WorldUpdate, WorldWrite}
import services.matches.objects.*
import services.matches.tables.MatchVersionTable.MatchVersionTable
import services.matches.utils.FixtureRules
import services.squad.api.{GetRegisteredCoachMessage, GetRegisteredSquadMessage}
import services.squad.objects.TeamId
import services.squad.objects.apiTypes.SquadAt
import services.system.api.APIMessage
import services.timeline.api.{AppendEventsMessage, BeginOperationMessage, FinishOperationMessage, ReserveRevisionMessage}
import services.timeline.objects.{Operation, ReadAt, TimelineCommand}

trait MatchWrite extends APIMessage[Either[CareerError, WorldUpdate]]:
  import MatchWrite.*

  def write: WorldWrite
  def matchId: MatchId
  private[matches] def command: TimelineCommand
  private[matches] def payload: Json
  private[matches] def operationKey: Json
  private[matches] def play(ctx: Context): Check[Change]

  final def plan(c: Connection): IO[Either[CareerError, WorldUpdate]] =
    val request = Json.obj(getClass.getSimpleName -> payload)
    WriteMatchFrameMessage(this, request).plan(c)

  /** The frame writer has checked the operation key and locked exactly one next revision. */
  final def forFrame(input: WriteMatchFrameMessage.Input): APIMessage[Either[CareerError, WriteMatchFrameMessage.Result]] =
    new APIMessage[Either[CareerError, WriteMatchFrameMessage.Result]]:
      def plan(c: Connection): IO[Either[CareerError, WriteMatchFrameMessage.Result]] =
        val ctx = Context(c, input.at, input.seed, input.fixture, Some(input))
        (for
          _ <- EitherT.cond[IO](input.at.worldId == write.worldId && input.at.revision == write.expectedRevision &&
            input.fixture.id == matchId, (), CareerError.InvalidState("Mismatched match frame"))
          change <- play(ctx)
          _ <- EitherT.liftF(persist(c, input.revision, change))
        yield WriteMatchFrameMessage.Result(change.fixture, change.event)).value

  /** Bind trusted identity outside the HTTP codec. Only the independent timeline uses this transaction. */
  final def forActor(actor: String): APIMessage[Either[CareerError, WorldUpdate]] =
    new APIMessage[Either[CareerError, WorldUpdate]]:
      def plan(c: Connection): IO[Either[CareerError, WorldUpdate]] =
        (for
          career <- EitherT(GetCareerMessage(write.worldId, actor).plan(c))
          operation <- EitherT(BeginOperationMessage(write, actor, command, operationKey).plan(c))
          receipt <- operation match
            case Operation.Replay(previous) => EitherT.rightT[IO, CareerError](previous)
            case op: Operation.Pending => commit(c, op, career.seed)
        yield receipt).value

  private def commit(c: Connection, op: Operation.Pending, seed: Long): Check[WorldUpdate] =
    val at = op.base
    for
      fixture <- EitherT(GetMatchMessage(at, matchId).plan(c))
      change <- play(Context(c, at, seed, fixture, None))
      step <- EitherT(ReserveRevisionMessage(op, at.instant).plan(c))
      _ <- EitherT.liftF(persist(c, step.at.revision, change))
      _ <- if command == TimelineCommand.AdvanceMatch && change.fixture.state.isInstanceOf[MatchState.Finished] then
        EitherT(ApplyMatchFatigueMessage(step, matchId).plan(c))
      else EitherT.rightT[IO, CareerError](())
      _ <- EitherT(AppendEventsMessage(step, Vector(change.event)).plan(c))
      receipt <- EitherT(FinishOperationMessage(op).plan(c))
    yield receipt

  private def persist(c: Connection, revision: Long, change: Change): IO[Unit] =
    MatchVersionTable.append(c, write.worldId, revision, Vector(change.fixture)) *> change.save(revision)

private[matches] object MatchWrite:
  type Check[A] = EitherT[IO, CareerError, A]
  final case class Change(fixture: Match, event: CareerEvent, save: Long => IO[Unit] = _ => IO.unit)

  final case class Context(c: Connection, at: ReadAt, seed: Long, fixture: Match, frame: Option[WriteMatchFrameMessage.Input]):
    def requiresManager: Boolean = frame.isEmpty

    def kickoff: Check[Unit] =
      EitherT(MatchVersionTable.hasPlaying(c, at).map(FixtureRules.checkKickoff(at.instant, fixture, _)))

    def squad(team: TeamId): Check[SquadAt] = frame match
      case Some(input) => EitherT.fromOption[IO](input.squads.get(team), CareerError.Missing("Team not playing"))
      case None => EitherT(GetRegisteredSquadMessage(at, team, at.instant).plan(c))

    def matchSquad(team: TeamId, detail: DetailedMatch): Check[SquadAt] = frame match
      case Some(_) => squad(team)
      case None =>
        val registered = detail.players.iterator.filter(_.teamId == team).map(_.athleteId).toSet
        EitherT(GetRegisteredCoachMessage(at, team, at.instant).plan(c)).map(SquadAt(_, registered, registered))

    def athletes(ids: Set[AthleteId]): Check[Vector[Athlete]] = frame match
      case Some(input) => EitherT.rightT(input.athletes.filter(a => ids(a.id)))
      case None => EitherT(GetAthletesMessage(at, ids).plan(c))

    def tactics(team: TeamId, selection: MatchSelection): Check[Vector[Tactic]] = frame match
      case Some(input) => EitherT.rightT(input.tactics)
      case None => EitherT(GetTacticMessage(at, team, selection.tacticId, selection.tacticVersion).plan(c)).map(Vector(_))
