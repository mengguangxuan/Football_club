package services.squad.api

import cats.effect.IO
import java.sql.Connection
import java.time.Instant
import services.athlete.api.FilterAvailableAthletesMessage
import services.athlete.objects.Athlete
import services.squad.objects.{CoachAppointment, SquadMembership, TeamId}
import services.squad.objects.apiTypes.SquadAt
import services.squad.utils.SquadRules
import services.system.api.APIMessage

/** Legacy imports and snapshots only. Versioned callers use GetRegisteredSquadMessage. */
final case class GetSquadAtMessage(memberships: Vector[SquadMembership], appointments: Vector[CoachAppointment],
    athletes: Vector[Athlete], teamId: TeamId, at: Instant) extends APIMessage[SquadAt]:
  def plan(connection: Connection): IO[SquadAt] =
    val members = memberships.iterator.filter(m => m.teamId == teamId && SquadRules.active(m.startsAt, m.endsAt, at))
      .map(_.athleteId).toSet
    val coach = appointments.find(a => a.teamId == teamId && SquadRules.active(a.startsAt, a.endsAt, at))
    FilterAvailableAthletesMessage(athletes.filter(a => members(a.id)), at).plan(connection)
      .map(available => SquadAt(coach, members, available))
