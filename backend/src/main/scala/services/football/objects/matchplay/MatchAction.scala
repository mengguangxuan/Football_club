package services.football.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

enum MatchAction:
  case PlanApplied(teamId: TeamId, planIndex: Int)
  case Substitution(teamId: TeamId, outgoing: Vector[AthleteId], incoming: Vector[AthleteId])
  case Recovery(teamId: TeamId, athleteId: AthleteId)
  case Pressure(teamId: TeamId, presser: AthleteId, target: AthleteId)
  case Progression(teamId: TeamId, passer: AthleteId, receiver: AthleteId)
  case Shot(teamId: TeamId, athleteId: AthleteId)
  case Goal(teamId: TeamId, athleteId: AthleteId)
  case FullTime

object MatchAction:
  given Encoder[MatchAction] = deriveEncoder
  given Decoder[MatchAction] = deriveDecoder
