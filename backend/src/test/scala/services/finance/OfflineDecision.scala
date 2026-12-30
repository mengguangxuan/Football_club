package services.finance

import cats.effect.IO
import java.sql.Connection
import services.finance.api.DecisionRequest

object OfflineDecision:
  def apply(request: DecisionRequest, code: Option[String] = None)(c: Connection) =
    request.planWith(c, (_, _, _, choices) => IO.pure(IO {
      val choice = code.fold(choices.head)(id => choices.find(_.code == id).get)
      (choice, choice.explanation, false)
    }))
