package services.training.api

import cats.data.EitherT
import cats.effect.IO
import cats.syntax.all.*
import java.sql.Connection
import java.time.Instant
import services.athlete.api.{ApplyTrainingEffectsMessage, GetAthletesMessage}
import services.career.objects.{CareerError, CareerEvent}
import services.dressingroom.api.ReactToTrainingMessage
import services.squad.api.GetRegisteredSquadMessage
import services.system.api.APIMessage
import services.timeline.api.{AppendEventsMessage, ReserveRevisionMessage}
import services.timeline.objects.{Operation, ReadAt}
import services.training.objects.TrainingState
import services.training.tables.TrainingTable.TrainingTable
import services.training.utils.TrainingRules

final case class CompleteDueTrainingMessage(operation: Operation.Pending, from: ReadAt, target: Instant)
    extends APIMessage[Either[CareerError, Instant]]:
  def plan(c: Connection): IO[Either[CareerError, Instant]] =
    TrainingTable.read(c, from).flatMap { sessions =>
      val due = sessions.filter(t => t.state == TrainingState.Scheduled && !t.endsAt.isAfter(target))
        .sortBy(t => (t.endsAt, t.id.value))
      due.traverse_ { session =>
        for
          step <- EitherT(ReserveRevisionMessage(operation, session.endsAt).plan(c))
          start <- EitherT(GetRegisteredSquadMessage(step.at, session.teamId, session.startsAt).plan(c))
          end <- EitherT(GetRegisteredSquadMessage(step.at, session.teamId, session.endsAt).plan(c))
          eligible = session.participants.intersect(start.available).intersect(end.members)
          players <- EitherT(GetAthletesMessage(step.at, eligible).plan(c))
          reactions <- EitherT.liftF(ReactToTrainingMessage(step, session, players).plan(c))
          departed = reactions.collectFirst { case CareerEvent.AthleteActed(action) => action.athleteId }
          effects = TrainingRules.effects(session, players, departed)
          _ <- EitherT(ApplyTrainingEffectsMessage(step, effects).plan(c))
          _ <- EitherT.liftF(TrainingTable.append(c, step, session.copy(state = TrainingState.Completed(effects))))
          _ <- EitherT(AppendEventsMessage(step, CareerEvent.TrainingCompleted(session.id) +: reactions).plan(c))
        yield ()
      }.as(due.lastOption.fold(from.instant)(_.endsAt)).value
    }
