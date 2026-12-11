package services.accounts.api

import cats.effect.IO
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import java.sql.Connection
import services.accounts.objects.*
import services.accounts.tables.AccountTable.AccountTable
import services.career.objects.CareerId
import services.career.tables.WorldFrameTable.WorldFrameTable
import services.system.api.APIMessage

final case class ChooseClubMessage(accountId: String, clubId: String) extends APIMessage[Either[AccountError, Account]]:
  override def plan(connection: Connection): IO[Either[AccountError, Account]] =
    GetAccountMessage(accountId).plan(connection).flatMap {
      case Left(error) => IO.pure(Left(error))
      case Right(account) if account.clubId.contains(clubId) => IO.pure(Right(account))
      case Right(account) =>
        ListClubsMessage().plan(connection).flatMap {
          case Left(error) => IO.pure(Left(error))
          case Right(clubs) => clubs.find(_.club.id == clubId) match
            case None => IO.pure(Left(AccountError.InvalidInput("请选择名单内的球队")))
            case Some(club) if !club.available => IO.pure(Left(AccountError.Conflict("该联赛暂未开放，请选择已开放的联赛")))
            case Some(_) if clubs.exists(option => account.clubId.contains(option.club.id) && option.available) =>
              IO.pure(Left(AccountError.Conflict("这个账号已选择执教球队")))
            case Some(_) =>
              val hasCareer = if account.clubId.isEmpty then IO.pure(false)
                else WorldFrameTable.exists(connection, CareerId(accountId))
              hasCareer.flatMap {
                case true => IO.pure(Left(AccountError.Conflict("这个账号已有执教存档")))
                case false => AccountTable.selectClub(connection, accountId, clubId, account.clubId).map { updated =>
                  Either.cond(updated, account.copy(clubId = Some(clubId)), AccountError.Conflict("球队选择已变更"))
                }
              }
        }
    }

object ChooseClubMessage:
  given Encoder[ChooseClubMessage] = deriveEncoder
  given Decoder[ChooseClubMessage] = deriveDecoder
