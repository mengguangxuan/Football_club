package services.athlete.api

import cats.data.EitherT
import cats.effect.IO
import java.sql.Connection
import services.athlete.tables.AthleteEffectTable.AthleteEffectTable
import services.athlete.tables.AthleteVersionTable.AthleteVersionTable
import services.career.objects.CareerError
import services.matches.api.GetSettledPlayersMessage
import services.matches.objects.MatchId
import services.system.api.APIMessage
import services.timeline.api.ValidateStepMessage
import services.timeline.objects.WriteStep

final case class ApplyMatchFatigueMessage(step: WriteStep, matchId: MatchId) extends APIMessage[Either[CareerError, Unit]]:
  def plan(connection: Connection): IO[Either[CareerError, Unit]] =
    (for
      _ <- EitherT(ValidateStepMessage(step).plan(connection))
      played <- EitherT(GetSettledPlayersMessage(step.at, matchId).plan(connection))
      ids = played.map(_.athleteId).toSet
      players <- EitherT(GetAthletesMessage(step.at, ids).plan(connection))
      updated <- EitherT(CalculateMatchFatigueMessage(players, played).plan(connection))
      claimed <- EitherT.liftF(AthleteEffectTable.claimMatch(connection, step, matchId, ids))
      _ <- EitherT.cond[IO](claimed, (), CareerError.Conflict("Match fatigue already applied"))
      _ <- EitherT.liftF(AthleteVersionTable.appendChanged(connection, step, updated))
    yield ()).value
