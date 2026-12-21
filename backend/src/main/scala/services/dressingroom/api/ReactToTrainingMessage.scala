package services.dressingroom.api

import cats.effect.IO
import cats.syntax.all.*
import java.sql.Connection
import services.athlete.objects.Athlete
import services.career.objects.CareerEvent
import services.dressingroom.tables.RelationshipTable.RelationshipTable
import services.dressingroom.utils.RelationshipRules
import services.system.api.APIMessage
import services.timeline.objects.WriteStep
import services.training.objects.TrainingSession

final case class ReactToTrainingMessage(step: WriteStep, session: TrainingSession, participants: Vector[Athlete])
    extends APIMessage[Vector[CareerEvent]]:
  def plan(c: Connection): IO[Vector[CareerEvent]] =
    RelationshipTable.read(c, step.at, session.teamId).map { relationships =>
      RelationshipRules.onTraining(relationships, session, participants).map(CareerEvent.AthleteActed.apply).toVector
    }
