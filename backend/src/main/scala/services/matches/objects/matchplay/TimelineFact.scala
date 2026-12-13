package services.matches.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.squad.objects.{AthleteId, TeamId}

// The union is for ordered replay. Each fact also has its own concrete type.
sealed trait TimelineFact

final case class PlanApplied(teamId: TeamId, planIndex: Int) extends TimelineFact
object PlanApplied:
  given Encoder[PlanApplied] = deriveEncoder
  given Decoder[PlanApplied] = deriveDecoder

final case class Substitution(teamId: TeamId, outgoing: Vector[AthleteId], incoming: Vector[AthleteId]) extends TimelineFact
object Substitution:
  given Encoder[Substitution] = deriveEncoder
  given Decoder[Substitution] = deriveDecoder

final case class Recovery(teamId: TeamId, athleteId: AthleteId) extends TimelineFact
object Recovery:
  given Encoder[Recovery] = deriveEncoder
  given Decoder[Recovery] = deriveDecoder

final case class Pressure(teamId: TeamId, presser: AthleteId, target: AthleteId) extends TimelineFact
object Pressure:
  given Encoder[Pressure] = deriveEncoder
  given Decoder[Pressure] = deriveDecoder

final case class Progression(teamId: TeamId, passer: AthleteId, receiver: AthleteId) extends TimelineFact
object Progression:
  given Encoder[Progression] = deriveEncoder
  given Decoder[Progression] = deriveDecoder

final case class Stop(teamId: TeamId, athleteId: AthleteId) extends TimelineFact
object Stop:
  given Encoder[Stop] = deriveEncoder
  given Decoder[Stop] = deriveDecoder

final case class Carry(teamId: TeamId, athleteId: AthleteId, direction: PitchDirection) extends TimelineFact
object Carry:
  given Encoder[Carry] = deriveEncoder
  given Decoder[Carry] = deriveDecoder

final case class Kickoff(teamId: TeamId) extends TimelineFact
object Kickoff:
  given Encoder[Kickoff] = deriveEncoder
  given Decoder[Kickoff] = deriveDecoder

case object HalfTime extends TimelineFact

final case class Goal(teamId: TeamId, credit: Option[GoalCredit]) extends TimelineFact
object Goal:
  given Encoder[Goal] = deriveEncoder
  private val current: Decoder[Goal] = deriveDecoder
  given Decoder[Goal] = Decoder.instance { cursor =>
    if cursor.downField("credit").succeeded then current(cursor)
    else for
      team <- cursor.get[TeamId]("teamId")
      scorer <- cursor.get[Option[AthleteId]]("athleteId")
    yield Goal(team, scorer.map(GoalCredit.ScoredBy.apply))
  }

case object FullTime extends TimelineFact

final case class Touch(by: AthleteId, at: Option[PitchPoint], kind: TouchKind) extends TimelineFact
object Touch:
  given Encoder[Touch] = deriveEncoder
  given Decoder[Touch] = deriveDecoder

final case class Pass(touch: Touch, intendedReceiver: Option[AthleteId], target: Option[PitchPoint]) extends TimelineFact
object Pass:
  given Encoder[Pass] = deriveEncoder
  given Decoder[Pass] = deriveDecoder

final case class Shot(touch: Touch, target: Option[ShotTarget]) extends TimelineFact
object Shot:
  given Encoder[Shot] = deriveEncoder
  given Decoder[Shot] = deriveDecoder

final case class Clearance(touch: Touch) extends TimelineFact
object Clearance:
  given Encoder[Clearance] = deriveEncoder
  given Decoder[Clearance] = deriveDecoder

final case class Foul(teamId: TeamId, offender: Option[AthleteId], victim: Option[AthleteId], at: Option[PitchPoint]) extends TimelineFact
object Foul:
  given Encoder[Foul] = deriveEncoder
  given Decoder[Foul] = deriveDecoder

final case class AdvantagePlayed(teamId: TeamId) extends TimelineFact
object AdvantagePlayed:
  given Encoder[AdvantagePlayed] = deriveEncoder
  given Decoder[AdvantagePlayed] = deriveDecoder

final case class CardShown(athleteId: AthleteId, color: CardColor) extends TimelineFact
object CardShown:
  given Encoder[CardShown] = deriveEncoder
  given Decoder[CardShown] = deriveDecoder

final case class RestartTaken(kind: RestartKind, teamId: TeamId, taker: Option[AthleteId], at: Option[PitchPoint]) extends TimelineFact
object RestartTaken:
  given Encoder[RestartTaken] = deriveEncoder
  given Decoder[RestartTaken] = deriveDecoder

object TimelineFact:
  given Encoder[TimelineFact] = deriveEncoder
  private val current: Decoder[TimelineFact] = deriveDecoder

  given Decoder[TimelineFact] = Decoder.instance { cursor =>
    // Old records identify the actor but do not independently establish a contact.
    val shot = cursor.downField("Shot")
    val pass = cursor.downField("Pass")
    val shoot = cursor.downField("Shoot")
    val goal = cursor.downField("TeamGoal")
    if cursor.keys.forall(_.size != 1) then current(cursor)
    else if goal.succeeded then goal.get[TeamId]("teamId").map(Goal(_, None))
    else if shoot.succeeded || (shot.succeeded && !shot.downField("touch").succeeded) then
      val source = if shoot.succeeded then shoot else shot
      for
        by <- source.get[AthleteId]("athleteId")
        target <- source.get[Option[ShotTarget]]("target")
      yield Shot(Touch(by, None, TouchKind.Unverified), target)
    else if pass.succeeded && !pass.downField("touch").succeeded then
      for
        by <- pass.get[AthleteId]("passer")
        target <- pass.get[PitchPoint]("target")
      yield Pass(Touch(by, None, TouchKind.Unverified), None, Some(target))
    else current(cursor)
  }
