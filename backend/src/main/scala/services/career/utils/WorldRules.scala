package services.career.utils

import cats.effect.IO
import java.sql.Connection
import cats.data.EitherT
import services.squad.api.ValidateSquadRegistrationMessage
import services.career.objects.{CareerError, CareerSetup, CareerState}
import services.career.objects.CareerError.*
import services.dressingroom.api.PrepareTeamRelationshipsMessage
import services.athlete.api.ValidateAthletesMessage
import services.squad.objects.CoachControl

private[career] object WorldRules:
  private[career] def requireThat(ok: Boolean, message: => String): Either[CareerError, Unit] =
    Either.cond(ok, (), InvalidInput(message))

  private[career] def initializeRelationships(connection: Connection, state: CareerState): IO[CareerState] =
    val teams = state.appointments.filter(a => a.control == CoachControl.Player && !a.startsAt.isAfter(state.at) &&
      a.endsAt.forall(_.isAfter(state.at))).map(_.teamId)
    PrepareTeamRelationshipsMessage(state, teams).plan(connection)

  private[career] def setup(connection: Connection, input: CareerSetup): IO[Either[CareerError, CareerState]] =
    (for
      _ <- EitherT(ValidateAthletesMessage(input.athletes).plan(connection))
      _ <- EitherT(ValidateSquadRegistrationMessage(input.teams, input.coaches, input.squads, input.appointments,
        input.athletes.map(_.id).toSet).plan(connection))
    yield CareerState(input.at, input.seed, input.athletes, input.teams, input.coaches, input.squads,
      input.appointments, Vector.empty, Vector.empty, Vector.empty, Vector.empty, Vector.empty)).value
