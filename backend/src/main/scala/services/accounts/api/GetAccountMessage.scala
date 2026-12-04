package services.accounts.api

import cats.effect.IO
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import java.sql.Connection
import services.accounts.objects.*
import services.accounts.tables.AccountTable.AccountTable
import services.system.api.APIMessage

final case class GetAccountMessage(accountId: String) extends APIMessage[Either[AccountError, Account]]:
  override def plan(connection: Connection): IO[Either[AccountError, Account]] =
    AccountTable.find(connection, accountId).map(_.toRight(AccountError.Unauthorized("请先登录")))

object GetAccountMessage:
  given Encoder[GetAccountMessage] = deriveEncoder
  given Decoder[GetAccountMessage] = deriveDecoder
