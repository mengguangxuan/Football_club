package services.tactics.objects

import cats.kernel.Order
import io.circe.{Decoder, Encoder}

opaque type FormationPositionId = String

object FormationPositionId:
  private[tactics] def opening(index: Int): FormationPositionId = s"s$index"

  def from(value: String): Either[String, FormationPositionId] =
    Either.cond(value.trim.nonEmpty, value, "Formation position ID must not be blank")

  extension (id: FormationPositionId) def value: String = id

  given Order[FormationPositionId] = Order.from((a, b) => a.compareTo(b))
  given Encoder[FormationPositionId] = Encoder.encodeString
  given Decoder[FormationPositionId] = Decoder.decodeString.emap(from)
