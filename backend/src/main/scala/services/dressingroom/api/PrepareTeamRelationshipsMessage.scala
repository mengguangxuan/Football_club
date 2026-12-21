package services.dressingroom.api

import cats.effect.IO
import cats.syntax.all.*
import java.sql.Connection
import services.career.objects.CareerState
import services.dressingroom.utils.RelationshipRules
import services.squad.api.GetSquadAtMessage
import services.squad.objects.TeamId
import services.system.api.APIMessage

final case class PrepareTeamRelationshipsMessage(state: CareerState, teams: Vector[TeamId]) extends APIMessage[CareerState]:
  override def plan(connection: Connection): IO[CareerState] =
    teams.foldLeftM(state) { (current, team) =>
      GetSquadAtMessage(current.squads, current.appointments, current.athletes, team, current.at).plan(connection).map(RelationshipRules.establish(current, team, _))
    }
