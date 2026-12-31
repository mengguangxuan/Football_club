package services.dressingroom.objects

import services.athlete.objects.AthleteId
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

enum RelationshipKind:
  case Rivalry(focus: Vector[RivalryFocus])
  case Score(value: Int)
  case Following
  case PlayingTimeGrievance
  case Trust, Distrust, Mentorship, PersonalConflict, TacticalDisagreement, DisciplinaryTension
  case PerceivedFavoritism(favored: AthleteId)

object RelationshipKind:
  given Encoder[RelationshipKind] = deriveEncoder
  given Decoder[RelationshipKind] = deriveDecoder
