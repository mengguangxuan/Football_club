package services.football.api

import cats.effect.IO
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import java.sql.Connection
import services.accounts.api.GetAccountMessage
import services.football.objects.*
import services.football.objects.apiTypes.WorldUpdate
import services.football.tables.OpeningTable.OpeningTable
import services.football.tables.WorldFrameTable.WorldFrameTable
import services.football.utils.{OpeningRules, WorldRules}
import services.system.api.APIMessage

final case class StartImportedCareerMessage(accountId: String, tactics: Vector[Tactic]) extends APIMessage[Either[CareerError, Boolean]]:
  override def plan(connection: Connection): IO[Either[CareerError, Boolean]] =
    val id = CareerId(accountId)
    GetAccountMessage(accountId).plan(connection).flatMap {
      case Left(_) => IO.pure(Left(CareerError.Missing("Account not found")))
      case Right(account) =>
        WorldFrameTable.latest(connection, id).flatMap {
          case Some(_) => IO.pure(Right(true))
          case None =>
            OpeningTable.latestPremierLeague(connection).flatMap {
              case Some(opening) if account.clubId.exists(club => opening.season.teams.contains(TeamId(club))) =>
                val managed = TeamId(account.clubId.get)
                val coach = Coach(CoachId("coach-" + accountId), account.username)
                val appointment = CoachAppointment(coach.id, managed, opening.setup.at, None, CoachControl.Player)
                val setup = opening.setup.copy(coaches = Vector(coach), appointments = Vector(appointment))
                val initialized = OpeningRules.assemble(opening.copy(setup = setup)).flatMap { state =>
                  tactics.foldLeft(Right(state): Either[CareerError, CareerState]) { (result, tactic) =>
                    result.flatMap(WorldRules.saveTactic(_, tactic))
                  }
                }
                initialized match
                  case Left(error) => IO.pure(Left(error))
                  case Right(state) =>
                    val frame = CareerSnapshot(0, Vector(CareerEvent.Created), state)
                    val receipt = WorldUpdate(id, 0, frame.events)
                    WorldFrameTable.append(connection, id, Vector(frame), "imported-opening", opening.id, receipt).as(Right(true))
              case _ => IO.pure(Right(false))
            }
        }
    }

object StartImportedCareerMessage:
  given Encoder[StartImportedCareerMessage] = deriveEncoder
  given Decoder[StartImportedCareerMessage] = deriveDecoder
