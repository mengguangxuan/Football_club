package services.football.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

enum RelationshipKind:
  case Rivalry(focus: Vector[RivalryFocus])
  case Following
  case PlayingTimeGrievance

object RelationshipKind:
  given Encoder[RelationshipKind] = deriveEncoder
  given Decoder[RelationshipKind] = deriveDecoder
