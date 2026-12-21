package services.competition.api

import cats.effect.IO
import java.sql.Connection
import services.career.objects.CareerError
import services.competition.objects.CompetitionSeason
import services.system.api.APIMessage

final case class ValidateSeasonMessage(season: CompetitionSeason) extends APIMessage[Either[CareerError, Unit]]:
  def plan(connection: Connection): IO[Either[CareerError, Unit]] = IO.delay {
    def requireThat(ok: Boolean, message: String): Either[CareerError, Unit] =
      Either.cond(ok, (), CareerError.InvalidInput(message))
    val p = season.points
    for
      _ <- requireThat(season.id.value.trim.nonEmpty && season.name.trim.nonEmpty && season.endsAt.isAfter(season.startsAt), "Invalid season")
      _ <- requireThat(season.teams.size >= 2, "Invalid season teams")
      _ <- requireThat(p.win > p.draw && p.draw >= p.loss && p.loss >= 0, "Invalid points rule")
      _ <- requireThat(season.initialStandings.forall { rows =>
        rows.size == season.teams.size && rows.map(_.teamId).toSet == season.teams && rows.forall(s =>
          s.played.toLong == s.won.toLong + s.drawn + s.lost &&
          Vector(s.won, s.drawn, s.lost, s.goalsFor, s.goalsAgainst).forall(_ >= 0))
      }, "Invalid opening standings")
    yield ()
  }
