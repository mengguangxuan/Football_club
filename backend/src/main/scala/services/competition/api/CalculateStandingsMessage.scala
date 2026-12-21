package services.competition.api

import cats.effect.IO
import java.sql.Connection
import services.competition.objects.{CompetitionSeason, Standing}
import services.matches.objects.apiTypes.SeasonResult
import services.system.api.APIMessage

final case class CalculateStandingsMessage(season: CompetitionSeason, matches: Vector[SeasonResult])
    extends APIMessage[Vector[Standing]]:
  def plan(connection: Connection): IO[Vector[Standing]] = IO.delay {
    val opening = season.initialStandings.toVector.flatten.map(row => row.teamId -> row).toMap
    season.teams.toVector.map { team =>
      val results = matches.collect {
        case SeasonResult(_, home, away, result) if home == team =>
          result.homeGoals -> result.awayGoals
        case SeasonResult(_, home, away, result) if away == team =>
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
  }
