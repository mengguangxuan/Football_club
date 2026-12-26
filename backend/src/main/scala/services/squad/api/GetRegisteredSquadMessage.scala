package services.squad.api

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import cats.data.EitherT
import cats.effect.IO
import java.sql.Connection
import java.time.Instant
import services.athlete.api.GetAvailableAthletesMessage
import services.career.objects.CareerError
import services.squad.objects.TeamId
import services.squad.objects.apiTypes.SquadAt
import services.squad.tables.SquadMembershipTable.SquadMembershipTable
import services.squad.utils.{SquadNumbers, SquadRules}
import services.system.api.APIMessage
import services.timeline.objects.ReadAt

final case class GetRegisteredSquadMessage(at: ReadAt, teamId: TeamId, effectiveAt: Instant)
    extends APIMessage[Either[CareerError, SquadAt]]:
  def plan(connection: Connection): IO[Either[CareerError, SquadAt]] =
    (for
      coach <- EitherT(GetRegisteredCoachMessage(at, teamId, effectiveAt).plan(connection))
      periods <- EitherT.liftF(SquadMembershipTable.periods(connection, at, Left(teamId)))
      active = periods.map(_._2).filter(m => SquadRules.active(m.startsAt, m.endsAt, effectiveAt))
      members = active.map(_.athleteId).toSet
      available <- EitherT(GetAvailableAthletesMessage(at, members, effectiveAt).plan(connection))
    yield SquadAt(coach, members, available, SquadNumbers.current(teamId, active))).value

object GetRegisteredSquadMessage:
  given Encoder[GetRegisteredSquadMessage] = deriveEncoder
  given Decoder[GetRegisteredSquadMessage] = deriveDecoder
