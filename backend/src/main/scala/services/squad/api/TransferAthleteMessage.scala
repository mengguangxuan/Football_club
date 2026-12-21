package services.squad.api

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import cats.data.EitherT
import cats.effect.IO
import io.circe.Json
import io.circe.syntax.*
import java.sql.Connection
import services.athlete.api.GetAthletesMessage
import services.career.objects.{CareerError, CareerEvent}
import services.career.objects.apiTypes.WorldWrite
import services.matches.api.HasPlayingMatchMessage
import services.athlete.objects.AthleteId
import services.squad.objects.{SquadMembership, TeamId}
import services.squad.tables.SquadMembershipTable.SquadMembershipTable
import services.squad.tables.TeamVersionTable.TeamVersionTable
import services.squad.utils.SquadRules
import services.timeline.api.TimelineWrite
import services.timeline.objects.{TimelineCommand, WriteStep}

final case class TransferAthleteMessage(write: WorldWrite, actor: String, athleteId: AthleteId, teamId: TeamId)
    extends TimelineWrite:
  protected def command = TimelineCommand.TransferAthlete
  protected def operationKey = Json.obj("athleteId" -> athleteId.asJson, "teamId" -> teamId.asJson)
  protected def execute(c: Connection, step: WriteStep, seed: Long): EitherT[IO, CareerError, Vector[CareerEvent]] =
    val at = step.base
    for
      _ <- EitherT(GetAthletesMessage(at, Set(athleteId)).plan(c))
      _ <- EitherT.fromOptionF(TeamVersionTable.getAt(c, at, teamId), CareerError.Missing("Unknown destination"))
      playing <- EitherT.liftF(HasPlayingMatchMessage(at).plan(c))
      _ <- EitherT.cond[IO](!playing, (), CareerError.InvalidState("Finish the current match first"))
      periods <- EitherT.liftF(SquadMembershipTable.periods(c, at, Right(athleteId)))
      current = periods.filter((_, m) => SquadRules.active(m.startsAt, m.endsAt, at.instant))
      _ <- EitherT.fromEither[IO](SquadRules.checkTransfer(periods.map(_._2), teamId, at.instant))
      closed = current.map { (key, m) =>
        if m.startsAt == at.instant then (key, m, true)
        else (key, m.copy(endsAt = Some(at.instant)), false)
      }
      incoming = SquadMembership(athleteId, teamId, at.instant, None)
      _ <- EitherT.liftF(SquadMembershipTable.append(c, step, closed :+ ((s"${step.at.revision}:0", incoming, false))))
    yield Vector(CareerEvent.AthleteTransferred(athleteId, teamId))

object TransferAthleteMessage:
  given Encoder[TransferAthleteMessage] = deriveEncoder
  given Decoder[TransferAthleteMessage] = deriveDecoder
