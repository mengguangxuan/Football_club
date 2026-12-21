package services.squad.utils

import java.time.Instant
import services.career.objects.CareerError
import services.career.objects.CareerError.InvalidInput
import services.squad.objects.{CoachAppointment, SquadMembership, TeamId}

private[squad] object SquadRules:
  def active(start: Instant, end: Option[Instant], at: Instant): Boolean =
    !start.isAfter(at) && end.forall(_.isAfter(at))

  /** Only the transferring player's periods. */
  def checkTransfer(periods: Vector[SquadMembership], destination: TeamId, at: Instant): Either[CareerError, Unit] =
    val current = periods.filter(m => active(m.startsAt, m.endsAt, at))
    Either.cond(current.size <= 1 && !current.exists(_.teamId == destination) &&
      !periods.exists(_.startsAt.isAfter(at)), (), InvalidInput("Conflicting membership"))

  def checkAppointment(teamPeriods: Vector[CoachAppointment], coachPeriods: Vector[CoachAppointment],
      team: TeamId, at: Instant): Either[CareerError, Unit] =
    for
      _ <- Either.cond(!coachPeriods.exists(a => a.teamId != team && active(a.startsAt, a.endsAt, at)), (),
        InvalidInput("Coach already serves another team"))
      _ <- Either.cond(!teamPeriods.exists(_.startsAt.isAfter(at)) && !coachPeriods.exists(_.startsAt.isAfter(at)),
        (), InvalidInput("Conflicting future appointment"))
    yield ()
