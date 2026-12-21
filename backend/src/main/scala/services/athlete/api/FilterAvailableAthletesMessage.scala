package services.athlete.api

import cats.effect.IO
import java.sql.Connection
import java.time.Instant
import services.athlete.objects.{Athlete, AthleteId}
import services.system.api.APIMessage

final case class FilterAvailableAthletesMessage(players: Vector[Athlete], effectiveAt: Instant)
    extends APIMessage[Set[AthleteId]]:
  def plan(connection: Connection): IO[Set[AthleteId]] = IO.delay {
    players.iterator.filter(_.condition.unavailableUntil.forall(!_.isAfter(effectiveAt))).map(_.id).toSet
  }
