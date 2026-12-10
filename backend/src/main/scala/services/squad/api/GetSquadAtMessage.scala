package services.squad.api

import cats.effect.IO
import java.sql.Connection
import java.time.Instant
import services.career.objects.CareerState
import services.squad.objects.TeamId
import services.squad.objects.apiTypes.SquadAt
import services.squad.utils.SquadRules
import services.system.api.APIMessage

final case class GetSquadAtMessage(state: CareerState, teamId: TeamId, at: Instant) extends APIMessage[SquadAt]:
  override def plan(connection: Connection): IO[SquadAt] = IO.delay {
    val members = state.squads.iterator.filter(m => m.teamId == teamId && SquadRules.active(m.startsAt, m.endsAt, at))
      .map(_.athleteId).toSet
    val available = state.athletes.iterator.filter(a => members.contains(a.id) && SquadRules.available(a, at)).map(_.id).toSet
    SquadAt(SquadRules.coach(state, teamId, at), members, available)
  }
