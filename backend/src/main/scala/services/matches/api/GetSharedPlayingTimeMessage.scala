package services.matches.api

import cats.data.EitherT
import cats.effect.IO
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import io.circe.{Decoder, Encoder}
import java.sql.Connection
import java.time.Instant
import services.athlete.objects.AthleteId
import services.career.objects.CareerError
import services.matches.objects.apiTypes.SharedPlayingTime
import services.squad.objects.TeamId
import services.system.api.APIMessage
import services.timeline.objects.ReadAt

final case class GetSharedPlayingTimeMessage(at: ReadAt, teamId: TeamId, ids: Set[AthleteId],
    from: Instant, until: Instant) extends APIMessage[Either[CareerError, SharedPlayingTime]]:
  def plan(c: Connection): IO[Either[CareerError, SharedPlayingTime]] =
    (for
      _ <- EitherT.cond[IO](ids.size >= 2 && ids.size <= 11, (),
        CareerError.InvalidInput("请选择 2 至 11 名不同球员"))
      games <- EitherT(GetPlayerAppearanceHistoryMessage(at, teamId, ids, from, until).plan(c))
      together = games.filter(g => ids.subsetOf(g.members))
      known = together.filter(_.players.isDefined)
      intervals <- EitherT.liftF(BuildAppearanceIntervalsMessage(known, ids).plan(c))
    yield SharedPlayingTime(intervals.map(i => i.leftMs.toLong - i.enteredMs).sum, intervals,
      known.size, together.size - known.size, games.size - together.size)).value

object GetSharedPlayingTimeMessage:
  given Encoder[GetSharedPlayingTimeMessage] = deriveEncoder
  given Decoder[GetSharedPlayingTimeMessage] = deriveDecoder
