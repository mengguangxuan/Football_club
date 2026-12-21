package services.training.utils

import cats.effect.IO
import cats.syntax.all.*
import java.sql.Connection
import java.time.Instant
import services.career.objects.{CareerError, CareerEvent, CareerState}
import services.career.objects.apiTypes.CareerChange
import services.dressingroom.api.ReactToTrainingMessage
import services.squad.api.GetSquadAtMessage
import services.athlete.objects.{Athlete, AthleteId}
import services.squad.objects.TeamId
import services.squad.objects.apiTypes.SquadAt
import services.training.objects.{FoundationExercise, TrainingContent, TrainingEffect, TrainingId, TrainingSession, TrainingState}
import services.career.objects.CareerError.*

private[training] object TrainingRules:
  private def requireThat(ok: Boolean, message: => String): Either[CareerError, Unit] =
    Either.cond(ok, (), InvalidInput(message))

  private[training] def schedule(
    state: CareerState, id: TrainingId, team: TeamId, starts: Instant, ends: Instant,
    content: TrainingContent, participants: Set[AthleteId], current: SquadAt, starting: SquadAt
  ): Either[CareerError, CareerState] =
    for
      appointment <- current.coach.toRight(Missing("No active coach for the team"))
      _ <- requireThat(id.value.trim.nonEmpty && !state.training.exists(_.id == id), "Invalid or duplicate training ID")
      _ <- requireThat(!starts.isBefore(state.at) && ends.isAfter(starts), "Training requires a future interval")
      _ <- requireThat(participants.nonEmpty && participants.subsetOf(starting.members), "Participants must belong to the squad")
      _ <- requireThat(!state.training.exists(t => t.participants.intersect(participants).nonEmpty && t.startsAt.isBefore(ends) && starts.isBefore(t.endsAt)), "A participant has overlapping training")
      _ <- content match
        case TrainingContent.Foundation(_) => Right(())
        case TrainingContent.Tactical(_, tactic, version, slots) =>
          requireThat(slots.nonEmpty && state.tactics.exists(t => t.id == tactic && t.version == version && slots.subsetOf(t.formation.slots.map(_.id).toSet)), "Unknown tactic, version or slots")
    yield state.copy(training = state.training :+ TrainingSession(id, team, appointment, starts, ends, content, participants, TrainingState.Scheduled))

  private[training] def completeDue(connection: Connection, state: CareerState, target: Instant): IO[Vector[CareerChange]] =
    val sessions = state.training.filter(t => t.state == TrainingState.Scheduled && !t.endsAt.isAfter(target))
      .sortBy(t => (t.endsAt, t.id.value))
    sessions.foldLeftM(Vector.empty[CareerChange]) { (frames, session) =>
      val previous = frames.lastOption.map(_.state).getOrElse(state)
      val starting = GetSquadAtMessage(previous.squads, previous.appointments, previous.athletes, session.teamId, session.startsAt).plan(connection)
      val ending = GetSquadAtMessage(previous.squads, previous.appointments, previous.athletes, session.teamId, session.endsAt).plan(connection)
      (starting, ending).tupled.flatMap { (start, end) =>
        val eligible = session.participants.intersect(start.available).intersect(end.members)
        val participants = previous.athletes.filter(player => eligible.contains(player.id))
        ReactToTrainingMessage(previous, session, participants).plan(connection).map { reaction =>
          val departed = reaction.events.collectFirst { case CareerEvent.AthleteActed(action) => action.athleteId }
          val next = complete(reaction.state, session, participants, departed)
          frames :+ CareerChange(next, CareerEvent.TrainingCompleted(session.id) +: reaction.events)
        }
      }
    }

  private def complete(state: CareerState, session: TrainingSession, participants: Vector[Athlete],
    departed: Option[AthleteId]): CareerState =
    val adjustment = session.content match
      case TrainingContent.Foundation(FoundationExercise.Recovery) => 14
      case TrainingContent.Foundation(FoundationExercise.Conditioning) => -12
      case TrainingContent.Foundation(FoundationExercise.Technique) => -5
      case TrainingContent.Tactical(_, _, _, _) => -7
    val effects = participants.map { player =>
      val before = player.condition.fitness
      val applied = if departed.contains(player.id) then adjustment / 2 else adjustment
      TrainingEffect(player.id, before, (before + applied).max(0).min(100), Option.when(departed.contains(player.id))(true))
    }
    val fitness = effects.map(effect => effect.athleteId -> effect.fitnessAfter).toMap
    val athletes = state.athletes.map { player =>
      fitness.get(player.id).fold(player)(value => player.copy(condition = player.condition.copy(fitness = value)))
    }
    val training = state.training.map { item =>
      if item.id == session.id then item.copy(state = TrainingState.Completed(effects)) else item
    }
    state.copy(at = session.endsAt, athletes = athletes, training = training)
