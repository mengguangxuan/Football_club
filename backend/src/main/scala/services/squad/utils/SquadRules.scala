package services.squad.utils

import java.time.Instant
import services.career.objects.{CareerError, CareerState}
import services.career.objects.CareerError.InvalidInput
import services.matches.objects.MatchState
import services.squad.objects.*

private[squad] object SquadRules:
  private[squad] def requireThat(ok: Boolean, message: => String): Either[CareerError, Unit] =
    Either.cond(ok, (), InvalidInput(message))

  private[squad] def active(start: Instant, end: Option[Instant], at: Instant): Boolean =
    !start.isAfter(at) && end.forall(_.isAfter(at))

  private[squad] def coach(state: CareerState, team: TeamId, at: Instant): Option[CoachAppointment] =
    state.appointments.find(a => a.teamId == team && active(a.startsAt, a.endsAt, at))

  private[squad] def available(athlete: Athlete, at: Instant): Boolean =
    athlete.condition.unavailableUntil.forall(until => !until.isAfter(at))

  private[squad] def transfer(state: CareerState, athlete: AthleteId, destination: TeamId): Either[CareerError, CareerState] =
    val current = state.squads.find(m => m.athleteId == athlete && active(m.startsAt, m.endsAt, state.at))
    for
      _ <- requireThat(state.athletes.exists(_.id == athlete) && state.teams.exists(_.id == destination), "Unknown athlete or destination")
      _ <- requireThat(!current.exists(_.teamId == destination), "Athlete already belongs to destination")
      _ <- requireThat(!state.squads.exists(m => m.athleteId == athlete && m.startsAt.isAfter(state.at)), "Athlete has a future membership")
      _ <- requireThat(!state.matches.exists(_.state.isInstanceOf[MatchState.Playing]), "Transfers require a calendar break")
    yield
      val closed = state.squads.flatMap { membership =>
        if !current.contains(membership) then Some(membership)
        else Option.when(membership.startsAt.isBefore(state.at))(membership.copy(endsAt = Some(state.at)))
      }
      state.copy(squads = closed :+ SquadMembership(athlete, destination, state.at, None))

  private[squad] def appoint(state: CareerState, team: TeamId, replacement: CoachId, control: CoachControl): Either[CareerError, CareerState] =
    val current = coach(state, team, state.at)
    for
      _ <- requireThat(state.teams.exists(_.id == team) && state.coaches.exists(_.id == replacement), "Unknown team or coach")
      _ <- requireThat(!state.appointments.exists(a => a.coachId == replacement && a.teamId != team && active(a.startsAt, a.endsAt, state.at)), "Coach already serves another team")
      _ <- requireThat(!state.appointments.exists(a => (a.coachId == replacement || a.teamId == team) && a.startsAt.isAfter(state.at)), "Conflicting future appointment")
      _ <- requireThat(!state.matches.exists(_.state.isInstanceOf[MatchState.Playing]), "Appointments require a calendar break")
    yield
      val previous = state.appointments.flatMap { appointment =>
        if !current.contains(appointment) then Some(appointment)
        else Option.when(appointment.startsAt.isBefore(state.at))(appointment.copy(endsAt = Some(state.at)))
      }
      state.copy(appointments = previous :+ CoachAppointment(replacement, team, state.at, None, control))
