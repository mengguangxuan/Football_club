package services.squad.api

import cats.effect.IO
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import java.sql.Connection
import services.career.objects.CareerError
import services.squad.objects.SquadMembership
import services.squad.tables.SquadMembershipTable.SquadMembershipTable
import services.squad.utils.SquadRules
import services.system.api.APIMessage
import services.timeline.objects.ReadAt

final case class GetMarketSquadsMessage(at: ReadAt) extends APIMessage[Either[CareerError, Vector[SquadMembership]]]:
  def plan(c: Connection): IO[Either[CareerError, Vector[SquadMembership]]] =
    SquadMembershipTable.all(c, at).map(rows =>
      Right(rows.filter(m => SquadRules.active(m.startsAt, m.endsAt, at.instant))))

object GetMarketSquadsMessage:
  given Decoder[GetMarketSquadsMessage] = deriveDecoder
  given Encoder[GetMarketSquadsMessage] = deriveEncoder
