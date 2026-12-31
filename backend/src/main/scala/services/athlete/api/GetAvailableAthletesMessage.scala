package services.athlete.api

import cats.effect.IO
import cats.syntax.all.*
import java.sql.Connection
import java.time.Instant
import services.career.objects.CareerError
import services.athlete.objects.{Athlete, AthleteId}
import services.system.api.APIMessage
import services.timeline.objects.ReadAt

final case class GetAvailableAthletesMessage(at: ReadAt, ids: Set[AthleteId], effectiveAt: Instant)
    extends APIMessage[Either[CareerError, Vector[Athlete]]]:
  def plan(connection: Connection): IO[Either[CareerError, Vector[Athlete]]] =
    GetAthletesMessage(at, ids).plan(connection).flatMap(_.traverse(players =>
      FilterAvailableAthletesMessage(players, effectiveAt).plan(connection)
        .map(available => players.filter(p => available(p.id)))))
