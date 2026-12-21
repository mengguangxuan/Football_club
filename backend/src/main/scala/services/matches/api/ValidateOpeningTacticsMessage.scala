package services.matches.api

import cats.effect.IO
import java.sql.Connection
import services.career.objects.CareerError
import services.matches.objects.Tactic
import services.matches.utils.TacticRules
import services.system.api.APIMessage

final case class ValidateOpeningTacticsMessage(tactics: Vector[Tactic]) extends APIMessage[Either[CareerError, Vector[Tactic]]]:
  override def plan(connection: Connection): IO[Either[CareerError, Vector[Tactic]]] = IO.delay {
    tactics.foldLeft(Right(Vector.empty): Either[CareerError, Vector[Tactic]]) { (result, tactic) =>
      result.flatMap { accepted =>
        TacticRules.validate(tactic, accepted.findLast(_.id == tactic.id)).map(_ => accepted :+ tactic)
      }
    }
  }
