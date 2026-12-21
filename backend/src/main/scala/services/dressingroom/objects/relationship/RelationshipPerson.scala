package services.dressingroom.objects

import services.athlete.objects.AthleteId
import services.squad.objects.CoachId
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

enum RelationshipPerson:
  case Player(id: AthleteId)
  case Coach(id: CoachId)

object RelationshipPerson:
  given Encoder[RelationshipPerson] = deriveEncoder
  given Decoder[RelationshipPerson] = deriveDecoder
