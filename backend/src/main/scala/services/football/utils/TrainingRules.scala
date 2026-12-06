package services.football.utils

import java.time.Instant
import services.football.objects.*
import services.football.objects.CareerError.*
import services.football.utils.WorldRules.*

private[football] object TrainingRules:
  private[football] def schedule(
    state: CareerState, id: TrainingId, team: TeamId, starts: Instant, ends: Instant,
    content: TrainingContent, participants: Set[AthleteId]
  ): Either[CareerError, CareerState] =
    for
      appointment <- coach(state, team, state.at).toRight(Missing("No active coach for the team"))
      _ <- requireThat(id.value.trim.nonEmpty && !state.training.exists(_.id == id), "Invalid or duplicate training ID")
      _ <- requireThat(!starts.isBefore(state.at) && ends.isAfter(starts), "Training requires a future interval")
      _ <- requireThat(participants.nonEmpty && participants.forall(member(state, team, _, starts)), "Participants must belong to the squad")
      _ <- requireThat(!state.training.exists(t => t.participants.intersect(participants).nonEmpty && t.startsAt.isBefore(ends) && starts.isBefore(t.endsAt)), "A participant has overlapping training")
      _ <- content match
        case TrainingContent.Foundation(_) => Right(())
        case TrainingContent.Tactical(_, tactic, version, slots) =>
          requireThat(slots.nonEmpty && state.tactics.exists(t => t.id == tactic && t.version == version && slots.subsetOf(t.formation.slots.map(_.id).toSet)), "Unknown tactic, version or slots")
    yield state.copy(training = state.training :+ TrainingSession(id, team, appointment, starts, ends, content, participants, TrainingState.Scheduled))

  private[football] def advance(state: CareerState, target: Instant): Either[CareerError, Vector[(CareerState, Vector[CareerEvent])]] =
    val dueFixture = state.matches.filter(m => m.state == MatchState.Scheduled && !m.kickoff.isAfter(target))
      .map(_.kickoff).minOption
    for
      _ <- requireThat(target.isAfter(state.at), "Calendar must advance")
      _ <- requireThat(!state.matches.exists(_.state.isInstanceOf[MatchState.Playing]), "Finish the current match first")
      _ <- requireThat(dueFixture.forall(kickoff => !kickoff.isBefore(target)), "Advance up to the next kickoff and resolve that match first")
    yield
      val sessions = state.training.filter(t => t.state == TrainingState.Scheduled && !t.endsAt.isAfter(target))
        .sortBy(t => (t.endsAt, t.id.value))
      val history = sessions.foldLeft(Vector.empty[(CareerState, Vector[CareerEvent])]) { (frames, session) =>
        val previous = frames.lastOption.map(_._1).getOrElse(state)
        val prepared = RelationshipRules.establish(previous, session.teamId)
        val departure = RelationshipRules.onTraining(prepared, session)
        val events = Vector(CareerEvent.TrainingCompleted(session.id)) ++
          RelationshipRules.changes(previous, prepared) ++ departure.map(CareerEvent.AthleteActed.apply)
        frames :+ (complete(prepared, session, departure.map(_.athleteId)) -> events)
      }
      val latest = history.lastOption.map(_._1).getOrElse(state)
      if latest.at == target then history
      else history :+ (latest.copy(at = target) -> Vector(CareerEvent.CalendarAdvanced))

  private def complete(state: CareerState, session: TrainingSession, departed: Option[AthleteId]): CareerState =
    val adjustment = session.content match
      case TrainingContent.Foundation(FoundationExercise.Recovery) => 14
      case TrainingContent.Foundation(FoundationExercise.Conditioning) => -12
      case TrainingContent.Foundation(FoundationExercise.Technique) => -5
      case TrainingContent.Tactical(_, _, _, _) => -7
    val effects = state.athletes.collect {
      case player if RelationshipRules.takesPart(state, session, player) =>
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
