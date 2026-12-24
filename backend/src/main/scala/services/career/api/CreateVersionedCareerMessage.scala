package services.career.api

import services.tactics.api.PrepareTacticsMessage
import cats.data.EitherT
import cats.effect.IO
import io.circe.syntax.*
import java.sql.Connection
import services.athlete.api.RegisterAthletesMessage
import services.career.objects.{Career, CareerError, CareerEvent, CareerSetup, ImportedOpening}
import services.career.objects.apiTypes.{WorldUpdate, WorldWrite}
import services.career.tables.CareerTable.CareerTable
import services.squad.api.RegisterSquadMessage
import services.matches.api.PrepareFixturesMessage
import services.career.utils.OpeningRules
import services.competition.api.RegisterSeasonMessage
import services.squad.api.GetRegisteredSquadMessage
import cats.syntax.all.*
import services.system.api.APIMessage
import services.timeline.api.{AppendEventsMessage, BeginOperationMessage, FinishOperationMessage, ReserveRevisionMessage}
import services.timeline.objects.{Operation, TimelineCommand}

import services.dressingroom.api.PrepareTeamRelationshipsMessage
import services.squad.objects.CoachControl

final case class CreateVersionedCareerMessage(write: WorldWrite, actor: String, input: CareerSetup | ImportedOpening)
    extends APIMessage[Either[CareerError, WorldUpdate]]:
  private val (setup, opening) = input match
    case o: ImportedOpening => (o.setup, Some(o))
    case s: CareerSetup => (s, None)

  private def openingKey: io.circe.Json =
    val athletes = setup.athletes.map { player =>
      player.asJson.mapObject(_.add("profile", player.profile.asJson.mapObject(
        _.add("traits", player.profile.traits.toVector.sortBy(_.ordinal).asJson))))
    }
    val base = setup.asJson.mapObject(_.add("athletes", athletes.asJson))
    opening.fold(base) { o =>
      val season = o.season.asJson.mapObject(_.add("teams", o.season.teams.toVector.sortBy(_.value).asJson))
      io.circe.Json.obj("setup" -> base, "id" -> o.id.asJson, "season" -> season, "fixtures" -> o.fixtures.asJson)
    }

  def plan(connection: Connection): IO[Either[CareerError, WorldUpdate]] =
    if write.worldId.value != actor then IO.pure(Left(CareerError.InvalidInput("Wrong owner")))
    else BeginOperationMessage(write, actor, TimelineCommand.CreateCareer, openingKey, Some(setup.at))
      .plan(connection).flatMap {
        case Left(error) => IO.pure(Left(error))
        case Right(Operation.Replay(receipt)) => IO.pure(Right(receipt))
        case Right(op: Operation.Pending) =>
          (for
            step <- EitherT(ReserveRevisionMessage(op, setup.at).plan(connection))
            inserted <- EitherT.liftF(CareerTable.insert(connection, Career(write.worldId, actor, setup.seed, opening.map(_.id), 1)))
            _ <- EitherT.cond[IO](inserted, (), CareerError.Conflict("Career already exists"))
            _ <- EitherT(RegisterAthletesMessage(step, setup.athletes).plan(connection))
            _ <- EitherT(RegisterSquadMessage(step, setup.teams, setup.coaches, setup.squads, setup.appointments).plan(connection))
            _ <- opening.filter(_.id == ExpandMarketsMessage.opening).traverse_(o =>
              EitherT(services.squad.api.RegisterMarketMessage(step, o.id).plan(connection)))
            managed = setup.appointments.filter(a => a.control == CoachControl.Player && !a.startsAt.isAfter(setup.at) &&
              a.endsAt.forall(_.isAfter(setup.at))).map(_.teamId)
            _ <- managed.traverse_(team => EitherT(PrepareTeamRelationshipsMessage(step, team, setup.seed).plan(connection)))
            _ <- EitherT(PrepareTacticsMessage(step, setup.teams.map(_.id)).plan(connection))
            _ <- opening.traverse_ { o =>
              for
                _ <- EitherT.fromEither[IO](OpeningRules.validate(o))
                _ <- o.season.teams.toVector.traverse_ { team =>
                  EitherT(GetRegisteredSquadMessage(step.at, team, setup.at).plan(connection)).flatMap { squad =>
                    EitherT.cond[IO](squad.members.size >= 11, (), CareerError.InvalidInput("Opening roster too small"))
                  }
                }
                _ <- EitherT(RegisterSeasonMessage(step, o.season).plan(connection))
                _ <- EitherT(PrepareFixturesMessage(step, o.season.id, o.fixtures).plan(connection))
              yield ()
            }
            _ <- EitherT(AppendEventsMessage(step, Vector(CareerEvent.Created)).plan(connection))
            update <- EitherT(FinishOperationMessage(op).plan(connection))
          yield update).value
      }
