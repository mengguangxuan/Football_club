package services.training.utils

import java.time.Instant
import services.career.objects.CareerError
import services.athlete.objects.{Athlete, AthleteId}
import services.squad.objects.TeamId
import services.squad.objects.apiTypes.SquadAt
import services.training.objects.{FoundationExercise, TrainingContent, TrainingEffect, TrainingId, TrainingSession, TrainingState}
import services.career.objects.CareerError.*

private[training] object TrainingRules:
  private def requireThat(ok: Boolean, message: => String): Either[CareerError, Unit] =
    Either.cond(ok, (), InvalidInput(message))

  private[training] def schedule(
    at: Instant, sessions: Vector[TrainingSession], id: TrainingId, team: TeamId, starts: Instant, ends: Instant,
    content: TrainingContent, participants: Set[AthleteId], current: SquadAt, starting: SquadAt
  ): Either[CareerError, TrainingSession] =
    for
      appointment <- current.coach.toRight(Missing("No active coach for the team"))
      _ <- requireThat(id.value.trim.nonEmpty && !sessions.exists(_.id == id), "Invalid or duplicate training ID")
      _ <- requireThat(!starts.isBefore(at) && ends.isAfter(starts), "Training requires a future interval")
      _ <- requireThat(participants.nonEmpty && participants.subsetOf(starting.members), "Participants must belong to the squad")
      _ <- requireThat(!sessions.exists(t => t.participants.intersect(participants).nonEmpty && t.startsAt.isBefore(ends) && starts.isBefore(t.endsAt)), "A participant has overlapping training")
    yield TrainingSession(id, team, appointment, starts, ends, content, participants, TrainingState.Scheduled)

  def effects(session: TrainingSession, participants: Vector[Athlete], departed: Option[AthleteId]): Vector[TrainingEffect] =
    val adjustment = session.content match
      case TrainingContent.Foundation(FoundationExercise.Recovery) => 14
      case TrainingContent.Foundation(FoundationExercise.Conditioning) => -12
      case TrainingContent.Foundation(FoundationExercise.Technique) => -5
      case TrainingContent.Tactical(_, _, _, _) => -7
    participants.map { player =>
      val before = player.condition.fitness
      val applied = if departed.contains(player.id) then adjustment / 2 else adjustment
      TrainingEffect(player.id, before, (before + applied).max(0).min(100), Option.when(departed.contains(player.id))(true))
    }
