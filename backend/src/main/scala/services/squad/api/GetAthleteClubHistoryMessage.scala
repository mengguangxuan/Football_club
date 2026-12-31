package services.squad.api

import cats.effect.IO
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import java.sql.Connection
import java.time.Instant
import services.athlete.objects.AthleteId
import services.career.objects.CareerError
import services.squad.objects.SquadMembership
import services.squad.tables.SquadMembershipTable.SquadMembershipTable
import services.system.api.APIMessage
import services.timeline.objects.ReadAt

final case class GetAthleteClubHistoryMessage(at: ReadAt, ids: Set[AthleteId], from: Instant, until: Instant)
    extends APIMessage[Either[CareerError, Vector[SquadMembership]]]:
  def plan(c: Connection): IO[Either[CareerError, Vector[SquadMembership]]] =
    if ids.isEmpty || !from.isBefore(until) then IO.pure(Left(CareerError.InvalidInput("请选择球员和有效时段")))
    else SquadMembershipTable.byAthletes(c, at, ids).map { periods =>
      val visible = periods.filter(p => p.startsAt.isBefore(until) && p.endsAt.forall(_.isAfter(from)))
      Right(visible.sortBy(p => (p.athleteId.value, p.startsAt, p.teamId.value)))
    }

object GetAthleteClubHistoryMessage:
  given Encoder[GetAthleteClubHistoryMessage] = deriveEncoder
  given Decoder[GetAthleteClubHistoryMessage] = deriveDecoder
