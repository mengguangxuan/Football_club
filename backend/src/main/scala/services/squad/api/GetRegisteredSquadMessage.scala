package services.squad.api

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import cats.data.EitherT
import cats.effect.IO
import java.sql.Connection
import java.time.Instant
import services.athlete.api.GetAvailableAthletesMessage
import services.athlete.objects.Athlete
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
    withPlayers(connection).map(_.map(_._1))

  private[squad] def withPlayers(connection: Connection): IO[Either[CareerError, (SquadAt, Vector[Athlete])]] =
    (for
      coach <- EitherT(GetRegisteredCoachMessage(at, teamId, effectiveAt).plan(connection))
      periods <- EitherT.liftF(SquadMembershipTable.periods(connection, at, Left(teamId)))
      active = periods.map(_._2).filter(m => SquadRules.active(m.startsAt, m.endsAt, effectiveAt))
      members = active.map(_.athleteId).toSet
      players <- EitherT(GetAvailableAthletesMessage(at, members, effectiveAt).plan(connection))
      available = players.iterator.map(_.id).toSet
    yield SquadAt(coach, members, available, SquadNumbers.current(teamId, active)) -> players).value

object GetRegisteredSquadMessage:
  given Encoder[GetRegisteredSquadMessage] = deriveEncoder
  given Decoder[GetRegisteredSquadMessage] = deriveDecoder
