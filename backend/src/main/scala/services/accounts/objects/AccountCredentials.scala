package services.accounts.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class AccountCredentials(account: Account, salt: String, hash: String)

object AccountCredentials:
  given Encoder[AccountCredentials] = deriveEncoder
  given Decoder[AccountCredentials] = deriveDecoder
