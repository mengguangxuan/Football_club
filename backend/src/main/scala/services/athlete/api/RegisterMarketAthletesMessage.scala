package services.athlete.api

import cats.data.EitherT
import cats.effect.IO
import java.sql.Connection
import services.athlete.objects.AthleteId
import services.athlete.tables.AthleteVersionTable.AthleteVersionTable
import services.athlete.tables.InitialRatingTable.InitialRatingTable
import services.career.objects.CareerError
import services.system.api.APIMessage
import services.timeline.api.ValidateStepMessage
import services.timeline.objects.WriteStep

final case class RegisterMarketAthletesMessage(step: WriteStep, opening: String, ids: Set[AthleteId])
    extends APIMessage[Either[CareerError, Unit]]:
  def plan(c: Connection) =
    (for
      _ <- EitherT(ValidateStepMessage(step).plan(c))
      existing <- EitherT.liftF(AthleteVersionTable.getManyAt(c, step.at, ids))
      players <- EitherT.liftF(InitialRatingTable.marketPlayers(c, opening, ids))
      _ <- EitherT.cond[IO](existing.isEmpty && players.size == ids.size, (),
        CareerError.InvalidState("转会市场球员重复或能力数据不完整"))
      _ <- EitherT(ValidateAthletesMessage(players).plan(c))
      _ <- EitherT.liftF(AthleteVersionTable.appendChanged(c, step, players))
    yield ()).value
