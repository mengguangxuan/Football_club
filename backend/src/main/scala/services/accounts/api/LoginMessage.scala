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

final case class LoginMessage(username: String, password: String) extends APIMessage[Either[AccountError, AccountSession]]:
  override def plan(connection: Connection): IO[Either[AccountError, AccountSession]] =
    val rejected = Left(AccountError.Unauthorized("用户名或密码不正确"))
    val name = username.trim
    if !AccountSecurity.validUsername(name) || !AccountSecurity.validPassword(password) then IO.pure(rejected)
    else
      AccountTable.findByUsername(connection, name).flatMap { saved =>
        AccountSecurity.check(password, saved).flatMap { matches =>
          saved.filter(_ => matches) match
            case Some(credentials) => AccountSecurity.issue(connection, credentials.account).map(Right(_))
            case None => IO.pure(rejected)
        }
      }

object LoginMessage:
  given Encoder[LoginMessage] = deriveEncoder
  given Decoder[LoginMessage] = deriveDecoder
