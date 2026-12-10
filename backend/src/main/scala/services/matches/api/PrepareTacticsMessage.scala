package services.matches.api

import cats.effect.IO
import java.sql.Connection
import services.career.objects.{CareerError, CareerState}
import services.matches.objects.Tactic
import services.matches.utils.TacticRules
import services.system.api.APIMessage

final case class PrepareTacticsMessage(state: CareerState, tactics: Vector[Tactic]) extends APIMessage[Either[CareerError, CareerState]]:
  override def plan(connection: Connection): IO[Either[CareerError, CareerState]] = IO.delay {
    tactics.foldLeft(Right(state): Either[CareerError, CareerState])((result, tactic) => result.flatMap(TacticRules.saveTactic(_, tactic)))
  }
