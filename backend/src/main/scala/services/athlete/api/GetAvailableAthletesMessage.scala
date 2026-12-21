package services.athlete.api

import cats.effect.IO
import cats.syntax.all.*
import java.sql.Connection
import java.time.Instant
import services.career.objects.CareerError
import services.athlete.objects.AthleteId
import services.system.api.APIMessage
import services.timeline.objects.ReadAt

final case class GetAvailableAthletesMessage(at: ReadAt, ids: Set[AthleteId], effectiveAt: Instant)
    extends APIMessage[Either[CareerError, Set[AthleteId]]]:
  def plan(connection: Connection): IO[Either[CareerError, Set[AthleteId]]] =
    GetAthletesMessage(at, ids).plan(connection).flatMap(_.traverse(players =>
      FilterAvailableAthletesMessage(players, effectiveAt).plan(connection)))
