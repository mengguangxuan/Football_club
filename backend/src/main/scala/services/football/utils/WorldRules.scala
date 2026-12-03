package services.football.utils

import java.time.Instant
import services.football.objects.*
import services.football.objects.WorldError.*
import services.football.objects.apiTypes.CoachCommitmentView

private[football] object WorldRules:
  private[football] def requireThat(ok: Boolean, message: => String): Either[WorldError, Unit] =
    Either.cond(ok, (), InvalidInput(message))

  private[football] def active(start: Instant, end: Option[Instant], at: Instant): Boolean =
    !start.isAfter(at) && end.forall(_.isAfter(at))

  private[football] def member(state: WorldState, team: TeamId, athlete: AthleteId, at: Instant): Boolean =
    state.squads.exists(m => m.teamId == team && m.athleteId == athlete && active(m.startsAt, m.endsAt, at))

  private[football] def coach(state: WorldState, team: TeamId, at: Instant): Option[CoachAppointment] =
    state.appointments.find(a => a.teamId == team && active(a.startsAt, a.endsAt, at))

  private[football] def available(athlete: Athlete, at: Instant): Boolean =
    athlete.condition.unavailableUntil.forall(until => !until.isAfter(at))

  private[football] def setup(input: WorldSetup): Either[WorldError, WorldState] =
    val athletes = input.athletes.map(_.id)
    val teams = input.teams.map(_.id)
    val coaches = input.coaches.map(_.id)
    val identifiers = athletes.map(_.value) ++ teams.map(_.value) ++ coaches.map(_.value)
    val validProfiles = input.athletes.forall { player =>
      val a = player.attributes
      val ratings = Vector(a.passing, a.pace, a.tackling, a.finishing, a.positioning, a.goalkeeping, player.condition.fitness)
      player.profile.name.trim.nonEmpty && ratings.forall(n => n >= 0 && n <= 100) &&
        player.profile.positions.nonEmpty &&
        unique(player.profile.positions.map(_.position)) &&
        player.profile.positions.forall(p => p.proficiency >= 0 && p.proficiency <= 100)
    }
    for
      _ <- requireThat(teams.size >= 2 && identifiers.forall(_.trim.nonEmpty), "At least two teams and nonempty IDs are required")
      _ <- requireThat(unique(athletes) && unique(teams) && unique(coaches), "Entity IDs must be unique within their type")
      _ <- requireThat(validProfiles && input.teams.forall(_.name.trim.nonEmpty) && input.coaches.forall(_.name.trim.nonEmpty), "Invalid profile or rating")
      _ <- requireThat(input.squads.forall(s => athletes.contains(s.athleteId) && teams.contains(s.teamId) && validPeriod(s.startsAt, s.endsAt)), "Invalid squad membership")
      _ <- requireThat(input.appointments.forall(a => teams.contains(a.teamId) && coaches.contains(a.coachId) && validPeriod(a.startsAt, a.endsAt)), "Invalid coach appointment")
      _ <- requireThat(noOverlap(input.squads.groupBy(_.athleteId).values.map(_.map(s => s.startsAt -> s.endsAt))), "Overlapping athlete memberships")
      _ <- requireThat(noOverlap(input.appointments.groupBy(_.teamId).values.map(_.map(a => a.startsAt -> a.endsAt))), "Overlapping team appointments")
      _ <- requireThat(noOverlap(input.appointments.groupBy(_.coachId).values.map(_.map(a => a.startsAt -> a.endsAt))), "Overlapping coach appointments")
    yield WorldState(input.at, input.seed, input.athletes, input.teams, input.coaches, input.squads,
      input.appointments, Vector.empty, Vector.empty, Vector.empty, Vector.empty, Vector.empty)

  private def unique[A](values: Vector[A]): Boolean = values.distinct.size == values.size

  private def validPeriod(start: Instant, end: Option[Instant]): Boolean = end.forall(_.isAfter(start))

  private def noOverlap(groups: Iterable[Vector[(Instant, Option[Instant])]]): Boolean =
    groups.forall(_.sortBy(_._1).sliding(2).forall {
      case Vector((_, previousEnd), (nextStart, _)) => previousEnd.exists(end => !end.isAfter(nextStart))
      case _ => true
    })

  private[football] def addSeason(state: WorldState, season: CompetitionSeason): Either[WorldError, WorldState] =
    val p = season.points
    for
      _ <- requireThat(season.id.value.trim.nonEmpty && season.name.trim.nonEmpty && season.endsAt.isAfter(season.startsAt), "Invalid season")
      _ <- requireThat(season.teams.size >= 2 && season.teams.subsetOf(state.teams.map(_.id).toSet), "Invalid season teams")
      _ <- requireThat(p.win > p.draw && p.draw >= p.loss && p.loss >= 0, "Invalid points rule")
      _ <- requireThat(!state.seasons.exists(_.id == season.id), "Season ID already exists")
    yield state.copy(seasons = state.seasons :+ season)

  private[football] def saveTactic(state: WorldState, tactic: Tactic): Either[WorldError, WorldState] =
    val slots = tactic.formation.slots
    val ids = slots.map(_.id)
    val points = slots.flatMap(slot => Vector(slot.inPossession, slot.outOfPossession))
    val previous = state.tactics.filter(_.id == tactic.id).map(_.version).maxOption.getOrElse(0)
    for
      _ <- requireThat(tactic.id.value.trim.nonEmpty && tactic.version == previous + 1, "Tactic version must be the next version")
      _ <- requireThat(slots.size == 11 && unique(ids) && ids.forall(_.trim.nonEmpty) && slots.count(_.position == Position.Goalkeeper) == 1, "Formation requires eleven unique slots and one goalkeeper")
      _ <- requireThat(points.forall(p => p.x >= 0 && p.x <= 100 && p.y >= 0 && p.y <= 100), "Pitch coordinates must be between 0 and 100")
      _ <- requireThat(unique(tactic.positions.map(_.slotId)) && tactic.positions.forall(p => ids.contains(p.slotId)), "Invalid position instruction")
    yield state.copy(tactics = state.tactics :+ tactic)

  private[football] def scheduleMatch(state: WorldState, id: MatchId, seasonId: SeasonId, home: TeamId, away: TeamId, kickoff: Instant): Either[WorldError, WorldState] =
    for
      season <- state.seasons.find(_.id == seasonId).toRight(Missing("Season not found"))
      _ <- requireThat(id.value.trim.nonEmpty && !state.matches.exists(_.id == id), "Invalid or duplicate match ID")
      _ <- requireThat(home != away && season.teams.contains(home) && season.teams.contains(away), "Teams must be distinct season participants")
      _ <- requireThat(!kickoff.isBefore(state.at) && !kickoff.isBefore(season.startsAt) && kickoff.isBefore(season.endsAt), "Kickoff is outside the available season dates")
      _ <- requireThat(!state.matches.exists(m => m.kickoff == kickoff && Set(m.home, m.away).intersect(Set(home, away)).nonEmpty), "A team already plays at this kickoff")
    yield state.copy(matches = state.matches :+ Match(id, seasonId, home, away, kickoff, MatchState.Scheduled))

  private[football] def transfer(state: WorldState, athlete: AthleteId, destination: TeamId): Either[WorldError, WorldState] =
    val current = state.squads.find(m => m.athleteId == athlete && active(m.startsAt, m.endsAt, state.at))
    for
      _ <- requireThat(state.athletes.exists(_.id == athlete) && state.teams.exists(_.id == destination), "Unknown athlete or destination")
      _ <- requireThat(!current.exists(_.teamId == destination), "Athlete already belongs to destination")
      _ <- requireThat(!state.squads.exists(m => m.athleteId == athlete && m.startsAt.isAfter(state.at)), "Athlete has a future membership")
      _ <- requireThat(!state.matches.exists(_.state.isInstanceOf[MatchState.Playing]), "Transfers require a calendar break")
    yield
      val closed = state.squads.flatMap { membership =>
        if !current.contains(membership) then Some(membership)
        else Option.when(membership.startsAt.isBefore(state.at))(membership.copy(endsAt = Some(state.at)))
      }
      state.copy(squads = closed :+ SquadMembership(athlete, destination, state.at, None))

  private[football] def appoint(state: WorldState, team: TeamId, replacement: CoachId, control: CoachControl): Either[WorldError, WorldState] =
    val current = coach(state, team, state.at)
    for
      _ <- requireThat(state.teams.exists(_.id == team) && state.coaches.exists(_.id == replacement), "Unknown team or coach")
      _ <- requireThat(!state.appointments.exists(a => a.coachId == replacement && a.teamId != team && active(a.startsAt, a.endsAt, state.at)), "Coach already serves another team")
      _ <- requireThat(!state.appointments.exists(a => (a.coachId == replacement || a.teamId == team) && a.startsAt.isAfter(state.at)), "Conflicting future appointment")
      _ <- requireThat(!state.matches.exists(_.state.isInstanceOf[MatchState.Playing]), "Appointments require a calendar break")
    yield
      val previous = state.appointments.flatMap { appointment =>
        if !current.contains(appointment) then Some(appointment)
        else Option.when(appointment.startsAt.isBefore(state.at))(appointment.copy(endsAt = Some(state.at)))
      }
      state.copy(appointments = previous :+ CoachAppointment(replacement, team, state.at, None, control))

  private[football] def conversation(state: WorldState, team: TeamId, athlete: AthleteId, statement: String,
    reply: String, commitment: Option[StartCommitment]
  ): Either[WorldError, WorldState] =
    for
      appointment <- coach(state, team, state.at).toRight(Missing("No active coach for the team"))
      _ <- requireThat(member(state, team, athlete, state.at), "Athlete is outside this squad")
      _ <- requireThat(statement.trim.nonEmpty && reply.trim.nonEmpty && statement.length <= 4000 && reply.length <= 4000, "Conversation text is invalid")
      _ <- requireThat(commitment.forall(c => c.minimumStarts > 0 && c.through.isAfter(state.at)), "Invalid appearance commitment")
    yield
      val prior = state.matches.filter(_.state != MatchState.Scheduled).map(_.id).toSet
      state.copy(conversations = state.conversations :+
        CoachConversation(appointment, athlete, state.at, statement.trim, reply.trim, commitment, prior))

  private[football] def commitments(state: WorldState, team: TeamId): Vector[CoachCommitmentView] =
    state.conversations.filter(_.coach.teamId == team).flatMap { record =>
      record.commitment.map { promise =>
        val starts = state.matches.count { fixture =>
          val withinPeriod = !fixture.kickoff.isBefore(record.at) && !fixture.kickoff.isAfter(promise.through)
          withinPeriod && !record.priorMatchIds.contains(fixture.id) && (fixture.state match
            case MatchState.Finished(_, Some(detail)) =>
              detail.plans.find(_.teamId == team).exists(_.lineup.starters.exists(_.athleteId == record.athleteId))
            case _ => false)
        }
        val status =
          if starts >= promise.minimumStarts then CommitmentStatus.Fulfilled
          else if state.at.isAfter(promise.through) then CommitmentStatus.Expired
          else CommitmentStatus.Pending
        CoachCommitmentView(record, starts, status)
      }
    }

  private[football] def standings(state: WorldState, season: CompetitionSeason): Vector[Standing] =
    val matches = state.matches.filter(_.seasonId == season.id)
    season.teams.toVector.map { team =>
      val results = matches.collect {
        case Match(_, _, home, away, _, MatchState.Finished(result, _)) if home == team =>
          result.homeGoals -> result.awayGoals
        case Match(_, _, home, away, _, MatchState.Finished(result, _)) if away == team =>
          result.awayGoals -> result.homeGoals
      }
      val wins = results.count((own, other) => own > other)
      val draws = results.count((own, other) => own == other)
      val losses = results.size - wins - draws
      Standing(team, results.size, wins, draws, losses, results.map(_._1).sum, results.map(_._2).sum,
        wins * season.points.win + draws * season.points.draw + losses * season.points.loss)
    }.sortBy(row => (-row.points, row.goalsAgainst - row.goalsFor, -row.goalsFor, row.teamId.value))
