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
import services.finance.api.SettleTransferMessage
import services.dressingroom.api.ClosePlayerRequestsMessage
import services.squad.objects.CoachControl
import services.matches.api.HasPlayingMatchMessage
import services.athlete.objects.AthleteId
import services.squad.objects.{SquadMembership, TeamId}
import services.squad.tables.SquadMembershipTable.SquadMembershipTable
import services.squad.tables.TeamVersionTable.TeamVersionTable
import services.squad.utils.{SquadNumbers, SquadRules}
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
      seller <- EitherT.fromOption[IO](current.headOption.map(_._2.teamId), CareerError.InvalidInput("球员未登记在队"))
      source <- EitherT(GetRegisteredSquadMessage(at, seller, at.instant).plan(c))
      buyer <- EitherT(GetRegisteredSquadMessage(at, teamId, at.instant).plan(c))
      buyerCoach = buyer.coach
      _ <- EitherT.cond[IO](source.coach.exists(_.control == CoachControl.Player) ||
        buyerCoach.exists(_.control == CoachControl.Player), (), CareerError.InvalidState("只能办理涉及执教球队的转会"))
      _ <- EitherT.cond[IO](source.members.size > 11, (), CareerError.InvalidState("原队需保留至少 11 名球员"))
      _ <- EitherT(SettleTransferMessage(step, athleteId, seller, teamId,
        buyerCoach.exists(_.control == CoachControl.Player)).plan(c))
      closed = current.map { (key, m) =>
        if m.startsAt == at.instant then (key, m, true)
        else (key, m.copy(endsAt = Some(at.instant)), false)
      }
      previous = source.shirtNumbers.find(_.athleteId == athleteId).map(_.number)
      number = SquadNumbers.incoming(teamId, athleteId, previous, buyer.shirtNumbers)
      incoming = SquadMembership(athleteId, teamId, at.instant, None, number)
      _ <- EitherT.liftF(SquadMembershipTable.append(c, step, closed :+ ((s"${step.at.revision}:0", incoming, false))))
      closedRequests <- EitherT(ClosePlayerRequestsMessage(step, seller, Some(athleteId)).plan(c))
    yield CareerEvent.AthleteTransferred(athleteId, teamId) +: closedRequests

object TransferAthleteMessage:
  given Encoder[TransferAthleteMessage] = deriveEncoder
  given Decoder[TransferAthleteMessage] = deriveDecoder
