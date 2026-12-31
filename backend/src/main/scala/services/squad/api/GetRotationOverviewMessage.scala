package services.squad.api

import cats.data.EitherT
import cats.effect.IO
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import io.circe.{Decoder, Encoder}
import java.sql.Connection
import java.time.Instant
import services.athlete.api.GetConditionHistoryMessage
import services.career.objects.CareerError
import services.matches.api.GetPlayerAppearanceHistoryMessage
import services.squad.objects.TeamId
import services.squad.objects.apiTypes.RotationPlayer
import services.squad.utils.RotationRules
import services.system.api.APIMessage
import services.timeline.objects.ReadAt

final case class GetRotationOverviewMessage(at: ReadAt, teamId: TeamId, from: Instant, until: Instant)
    extends APIMessage[Either[CareerError, Vector[RotationPlayer]]]:
  def plan(c: Connection): IO[Either[CareerError, Vector[RotationPlayer]]] =
    (for
      _ <- EitherT.cond[IO](from.isBefore(until) && !from.isAfter(at.instant), (),
        CareerError.InvalidInput("请选择有效的历史时段"))
      squad <- EitherT(GetRegisteredSquadMessage(at, teamId, at.instant).plan(c))
      result <- if squad.members.isEmpty then EitherT.rightT[IO, CareerError](Vector.empty[RotationPlayer])
        else for
          history <- EitherT(GetConditionHistoryMessage(at, squad.members, from, at.instant.plusNanos(1)).plan(c))
          games <- EitherT(GetPlayerAppearanceHistoryMessage(at, teamId, squad.members, from, until).plan(c))
        yield RotationRules.overview(squad, history, games)
    yield result).value

object GetRotationOverviewMessage:
  given Encoder[GetRotationOverviewMessage] = deriveEncoder
  given Decoder[GetRotationOverviewMessage] = deriveDecoder
