package services.tactics.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.athlete.objects.{Attribute, Rating}

/** All minima are required of the same identified teammate. */
final case class CarrierFilter(who: Target, minimums: Map[Attribute, Rating] = Map.empty)

object CarrierFilter:
  // Keep pairs until uniqueness has been checked. A JSON object can silently lose duplicate keys.
  private given Encoder[Map[Attribute, Rating]] =
    Encoder.encodeVector[(Attribute, Rating)].contramap(_.toVector.sortBy(_._1.ordinal))
  private given Decoder[Map[Attribute, Rating]] =
    Decoder.decodeVector[(Attribute, Rating)].emap { pairs =>
      val thresholds = pairs.toMap
      Either.cond(thresholds.size == pairs.size, thresholds, "Duplicate attribute minimum")
    }

  given Encoder[CarrierFilter] = deriveEncoder
  given Decoder[CarrierFilter] = deriveDecoder[CarrierFilter]
    .validate(TacticDecoding.fields("who", "minimums"), "Unknown CarrierFilter field")
