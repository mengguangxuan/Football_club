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
  case Shot(teamId: TeamId, athleteId: AthleteId, target: Option[ShotTarget])
  case Pass(teamId: TeamId, passer: AthleteId, target: PitchPoint)
  case Stop(teamId: TeamId, athleteId: AthleteId)
  case Carry(teamId: TeamId, athleteId: AthleteId, direction: PitchDirection)
  case Kickoff(teamId: TeamId)
  case HalfTime
  case Goal(teamId: TeamId, athleteId: Option[AthleteId])
  case FullTime

object MatchAction:
  given Encoder[MatchAction] = deriveEncoder
  private val currentDecoder: Decoder[MatchAction] = deriveDecoder

  given Decoder[MatchAction] = Decoder.instance { cursor =>
    val teamGoal = cursor.downField("TeamGoal")
    val shoot = cursor.downField("Shoot")
    if teamGoal.succeeded then teamGoal.get[TeamId]("teamId").map(Goal(_, None))
    else if shoot.succeeded then
      for
        teamId <- shoot.get[TeamId]("teamId")
        athleteId <- shoot.get[AthleteId]("athleteId")
        target <- shoot.get[ShotTarget]("target")
      yield Shot(teamId, athleteId, Some(target))
    else currentDecoder(cursor)
  }
