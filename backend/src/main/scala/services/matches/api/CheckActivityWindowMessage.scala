package services.matches.api

import cats.effect.IO
import java.sql.Connection
import services.career.objects.CareerError
import services.matches.objects.MatchState
import services.squad.objects.TeamId
import services.system.api.APIMessage
import services.timeline.objects.ReadAt

/** Check before requesting an AI reply. The commit rechecks the revision. */
final case class CheckActivityWindowMessage(at: ReadAt, teamId: TeamId)
    extends APIMessage[Either[CareerError, Unit]]:
  def plan(c: Connection): IO[Either[CareerError, Unit]] =
    HasPlayingMatchMessage(at).plan(c).flatMap {
      case true => IO.pure(Left(CareerError.InvalidState("请先完成进行中的比赛")))
      case false =>
        GetTeamFixturesMessage(at, teamId, at.instant, at.instant.plusNanos(1)).plan(c).map(_.flatMap { games =>
          Either.cond(!games.exists(_.state == MatchState.Scheduled), (),
            CareerError.InvalidState("已到本队开球时间，请先在比赛中心完成比赛"))
        })
    }
