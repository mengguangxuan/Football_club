package services.matches.objects

import services.squad.objects.{AthleteId, TeamId}
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

enum MatchAction:
  case PlanApplied(teamId: TeamId, planIndex: Int)
  case Substitution(teamId: TeamId, outgoing: Vector[AthleteId], incoming: Vector[AthleteId])
  case Recovery(teamId: TeamId, athleteId: AthleteId)
  case Pressure(teamId: TeamId, presser: AthleteId, target: AthleteId)
  case Progression(teamId: TeamId, passer: AthleteId, receiver: AthleteId)
  case Shot(teamId: TeamId, athleteId: AthleteId)
  case Pass(teamId: TeamId, passer: AthleteId, target: PitchPoint)
  case Stop(teamId: TeamId, athleteId: AthleteId)
  case Carry(teamId: TeamId, athleteId: AthleteId, direction: PitchDirection)
  case Shoot(teamId: TeamId, athleteId: AthleteId, target: ShotTarget)
  case Kickoff(teamId: TeamId)
  case HalfTime
  case Goal(teamId: TeamId, athleteId: AthleteId)
  case TeamGoal(teamId: TeamId)
  case FullTime

object MatchAction:
  given Encoder[MatchAction] = deriveEncoder
  given Decoder[MatchAction] = deriveDecoder
