package services.career.api

import cats.data.EitherT
import cats.effect.IO
import io.circe.syntax.*
import java.sql.Connection
import services.athlete.api.RegisterAthletesMessage
import services.career.objects.{Career, CareerError, CareerEvent, CareerSetup}
import services.career.objects.apiTypes.{WorldUpdate, WorldWrite}
import services.career.tables.CareerTable.CareerTable
import services.squad.api.RegisterSquadMessage
import services.matches.api.PrepareTacticsMessage
import services.system.api.APIMessage
import services.timeline.api.{AppendEventsMessage, BeginOperationMessage, FinishOperationMessage, ReserveRevisionMessage}
import services.timeline.objects.{Operation, TimelineCommand}

/** Only called with a trusted account in the isolated versioned store. */
final case class CreateVersionedCareerMessage(write: WorldWrite, actor: String, setup: CareerSetup)
    extends APIMessage[Either[CareerError, WorldUpdate]]:
  private def openingKey: io.circe.Json =
    val athletes = setup.athletes.map { player =>
      player.asJson.mapObject(_.add("profile", player.profile.asJson.mapObject(
        _.add("traits", player.profile.traits.toVector.sortBy(_.ordinal).asJson))))
    }
    setup.asJson.mapObject(_.add("athletes", athletes.asJson))

  def plan(connection: Connection): IO[Either[CareerError, WorldUpdate]] =
    if write.worldId.value != actor then IO.pure(Left(CareerError.InvalidInput("Wrong owner")))
    else BeginOperationMessage(write, actor, TimelineCommand.CreateCareer, openingKey, Some(setup.at))
      .plan(connection).flatMap {
        case Left(error) => IO.pure(Left(error))
        case Right(Operation.Replay(receipt)) => IO.pure(Right(receipt))
        case Right(op: Operation.Pending) =>
          (for
            step <- EitherT(ReserveRevisionMessage(op, setup.at).plan(connection))
            inserted <- EitherT.liftF(CareerTable.insert(connection, Career(write.worldId, actor, setup.seed, None, 1)))
            _ <- EitherT.cond[IO](inserted, (), CareerError.Conflict("Career already exists"))
            _ <- EitherT(RegisterAthletesMessage(step, setup.athletes).plan(connection))
            _ <- EitherT(RegisterSquadMessage(step, setup.teams, setup.coaches, setup.squads, setup.appointments).plan(connection))
            _ <- EitherT(PrepareTacticsMessage(step, setup.teams.map(_.id)).plan(connection))
            _ <- EitherT(AppendEventsMessage(step, Vector(CareerEvent.Created)).plan(connection))
            update <- EitherT(FinishOperationMessage(op).plan(connection))
          yield update).value
      }
