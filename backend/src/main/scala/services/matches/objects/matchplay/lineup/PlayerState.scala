package services.matches.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.athlete.objects.AthleteId

/** GRF observations for one registered player. No observations exist before kickoff. */
final case class PlayerState(
  athleteId: AthleteId,
  status: LineupStatus,
  enteredMs: Option[Int],
  leftMs: Option[Int],
  fitness: Double,
  cards: Int
):
  def durationAt(now: Int): Option[Int] = enteredMs.map(start => leftMs.getOrElse(now) - start)

object PlayerState:
  private[matches] def consistent(plans: Vector[MatchPlan], states: Vector[PlayerState],
      phase: ManagerPhase, now: Int): Boolean =
    if phase == ManagerPhase.PreMatch then states.isEmpty && now == 0
    else
      val registered = plans.flatMap(_.lineup.athleteIds)
      val starters = plans.flatMap(_.lineup.starters.map(_.athleteId)).toSet
      val ids = states.map(_.athleteId)
      registered.distinct.size == registered.size && ids.size == registered.size && ids.toSet == registered.toSet &&
        states.forall { p =>
          (!starters(p.athleteId) || p.enteredMs.contains(0)) &&
            p.enteredMs.forall(_ <= now) && p.leftMs.forall(_ <= now) &&
            (p.status match
              case LineupStatus.OnField(_) =>
                if phase == ManagerPhase.FullTime then p.leftMs.contains(now) else p.leftMs.isEmpty
              case _ => true)
        }

  given Encoder[PlayerState] = deriveEncoder
  given Decoder[PlayerState] = deriveDecoder[PlayerState].emap { p =>
    val valid = p.status match
      case LineupStatus.Substitute => p.enteredMs.isEmpty && p.leftMs.isEmpty
      case LineupStatus.OnField(_) => p.enteredMs.isDefined
      case LineupStatus.Withdrawn | LineupStatus.Dismissed => p.enteredMs.isDefined && p.leftMs.isDefined
    Either.cond(valid && p.enteredMs.forall(_ >= 0) && p.leftMs.forall(end => p.enteredMs.exists(_ <= end)) &&
      p.fitness.isFinite && p.cards >= 0, p, "Invalid GRF player state")
  }
