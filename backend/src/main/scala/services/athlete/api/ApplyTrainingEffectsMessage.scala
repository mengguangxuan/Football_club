package services.athlete.api

import cats.data.EitherT
import cats.effect.IO
import java.sql.Connection
import services.athlete.tables.AthleteVersionTable.AthleteVersionTable
import services.career.objects.CareerError
import services.system.api.APIMessage
import services.timeline.api.ValidateStepMessage
import services.timeline.objects.WriteStep
import services.training.objects.TrainingEffect

final case class ApplyTrainingEffectsMessage(step: WriteStep, effects: Vector[TrainingEffect])
    extends APIMessage[Either[CareerError, Unit]]:
  def plan(c: Connection): IO[Either[CareerError, Unit]] =
    val byId = effects.map(e => e.athleteId -> e).toMap
    (for
      _ <- EitherT(ValidateStepMessage(step).plan(c))
      players <- EitherT(GetAthletesMessage(step.at, byId.keySet).plan(c))
      _ <- EitherT.cond[IO](byId.size == effects.size && players.forall { p =>
        val effect = byId(p.id)
        effect.fitnessBefore == p.condition.fitness && effect.fitnessAfter >= 0 && effect.fitnessAfter <= 100
      }, (), CareerError.InvalidState("Invalid training effects"))
      updated = players.map(p => p.copy(condition = p.condition.copy(fitness = byId(p.id).fitnessAfter)))
      _ <- EitherT.liftF(AthleteVersionTable.appendChanged(c, step, updated))
    yield ()).value
