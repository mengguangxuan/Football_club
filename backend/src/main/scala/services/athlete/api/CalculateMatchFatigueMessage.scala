package services.athlete.api

import cats.effect.IO
import java.sql.Connection
import services.athlete.objects.Athlete
import services.career.objects.CareerError
import services.matches.objects.apiTypes.PlayingTime
import services.system.api.APIMessage

/** Compute career fitness from confirmed entries, including a substitution at the final tick. */
final case class CalculateMatchFatigueMessage(athletes: Vector[Athlete], appearances: Vector[PlayingTime])
    extends APIMessage[Either[CareerError, Vector[Athlete]]]:
  def plan(connection: Connection): IO[Either[CareerError, Vector[Athlete]]] = IO {
    val costs = appearances.map(p => p.athleteId -> (if p.started then 12 else 7)).toMap
    if appearances.exists(_.durationMs.forall(_ < 0)) || costs.size != appearances.size then
      Left(CareerError.InvalidState("Expected unique confirmed appearances"))
    else if !costs.keySet.subsetOf(athletes.map(_.id).toSet) then
      Left(CareerError.InvalidState("Missing athlete for match fatigue"))
    else Right(athletes.map { athlete =>
      costs.get(athlete.id).fold(athlete) { cost =>
        val fitness = (athlete.condition.fitness - cost).max(0)
        athlete.copy(condition = athlete.condition.copy(fitness = fitness))
      }
    })
  }
