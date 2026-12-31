package services.matches.api

import cats.effect.IO
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import java.sql.Connection
import services.athlete.objects.AthleteId
import services.matches.objects.apiTypes.{AppearanceGame, SharedInterval}
import services.system.api.APIMessage

/** Intersect one or more players' half-open intervals. A zero-length entry is still visible in the history. */
final case class BuildAppearanceIntervalsMessage(games: Vector[AppearanceGame], ids: Set[AthleteId])
    extends APIMessage[Vector[SharedInterval]]:
  def plan(c: Connection): IO[Vector[SharedInterval]] = IO.delay {
    games.flatMap { game =>
      val intervals = game.players.toVector.flatten.filter(p => ids(p.athleteId)).flatMap { p =>
        for start <- p.enteredMs; end <- p.leftMs yield (p.athleteId, start, end)
      }
      if intervals.isEmpty || intervals.map(_._1).toSet != ids then None
      else
        val start = intervals.map(_._2).max
        val end = intervals.map(_._3).min
        Option.when(start < end)(SharedInterval(game.matchId, start, end))
    }
  }

object BuildAppearanceIntervalsMessage:
  given Encoder[BuildAppearanceIntervalsMessage] = deriveEncoder
  given Decoder[BuildAppearanceIntervalsMessage] = deriveDecoder
