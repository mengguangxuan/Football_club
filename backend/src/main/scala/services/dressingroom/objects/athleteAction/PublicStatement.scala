package services.dressingroom.objects

import services.matches.objects.MatchId
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class PublicStatement(
  channel: PublicStatementChannel,
  stance: PublicStatementStance,
  text: String,
  about: Option[RelationshipPerson],
  matchId: Option[MatchId]
)

object PublicStatement:
  given Encoder[PublicStatement] = deriveEncoder
  given Decoder[PublicStatement] = deriveDecoder
