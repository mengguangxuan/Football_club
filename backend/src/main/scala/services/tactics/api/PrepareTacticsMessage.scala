package services.tactics.api

import cats.data.EitherT
import cats.effect.IO
import cats.syntax.all.*
import java.sql.Connection
import services.career.objects.CareerError
import services.tactics.objects.TacticId
import services.tactics.tables.TacticTable.TacticTable
import services.tactics.utils.TacticRules
import services.squad.api.ValidateRegisteredTeamsMessage
import services.squad.objects.TeamId
import services.system.api.APIMessage
import services.timeline.api.ValidateStepMessage
import services.timeline.objects.WriteStep

/** The opening transaction has already registered the teams. No coach authored the defaults. */
final case class PrepareTacticsMessage(step: WriteStep, teams: Vector[TeamId])
    extends APIMessage[Either[CareerError, Vector[TacticId]]]:
  def plan(connection: Connection): IO[Either[CareerError, Vector[TacticId]]] =
    (for
      _ <- EitherT(ValidateStepMessage(step).plan(connection))
      _ <- EitherT.cond[IO](step.at.revision == 0 && teams.distinct.size == teams.size, (),
        CareerError.InvalidInput("Expected distinct opening teams at revision zero"))
      _ <- EitherT(ValidateRegisteredTeamsMessage(step.at, teams.toSet).plan(connection))
      ids <- teams.traverse { team =>
        val tactic = TacticRules.opening(team)
        for
          _ <- EitherT.fromEither[IO](TacticRules.validate(tactic, None))
          _ <- EitherT.liftF(TacticTable.append(connection, step, team, None, tactic))
        yield tactic.id
      }
    yield ids).value
