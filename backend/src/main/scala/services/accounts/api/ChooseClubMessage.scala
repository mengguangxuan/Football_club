package services.accounts.api

import cats.effect.IO
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import java.sql.Connection
import services.accounts.objects.*
import services.accounts.tables.AccountTable.AccountTable
import services.accounts.tables.ClubCatalogTable.ClubCatalogTable
import services.system.api.APIMessage

final case class ChooseClubMessage(accountId: String, clubId: String) extends APIMessage[Either[AccountError, Account]]:
  override def plan(connection: Connection): IO[Either[AccountError, Account]] =
    GetAccountMessage(accountId).plan(connection).flatMap {
      case Left(error) => IO.pure(Left(error))
      case Right(account) if account.clubId.contains(clubId) => IO.pure(Right(account))
      case Right(account) if account.clubId.nonEmpty =>
        IO.pure(Left(AccountError.Conflict("这个账号已选择执教球队")))
      case Right(account) =>
        ClubCatalogTable.list(connection).flatMap { clubs =>
          if !clubs.exists(_.id == clubId) then IO.pure(Left(AccountError.InvalidInput("请选择名单内的球队")))
          else AccountTable.selectClub(connection, accountId, clubId).map { updated =>
            Either.cond(updated, account.copy(clubId = Some(clubId)), AccountError.Conflict("球队选择已变更"))
          }
        }
    }

object ChooseClubMessage:
  given Encoder[ChooseClubMessage] = deriveEncoder
  given Decoder[ChooseClubMessage] = deriveDecoder
