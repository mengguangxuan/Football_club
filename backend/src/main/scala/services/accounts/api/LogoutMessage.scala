package services.accounts.api

import cats.effect.IO
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import java.sql.Connection
import services.accounts.objects.*
import services.accounts.tables.SessionTable.SessionTable
import services.accounts.utils.AccountSecurity
import services.system.api.APIMessage

final case class LogoutMessage(sessionToken: String) extends APIMessage[Either[AccountError, Boolean]]:
  override def plan(connection: Connection): IO[Either[AccountError, Boolean]] =
    SessionTable.remove(connection, AccountSecurity.hashToken(sessionToken)).as(Right(true))

object LogoutMessage:
  given Encoder[LogoutMessage] = deriveEncoder
  given Decoder[LogoutMessage] = deriveDecoder
