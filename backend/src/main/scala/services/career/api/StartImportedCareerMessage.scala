package services.career.api

import cats.effect.IO
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import java.sql.Connection
import services.career.objects.{CareerError, CareerId}
import services.squad.objects.{Coach, CoachAppointment, CoachControl, CoachId, TeamId}
import services.accounts.api.GetAccountMessage
import services.career.objects.apiTypes.WorldWrite
import services.career.tables.OpeningTable.OpeningTable
import services.system.api.APIMessage

final case class StartImportedCareerMessage(accountId: String) extends APIMessage[Either[CareerError, Boolean]]:
  override def plan(connection: Connection): IO[Either[CareerError, Boolean]] =
    val id = CareerId(accountId)
    GetAccountMessage(accountId).plan(connection).flatMap {
      case Left(_) => IO.pure(Left(CareerError.Missing("Account not found")))
      case Right(account) =>
        HasCareerMessage(accountId).plan(connection).flatMap {
          case true => IO.pure(Right(true))
          case false =>
            OpeningTable.latestPremierLeague(connection).flatMap {
              case Some(opening) if account.clubId.exists(club => opening.season.teams.contains(TeamId(club))) =>
                val managed = TeamId(account.clubId.get)
                val coach = Coach(CoachId("coach-" + accountId), account.username)
                val appointment = CoachAppointment(coach.id, managed, opening.setup.at, None, CoachControl.Player)
                val setup = opening.setup.copy(coaches = Vector(coach), appointments = Vector(appointment))
                CreateVersionedCareerMessage(WorldWrite(id, -1, "imported-opening"), accountId,
                  opening.copy(setup = setup)).plan(connection).map(_.map(_ => true))
              case _ => IO.pure(Right(false))
            }
        }
    }

object StartImportedCareerMessage:
  given Encoder[StartImportedCareerMessage] = deriveEncoder
  given Decoder[StartImportedCareerMessage] = deriveDecoder
