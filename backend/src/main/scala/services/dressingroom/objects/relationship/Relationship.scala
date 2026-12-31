package services.dressingroom.objects

import services.squad.objects.TeamId
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class Relationship(teamId: TeamId, from: RelationshipPerson, to: RelationshipPerson, score: Int)

object Relationship:
  given Encoder[Relationship] = deriveEncoder
  given Decoder[Relationship] = deriveDecoder[Relationship].emap { r =>
    Either.cond(r.score >= -100 && r.score <= 100 && r.from != r.to, r, "Invalid directed relationship")
  }
