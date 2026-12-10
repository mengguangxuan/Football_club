package services.dressingroom.objects

import services.squad.objects.TeamId
import io.circe.{Decoder, Encoder, Json}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class Relationship(teamId: TeamId, from: RelationshipPerson, to: RelationshipPerson, kind: RelationshipKind)

object Relationship:
  given Encoder[Relationship] = deriveEncoder
  given Decoder[Relationship] = deriveDecoder[Relationship].prepare { cursor =>
    cursor.get[String]("from").fold(_ => cursor, id =>
      cursor.withFocus(_.mapObject(_.add("from", Json.obj("Player" -> Json.obj("id" -> Json.fromString(id)))))))
  }
