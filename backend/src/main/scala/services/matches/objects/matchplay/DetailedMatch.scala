package services.matches.objects

import services.matches.objects.TimelineFact.given
import services.squad.objects.TeamId

import services.athlete.objects.{Athlete, AthleteId}
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class DetailedMatch(
  clock: MatchClock,
  phase: ManagerPhase,
  score: MatchResult,
  openingPlans: Vector[MatchPlan],
  participants: Vector[Athlete],
  playerStates: Vector[PlayerState],
  events: Vector[Timed[TimelineFact]],
  windowId: Option[Int] = None,
  restart: Option[RestartKind] = None,
  pending: Vector[MatchPlan] = Vector.empty
):
  def currentPlan(team: TeamId): Option[MatchPlan] =
    events.reverseIterator.collectFirst {
      case Timed(_, plan: MatchPlan) if plan.teamId == team => plan
    }.orElse(openingPlans.find(_.teamId == team))

  def substitutions(team: TeamId): Int =
    val bench = openingPlans.find(_.teamId == team).toVector.flatMap(_.lineup.substitutes).toSet
    playerStates.count(p => bench(p.athleteId) && p.enteredMs.isDefined)

  def appearances: Vector[PlayerState] = playerStates.filter(_.enteredMs.isDefined)
  def dismissed: Set[AthleteId] = playerStates.collect {
    case p if p.status == LineupStatus.Dismissed => p.athleteId
  }.toSet

object DetailedMatch:
  val incompatible = "此存档使用已停用的比赛格式。请保留原库并用原版本读取，或使用新库开局。"
  given Encoder[DetailedMatch] = deriveEncoder
  private val read = deriveDecoder[DetailedMatch].emap { detail =>
    Either.cond(PlayerState.consistent(detail.openingPlans, detail.playerStates, detail.phase, detail.clock.matchTimeMs),
      detail, "Player observations disagree with registration or match clock")
  }
  given Decoder[DetailedMatch] = Decoder.instance { cursor =>
    if cursor.keys.exists(_.exists(Set("players", "plans", "manager", "frames", "appearances", "simulation"))) then
      Left(io.circe.DecodingFailure(incompatible, cursor.history))
    else read(cursor)
  }
