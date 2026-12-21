package services.career.api

import cats.effect.IO
import cats.data.EitherT
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import java.sql.Connection
import services.career.objects.{CareerError, CareerEvent, CareerId, CareerSnapshot}
import services.matches.objects.Tactic
import services.squad.objects.{Coach, CoachAppointment, CoachControl, CoachId, TeamId}
import services.accounts.api.GetAccountMessage
import services.career.objects.apiTypes.WorldUpdate
import services.career.tables.OpeningTable.OpeningTable
import services.career.tables.WorldFrameTable.WorldFrameTable
import services.career.utils.OpeningRules
import services.matches.api.{InstallOpeningFixturesMessage, ValidateOpeningTacticsMessage}
import services.timeline.objects.ReadAt
import services.system.api.APIMessage

final case class StartImportedCareerMessage(accountId: String, tactics: Vector[Tactic]) extends APIMessage[Either[CareerError, Boolean]]:
  override def plan(connection: Connection): IO[Either[CareerError, Boolean]] =
    val id = CareerId(accountId)
    GetAccountMessage(accountId).plan(connection).flatMap {
      case Left(_) => IO.pure(Left(CareerError.Missing("Account not found")))
      case Right(account) =>
        WorldFrameTable.exists(connection, id).flatMap {
          case true => IO.pure(Right(true))
          case false =>
            OpeningTable.latestPremierLeague(connection).flatMap {
              case Some(opening) if account.clubId.exists(club => opening.season.teams.contains(TeamId(club))) =>
                val managed = TeamId(account.clubId.get)
                val coach = Coach(CoachId("coach-" + accountId), account.username)
                val appointment = CoachAppointment(coach.id, managed, opening.setup.at, None, CoachControl.Player)
                val setup = opening.setup.copy(coaches = Vector(coach), appointments = Vector(appointment))
                (for
                  initial <- EitherT(OpeningRules.assemble(connection, opening.copy(setup = setup)))
                  prepared <- EitherT(ValidateOpeningTacticsMessage(tactics).plan(connection))
                  _ <- EitherT(InstallOpeningFixturesMessage(ReadAt(id, 0, initial.at), opening.season, opening.fixtures).plan(connection))
                  state = initial.copy(tactics = prepared)
                  _ <- EitherT.liftF {
                    val frame = CareerSnapshot(0, Vector(CareerEvent.Created), state)
                    val receipt = WorldUpdate(id, 0, frame.events)
                    WorldFrameTable.append(connection, id, Vector(frame), "imported-opening", opening.id, receipt)
                  }
                yield true).value
              case _ => IO.pure(Right(false))
            }
        }
    }

object StartImportedCareerMessage:
  given Encoder[StartImportedCareerMessage] = deriveEncoder
  given Decoder[StartImportedCareerMessage] = deriveDecoder
