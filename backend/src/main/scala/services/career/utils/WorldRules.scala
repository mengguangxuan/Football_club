package services.career.utils

import cats.effect.IO
import java.sql.Connection
import java.time.Instant
import services.career.objects.{CareerError, CareerSetup, CareerState, CompetitionSeason, Standing}
import services.career.objects.CareerError.*
import services.dressingroom.api.PrepareTeamRelationshipsMessage
import services.matches.objects.{Match, MatchState}
import services.squad.objects.CoachControl

private[career] object WorldRules:
  private[career] def requireThat(ok: Boolean, message: => String): Either[CareerError, Unit] =
    Either.cond(ok, (), InvalidInput(message))

  private[career] def initializeRelationships(connection: Connection, state: CareerState): IO[CareerState] =
    val teams = state.appointments.filter(a => a.control == CoachControl.Player && !a.startsAt.isAfter(state.at) &&
      a.endsAt.forall(_.isAfter(state.at))).map(_.teamId)
    PrepareTeamRelationshipsMessage(state, teams).plan(connection)

  private[career] def setup(input: CareerSetup): Either[CareerError, CareerState] =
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
      _ <- requireThat(input.teams.forall(_.board.forall(_.chairperson.trim.nonEmpty)), "Board chairperson must have a name")
      _ <- requireThat(input.squads.forall(s => athletes.contains(s.athleteId) && teams.contains(s.teamId) && validPeriod(s.startsAt, s.endsAt)), "Invalid squad membership")
      _ <- requireThat(input.appointments.forall(a => teams.contains(a.teamId) && coaches.contains(a.coachId) && validPeriod(a.startsAt, a.endsAt)), "Invalid coach appointment")
      _ <- requireThat(noOverlap(input.squads.groupBy(_.athleteId).values.map(_.map(s => s.startsAt -> s.endsAt))), "Overlapping athlete memberships")
      _ <- requireThat(noOverlap(input.appointments.groupBy(_.teamId).values.map(_.map(a => a.startsAt -> a.endsAt))), "Overlapping team appointments")
      _ <- requireThat(noOverlap(input.appointments.groupBy(_.coachId).values.map(_.map(a => a.startsAt -> a.endsAt))), "Overlapping coach appointments")
    yield CareerState(input.at, input.seed, input.athletes, input.teams, input.coaches, input.squads,
      input.appointments, Vector.empty, Vector.empty, Vector.empty, Vector.empty, Vector.empty)

  private def unique[A](values: Vector[A]): Boolean = values.distinct.size == values.size

  private def validPeriod(start: Instant, end: Option[Instant]): Boolean = end.forall(_.isAfter(start))

  private def noOverlap(groups: Iterable[Vector[(Instant, Option[Instant])]]): Boolean =
    groups.forall(_.sortBy(_._1).sliding(2).forall {
      case Vector((_, previousEnd), (nextStart, _)) => previousEnd.exists(end => !end.isAfter(nextStart))
      case _ => true
    })

  private[career] def addSeason(state: CareerState, season: CompetitionSeason): Either[CareerError, CareerState] =
    val p = season.points
    for
      _ <- requireThat(season.id.value.trim.nonEmpty && season.name.trim.nonEmpty && season.endsAt.isAfter(season.startsAt), "Invalid season")
      _ <- requireThat(season.teams.size >= 2 && season.teams.subsetOf(state.teams.map(_.id).toSet), "Invalid season teams")
      _ <- requireThat(p.win > p.draw && p.draw >= p.loss && p.loss >= 0, "Invalid points rule")
      _ <- requireThat(season.initialStandings.forall { rows =>
        rows.size == season.teams.size && rows.map(_.teamId).toSet == season.teams && rows.forall(s =>
          s.played == s.won + s.drawn + s.lost &&
          Vector(s.won, s.drawn, s.lost, s.goalsFor, s.goalsAgainst).forall(_ >= 0))
      }, "Invalid opening standings")
      _ <- requireThat(!state.seasons.exists(_.id == season.id), "Season ID already exists")
    yield state.copy(seasons = state.seasons :+ season)

  private[career] def standings(state: CareerState, season: CompetitionSeason): Vector[Standing] =
    val matches = state.matches.filter(_.seasonId == season.id)
    val opening = season.initialStandings.toVector.flatten.map(row => row.teamId -> row).toMap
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
      val initial = opening.getOrElse(team, Standing(team, 0, 0, 0, 0, 0, 0, 0))
      Standing(team, initial.played + results.size, initial.won + wins, initial.drawn + draws, initial.lost + losses,
        initial.goalsFor + results.map(_._1).sum, initial.goalsAgainst + results.map(_._2).sum,
        initial.points + wins * season.points.win + draws * season.points.draw + losses * season.points.loss)
    }.sortBy(row => (-row.points, row.goalsAgainst - row.goalsFor, -row.goalsFor, row.teamId.value))
