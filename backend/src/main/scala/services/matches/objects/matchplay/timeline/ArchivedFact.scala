package services.matches.objects

import io.circe.{Decoder, Encoder, JsonObject}

// Keep one entry per historical event so persisted replay chunk offsets stay valid.
final case class ArchivedFact private[objects] (envelope: JsonObject)

object ArchivedFact:
  private val tags = Set("Touch", "Pass", "Shot", "Shoot", "Clearance", "Recovery", "AdvantagePlayed", "RestartTaken")
  given Encoder[ArchivedFact] = Encoder.encodeJsonObject.contramap(_.envelope)
  given Decoder[ArchivedFact] = Decoder.decodeJsonObject.emap { fields =>
    fields.toList match
      case List((tag, body)) if tags(tag) && body.isObject => Right(ArchivedFact(fields))
      case _ => Left("Unknown or malformed archived match event")
  }
