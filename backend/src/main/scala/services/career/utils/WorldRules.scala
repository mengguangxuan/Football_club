package services.career.utils

import cats.effect.IO
import java.sql.Connection
import java.time.Instant
import services.career.objects.{CareerError, CareerSetup, CareerState}
import services.career.objects.CareerError.*
import services.dressingroom.api.PrepareTeamRelationshipsMessage
import services.squad.objects.{AthleteAttributes, CoachControl}

private[career] object WorldRules:
  private[career] def requireThat(ok: Boolean, message: => String): Either[CareerError, Unit] =
    Either.cond(ok, (), InvalidInput(message))

  private[career] def initializeRelationships(connection: Connection, state: CareerState): IO[CareerState] =
    val teams = state.appointments.filter(a => a.control == CoachControl.Player && !a.startsAt.isAfter(state.at) &&
      a.endsAt.forall(_.isAfter(state.at))).map(_.teamId)
    PrepareTeamRelationshipsMessage(state, teams).plan(connection)

  private[career] def setup(input: CareerSetup): Either[CareerError, CareerState] =
    val athletes = input.athletes.map(_.id)
    val teams = input.teams.map(_.id)
    val coaches = input.coaches.map(_.id)
    val identifiers = athletes.map(_.value) ++ teams.map(_.value) ++ coaches.map(_.value)
    val validProfiles = input.athletes.forall { player =>
      player.profile.name.trim.nonEmpty && AthleteAttributes.valid(player.attributes) &&
        player.condition.fitness >= 0 && player.condition.fitness <= 100 &&
        player.profile.positions.nonEmpty &&
        unique(player.profile.positions.map(_.position)) &&
        player.profile.positions.forall(p => p.proficiency >= 0 && p.proficiency <= 100)
    }
    for
      _ <- requireThat(teams.size >= 2 && identifiers.forall(_.trim.nonEmpty), "At least two teams and nonempty IDs are required")
      _ <- requireThat(unique(athletes) && unique(teams) && unique(coaches), "Entity IDs must be unique within their type")
      _ <- requireThat(validProfiles && input.teams.forall(_.name.trim.nonEmpty) && input.coaches.forall(_.name.trim.nonEmpty), "Invalid profile or rating")
      _ <- requireThat(input.teams.forall(_.board.forall(_.chairperson.trim.nonEmpty)), "Board chairperson must have a name")
      _ <- requireThat(input.squads.forall(s => athletes.contains(s.athleteId) && teams.contains(s.teamId) && validPeriod(s.startsAt, s.endsAt)), "Invalid squad membership")
      _ <- requireThat(input.appointments.forall(a => teams.contains(a.teamId) && coaches.contains(a.coachId) && validPeriod(a.startsAt, a.endsAt)), "Invalid coach appointment")
      _ <- requireThat(noOverlap(input.squads.groupBy(_.athleteId).values.map(_.map(s => s.startsAt -> s.endsAt))), "Overlapping athlete memberships")
      _ <- requireThat(noOverlap(input.appointments.groupBy(_.teamId).values.map(_.map(a => a.startsAt -> a.endsAt))), "Overlapping team appointments")
      _ <- requireThat(noOverlap(input.appointments.groupBy(_.coachId).values.map(_.map(a => a.startsAt -> a.endsAt))), "Overlapping coach appointments")
    yield CareerState(input.at, input.seed, input.athletes, input.teams, input.coaches, input.squads,
      input.appointments, Vector.empty, Vector.empty, Vector.empty, Vector.empty, Vector.empty)

  private def unique[A](values: Vector[A]): Boolean = values.distinct.size == values.size

  private def validPeriod(start: Instant, end: Option[Instant]): Boolean = end.forall(_.isAfter(start))

  private def noOverlap(groups: Iterable[Vector[(Instant, Option[Instant])]]): Boolean =
    groups.forall(_.sortBy(_._1).sliding(2).forall {
      case Vector((_, previousEnd), (nextStart, _)) => previousEnd.exists(end => !end.isAfter(nextStart))
      case _ => true
    })
