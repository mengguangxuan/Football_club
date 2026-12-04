package services.accounts.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class Account(id: String, username: String, clubId: Option[String])

object Account:
  given Encoder[Account] = deriveEncoder
  given Decoder[Account] = deriveDecoder
