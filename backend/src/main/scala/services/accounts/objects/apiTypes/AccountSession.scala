package services.accounts.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.accounts.objects.Account

final case class AccountSession(account: Account, token: String)

object AccountSession:
  given Encoder[AccountSession] = deriveEncoder
  given Decoder[AccountSession] = deriveDecoder
