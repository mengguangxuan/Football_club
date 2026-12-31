package services.dressingroom.utils

import java.time.Duration
import java.time.Instant
import services.dressingroom.objects.{AthleteAction, AthleteActionKind, PublicStatement, PublicStatementChannel, PublicStatementStance, Relationship, RelationshipPerson}
import services.matches.objects.MatchId
import services.athlete.objects.{Athlete, AthleteId, Position}
import services.squad.objects.{CoachAppointment, CoachControl, CoachId, TeamId}
import services.squad.objects.apiTypes.SquadAt
import services.training.objects.TrainingSession
import services.dressingroom.objects.AthleteActionKind.*
import services.dressingroom.objects.RelationshipPerson.Player

private[dressingroom] object RelationshipRules:
  val initialCompetition = -20
  val initialSupport = 10
  val earlyDepartureThreshold = -20

  def establish(relationships: Vector[Relationship], seed: Long, athletes: Vector[Athlete], team: TeamId, roster: SquadAt): Vector[Relationship] =
    if !roster.coach.exists(_.control == CoachControl.Player) ||
      relationships.exists {
        case Relationship(t, Player(_), Player(_), _) => t == team
        case _ => false
      } then relationships
    else
      val squad = athletes.filter(a => roster.members.contains(a.id))
      val contenders = squad.filter { player =>
        val position = player.profile.positions.maxBy(_.proficiency).position
        Set(Position.CentralMidfield, Position.AttackingMidfield, Position.Winger, Position.Striker).contains(position)
      }.sortBy(a => (-influence(a), a.id.value))
      contenders.take(2) match
        case Vector(first, second) if influence(first) - influence(second) <= 8 &&
            squad.count(a => influence(a) > influence(second)) <= 4 =>
          val rivalry = Vector(
            Relationship(team, Player(first.id), Player(second.id), initialCompetition),
            Relationship(team, Player(second.id), Player(first.id), initialCompetition)
          )
          val followers = squad.filterNot(a => a.id == first.id || a.id == second.id).flatMap { player =>
            val affinities = new scala.util.Random(seed ^ (team.value, player.id.value).hashCode.toLong)
            affinities.nextInt(6) match
              case 0 => Some(Relationship(team, Player(player.id), Player(first.id), initialSupport))
              case 1 => Some(Relationship(team, Player(player.id), Player(second.id), initialSupport))
              case _ => None
          }
          relationships ++ rivalry ++ followers
        case _ => relationships

  private[dressingroom] def onTraining(relationships: Vector[Relationship], session: TrainingSession, participants: Vector[Athlete]): Option[AthleteAction] =
    val time = session.startsAt.plus(Duration.between(session.startsAt, session.endsAt).dividedBy(2))
    val participantIds = participants.map(_.id).toSet
    val candidates = participants.filter(_.condition.fitness <= 65)
      .sortBy(a => (a.condition.fitness, a.id.value))
    candidates.iterator.flatMap { player =>
      relationships.collectFirst {
        case Relationship(team, Player(from), Player(other), score)
            if team == session.teamId && from == player.id && score <= earlyDepartureThreshold &&
              participantIds.contains(other) =>
          AthleteAction(player.id, team, time, AthleteActionKind.LeaveTrainingEarly(session.id), Some(Player(other)))
      }
    }.nextOption()

  def afterMatch(at: Instant, active: CoachAppointment,
    waiting: Map[AthleteId, Vector[MatchId]]): Vector[AthleteAction] =
    waiting.toVector.sortBy(_._1.value).flatMap { (player, streak) =>
      playingTimeReactions(player, active.teamId, at, active.coachId, streak)
    }

  private def playingTimeReactions(
    athleteId: AthleteId, team: TeamId, at: java.time.Instant, coachId: CoachId, streak: Vector[MatchId]
  ): Vector[AthleteAction] =
    val coach = RelationshipPerson.Coach(coachId)
    val kinds = streak.size match
      case 2 => Vector(RequestMeeting(coachId))
      case 6 => Vector(
        RaisePlayingTimeConcern(coachId, streak.take(3).reverse),
        SpeakPublicly(PublicStatement(PublicStatementChannel.MediaInterview, PublicStatementStance.Criticism,
          "我连续几场都没得到上场时间。我希望教练能说明，我还要做些什么才能获得出场机会。",
          Some(coach), streak.headOption))
      )
      case 9 => Vector(RequestTransfer(team))
      case count if count >= 3 && count % 3 == 0 =>
        Vector(RaisePlayingTimeConcern(coachId, streak.take(3).reverse))
      case _ => Vector.empty
    kinds.map(AthleteAction(athleteId, team, at, _, Some(coach)))

  private def influence(a: Athlete): Int =
    val v = a.attributes
    math.round((v.technicalShortPass + v.technicalShot + v.mentalOffensivePositioning) * 100f / 3f)
