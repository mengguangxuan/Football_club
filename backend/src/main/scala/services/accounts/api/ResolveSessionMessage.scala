package services.accounts.api

import cats.effect.IO
import java.sql.Connection
import services.accounts.objects.Account
import services.accounts.tables.AccountTable.AccountTable
import services.accounts.tables.SessionTable.SessionTable
import services.accounts.utils.AccountSecurity
import services.system.api.APIMessage

final case class ResolveSessionMessage(token: String) extends APIMessage[Option[Account]]:
  override def plan(connection: Connection): IO[Option[Account]] =
    if !AccountSecurity.validToken(token) then IO.pure(None)
    else
      for
        now <- IO.realTime
        id <- SessionTable.resolve(connection, AccountSecurity.hashToken(token), now.toSeconds)
        account <- id match
          case Some(accountId) => AccountTable.find(connection, accountId)
          case None => IO.pure(Option.empty[Account])
      yield account
