package services.squad.utils

import java.time.Instant
import services.career.objects.CareerError
import services.squad.objects.{Coach, CoachAppointment, SquadMembership, Team}

private[squad] object RegistrationRules:
  private def disjoint(groups: Iterable[Vector[(Instant, Option[Instant])]]): Boolean =
    groups.forall { periods =>
      periods.forall((start, end) => end.forall(_.isAfter(start))) &&
        periods.sortBy(_._1).sliding(2).forall {
          case Vector((_, left), (right, _)) => left.exists(end => !end.isAfter(right))
          case _ => true
        }
    }

  private[squad] def check(teams: Vector[Team], coaches: Vector[Coach], members: Vector[SquadMembership],
      appointments: Vector[CoachAppointment]): Either[CareerError, Unit] =
    val clubs = teams.map(_.id).toSet
    val staff = coaches.map(_.id).toSet
    val validTeams = clubs.size >= 2 && teams.size == clubs.size &&
      teams.forall(t => t.id.value.trim.nonEmpty && t.name.trim.nonEmpty && t.board.forall(_.chairperson.trim.nonEmpty))
    val validCoaches = staff.size == coaches.size && coaches.forall(c => c.id.value.trim.nonEmpty && c.name.trim.nonEmpty)
    val membership = members.forall(m => clubs(m.teamId)) &&
      disjoint(members.groupBy(_.athleteId).values.map(_.map(m => m.startsAt -> m.endsAt)))
    val appointed = appointments.forall(a => clubs(a.teamId) && staff(a.coachId)) &&
      disjoint(appointments.groupBy(_.teamId).values.map(_.map(a => a.startsAt -> a.endsAt))) &&
      disjoint(appointments.groupBy(_.coachId).values.map(_.map(a => a.startsAt -> a.endsAt)))
    Either.cond(validTeams && validCoaches && membership && appointed, (),
      CareerError.InvalidInput("Invalid opening teams, memberships or appointments"))
