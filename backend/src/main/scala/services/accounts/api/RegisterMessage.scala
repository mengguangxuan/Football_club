package services.accounts.api

import cats.effect.IO
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import java.sql.Connection
import services.accounts.objects.*
import services.accounts.objects.apiTypes.AccountSession
import services.accounts.tables.AccountTable.AccountTable
import services.accounts.utils.AccountSecurity
import services.system.api.APIMessage

final case class RegisterMessage(username: String, password: String) extends APIMessage[Either[AccountError, AccountSession]]:
  override def plan(connection: Connection): IO[Either[AccountError, AccountSession]] =
    val name = username.trim
    if !AccountSecurity.validUsername(name) || !AccountSecurity.validPassword(password) then
      IO.pure(Left(AccountError.InvalidInput("用户名需为 3–24 位字母、数字或下划线，密码需为 8–128 位")))
    else
      for
        account <- IO(Account(java.util.UUID.randomUUID().toString, name, None))
        stored <- AccountSecurity.credentials(account, password)
        inserted <- AccountTable.insert(connection, stored)
        result <- if inserted then AccountSecurity.issue(connection, account).map(Right(_))
          else IO.pure(Left(AccountError.Conflict("用户名已存在")))
      yield result

object RegisterMessage:
  given Encoder[RegisterMessage] = deriveEncoder
  given Decoder[RegisterMessage] = deriveDecoder
