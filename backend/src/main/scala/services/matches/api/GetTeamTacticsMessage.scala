package services.matches.api

import cats.effect.IO
import java.sql.Connection
import services.matches.objects.Tactic
import services.matches.tables.TacticTable.TacticTable
import services.squad.objects.TeamId
import services.system.api.APIMessage
import services.timeline.objects.ReadAt

final case class GetTeamTacticsMessage(at: ReadAt, teamId: TeamId) extends APIMessage[Vector[Tactic]]:
  def plan(connection: Connection): IO[Vector[Tactic]] = TacticTable.latest(connection, at, teamId)
