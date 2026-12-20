package services.squad.api

import cats.data.EitherT
import cats.effect.IO
import io.circe.Json
import io.circe.syntax.*
import java.sql.Connection
import services.athlete.api.GetAthletesMessage
import services.career.api.GetCareerMessage
import services.career.objects.{CareerError, CareerEvent}
import services.career.objects.apiTypes.{WorldUpdate, WorldWrite}
import services.matches.api.HasPlayingMatchMessage
import services.squad.objects.{AthleteId, SquadMembership, TeamId}
import services.squad.tables.SquadMembershipTable.SquadMembershipTable
import services.squad.tables.TeamVersionTable.TeamVersionTable
import services.squad.utils.SquadRules
import services.system.api.APIMessage
import services.timeline.api.{AppendEventsMessage, BeginOperationMessage, FinishOperationMessage, ReserveRevisionMessage}
import services.timeline.objects.{Operation, TimelineCommand}

final case class TransferRegisteredAthleteMessage(write: WorldWrite, actor: String, athleteId: AthleteId, teamId: TeamId)
    extends APIMessage[Either[CareerError, WorldUpdate]]:
  def plan(connection: Connection): IO[Either[CareerError, WorldUpdate]] =
    val request = Json.obj("athleteId" -> athleteId.asJson, "teamId" -> teamId.asJson)
    (for
      _ <- EitherT(GetCareerMessage(write.worldId, actor).plan(connection))
      decision <- EitherT(BeginOperationMessage(write, actor, TimelineCommand.TransferAthlete, request).plan(connection))
      receipt <- decision match
        case Operation.Replay(previous) => EitherT.rightT[IO, CareerError](previous)
        case op: Operation.Pending => transfer(connection, op)
    yield receipt).value

  private def transfer(c: Connection, op: Operation.Pending): EitherT[IO, CareerError, WorldUpdate] =
    val at = op.base
    for
      _ <- EitherT(GetAthletesMessage(at, Set(athleteId)).plan(c))
      _ <- EitherT.fromOptionF(TeamVersionTable.getAt(c, at, teamId), CareerError.Missing("Unknown destination"))
      playing <- EitherT.liftF(HasPlayingMatchMessage(at).plan(c))
      _ <- EitherT.cond[IO](!playing, (), CareerError.InvalidState("Finish the current match first"))
      periods <- EitherT.liftF(SquadMembershipTable.periods(c, at, Right(athleteId)))
      current = periods.filter((_, m) => SquadRules.active(m.startsAt, m.endsAt, at.instant))
      _ <- EitherT.cond[IO](current.size <= 1 && !current.exists(_._2.teamId == teamId) &&
        !periods.exists(_._2.startsAt.isAfter(at.instant)), (), CareerError.InvalidInput("Conflicting membership"))
      step <- EitherT(ReserveRevisionMessage(op, at.instant).plan(c))
      closed = current.map { (key, m) =>
        if m.startsAt == at.instant then (key, m, true)
        else (key, m.copy(endsAt = Some(at.instant)), false)
      }
      incoming = SquadMembership(athleteId, teamId, at.instant, None)
      _ <- EitherT.liftF(SquadMembershipTable.append(c, step, closed :+ ((s"${step.at.revision}:0", incoming, false))))
      _ <- EitherT(AppendEventsMessage(step, Vector(CareerEvent.AthleteTransferred(athleteId, teamId))).plan(c))
      receipt <- EitherT(FinishOperationMessage(op).plan(c))
    yield receipt
