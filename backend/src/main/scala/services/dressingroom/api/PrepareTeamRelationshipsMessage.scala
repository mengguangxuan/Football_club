package services.dressingroom.api

import cats.data.EitherT
import cats.effect.IO
import cats.syntax.all.*
import java.sql.Connection
import services.athlete.api.GetAthletesMessage
import services.career.objects.{CareerError, CareerEvent}
import services.dressingroom.tables.RelationshipTable.RelationshipTable
import services.dressingroom.utils.RelationshipRules
import services.squad.api.GetRegisteredSquadMessage
import services.squad.objects.TeamId
import services.system.api.APIMessage
import services.timeline.api.ValidateStepMessage
import services.timeline.objects.WriteStep

final case class PrepareTeamRelationshipsMessage(step: WriteStep, team: TeamId, seed: Long)
    extends APIMessage[Either[CareerError, Vector[CareerEvent]]]:
  def plan(c: Connection): IO[Either[CareerError, Vector[CareerEvent]]] =
    (for
      _ <- EitherT(ValidateStepMessage(step).plan(c))
      roster <- EitherT(GetRegisteredSquadMessage(step.at, team, step.at.instant).plan(c))
      players <- EitherT(GetAthletesMessage(step.at, roster.members).plan(c))
      previous <- EitherT.liftF(RelationshipTable.read(c, step.at, team))
      current = RelationshipRules.establish(previous, seed, players, team, roster)
      _ <- EitherT.liftF(RelationshipTable.append(c, step, team, current).whenA(previous != current))
    yield Option.when(previous != current)(CareerEvent.RelationshipsChanged(team)).toVector).value
