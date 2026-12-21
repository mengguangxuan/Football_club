package services.dressingroom.api

import cats.effect.IO
import java.sql.Connection
import services.career.objects.{CareerEvent, CareerState}
import services.career.objects.apiTypes.CareerChange
import services.dressingroom.utils.RelationshipRules
import services.athlete.objects.Athlete
import services.system.api.APIMessage
import services.training.objects.TrainingSession

final case class ReactToTrainingMessage(state: CareerState, session: TrainingSession, participants: Vector[Athlete])
  extends APIMessage[CareerChange]:
  override def plan(connection: Connection): IO[CareerChange] =
    PrepareTeamRelationshipsMessage(state, Vector(session.teamId)).plan(connection).map { prepared =>
      val departure = RelationshipRules.onTraining(prepared, session, participants)
      CareerChange(prepared, RelationshipRules.changes(state, prepared) ++ departure.map(CareerEvent.AthleteActed.apply))
    }
