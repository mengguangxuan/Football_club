package services.football.utils

import java.time.Duration
import services.football.objects.*
import services.football.objects.RelationshipKind.*
import services.football.objects.RelationshipPerson.Player

private[football] object RelationshipRules:
  private[football] def initialize(state: CareerState): CareerState =
    state.appointments.filter(a => a.control == CoachControl.Player && WorldRules.active(a.startsAt, a.endsAt, state.at))
      .foldLeft(state)((current, appointment) => establish(current, appointment.teamId))

  private[football] def establish(state: CareerState, team: TeamId): CareerState =
    if !WorldRules.coach(state, team, state.at).exists(_.control == CoachControl.Player) ||
      state.relationships.exists(r => r.teamId == team && r.kind.isInstanceOf[Rivalry]) then state
    else
      val squad = state.athletes.filter(a => WorldRules.member(state, team, a.id, state.at))
      val contenders = squad.filter { player =>
        val position = player.profile.positions.maxBy(_.proficiency).position
        Set(Position.CentralMidfield, Position.AttackingMidfield, Position.Winger, Position.Striker).contains(position)
      }.sortBy(a => (-influence(a), a.id.value))
      contenders.take(2) match
        case Vector(first, second) if influence(first) - influence(second) <= 8 &&
            squad.count(a => influence(a) > influence(second)) <= 4 =>
          val focus = Vector(RivalryFocus.Possession, RivalryFocus.TacticalRole)
          val rivalry = Vector(
            Relationship(team, Player(first.id), Player(second.id), Rivalry(focus)),
            Relationship(team, Player(second.id), Player(first.id), Rivalry(focus))
          )
          val followers = squad.filterNot(a => a.id == first.id || a.id == second.id).flatMap { player =>
            val affinities = new scala.util.Random(state.seed ^ (team.value, player.id.value).hashCode.toLong)
            affinities.nextInt(6) match
              case 0 => Some(Relationship(team, Player(player.id), Player(first.id), Following))
              case 1 => Some(Relationship(team, Player(player.id), Player(second.id), Following))
              case _ => None
          }
          state.copy(relationships = state.relationships ++ rivalry ++ followers)
        case _ => state

  private[football] def onTraining(state: CareerState, session: TrainingSession): Option[AthleteAction] =
    val time = session.startsAt.plus(Duration.between(session.startsAt, session.endsAt).dividedBy(2))
    val candidates = state.athletes.filter(a => takesPart(state, session, a) && a.condition.fitness <= 65)
      .sortBy(a => (a.condition.fitness, a.id.value))
    candidates.iterator.flatMap { player =>
      state.relationships.collectFirst {
        case Relationship(team, Player(from), Player(other), Rivalry(focus))
            if team == session.teamId && from == player.id && focus.contains(RivalryFocus.TacticalRole) &&
              state.athletes.exists(a => a.id == other && takesPart(state, session, a)) =>
          AthleteAction(player.id, team, time, AthleteActionKind.LeaveTrainingEarly(session.id), Some(Player(other)))
      }
    }.nextOption()

  private[football] def takesPart(state: CareerState, session: TrainingSession, player: Athlete): Boolean =
    session.participants.contains(player.id) &&
      WorldRules.member(state, session.teamId, player.id, session.startsAt) &&
      WorldRules.member(state, session.teamId, player.id, session.endsAt) && WorldRules.available(player, session.startsAt)

  private[football] def afterMatch(state: CareerState, fixture: Match): (CareerState, Vector[AthleteAction]) =
    Vector(fixture.home, fixture.away).foldLeft(state -> Vector.empty[AthleteAction]) { case ((current, actions), team) =>
      val coach = WorldRules.coach(current, team, state.at).filter(_.control == CoachControl.Player)
      coach.fold(current -> actions) { active =>
        val recent = state.matches.filter(m => (m.home == team || m.away == team) && m.state.isInstanceOf[MatchState.Finished])
          .sortBy(_.kickoff).reverseIterator.map { matchPlayed =>
            matchPlayed.state match
              case MatchState.Finished(_, Some(detail)) =>
                detail.plans.find(p => p.teamId == team && p.coach.contains(active))
                  .map(p => (matchPlayed.id, p.lineup.substitutes.toSet -- detail.appearances, detail.appearances))
              case _ => None
          }.takeWhile(_.nonEmpty).flatten.toVector
        val target = RelationshipPerson.Coach(active.coachId)
        val first = recent.headOption
        val candidates = first.toVector.flatMap(_._2.toVector).sortBy(_.value)
        val grievances = current.relationships.filterNot { relation =>
          relation.teamId == team && relation.to == target && relation.kind == PlayingTimeGrievance &&
            first.exists { case (_, _, appearances) =>
              relation.from match
                case Player(id) => appearances.contains(id)
                case _ => false
            }
        }

        val reactions = candidates.flatMap { player =>
          val streak = recent.takeWhile(_._2.contains(player)).map(_._1)
          playingTimeReactions(player, team, state.at, active.coachId, streak)
        }
        val added = reactions.flatMap { action =>
          val kind = action.kind match
            case AthleteActionKind.RaisePlayingTimeConcern(_, _) => Some(PlayingTimeGrievance)
            case AthleteActionKind.SpeakPublicly(_) => Some(Distrust)
            case _ => None
          kind.map(Relationship(team, Player(action.athleteId), target, _))
        }.filterNot(grievances.contains)
        current.copy(relationships = grievances ++ added) -> (actions ++ reactions)
      }
    }

  private def playingTimeReactions(
    athleteId: AthleteId, team: TeamId, at: java.time.Instant, coachId: CoachId, streak: Vector[MatchId]
  ): Vector[AthleteAction] =
    import AthleteActionKind.*
    val coach = RelationshipPerson.Coach(coachId)
    val kinds = streak.size match
      case 2 => Vector(RequestMeeting(coachId))
      case 6 => Vector(
        RaisePlayingTimeConcern(coachId, streak.take(3).reverse),
        SpeakPublicly(PublicStatement(PublicStatementChannel.MediaInterview, PublicStatementStance.Criticism,
          "我连续几场坐在替补席上。我希望教练能说明，我还要做些什么才能获得出场机会。",
          Some(coach), streak.headOption))
      )
      case 9 => Vector(RequestTransfer(team))
      case count if count >= 3 && count % 3 == 0 =>
        Vector(RaisePlayingTimeConcern(coachId, streak.take(3).reverse))
      case _ => Vector.empty
    kinds.map(AthleteAction(athleteId, team, at, _, Some(coach)))

  private[football] def changes(before: CareerState, after: CareerState): Vector[CareerEvent] =
    val old = before.relationships.groupBy(_.teamId)
    val current = after.relationships.groupBy(_.teamId)
    (old.keySet ++ current.keySet).toVector.sortBy(_.value).collect {
      case team if old.get(team) != current.get(team) => CareerEvent.RelationshipsChanged(team)
    }

  private def influence(a: Athlete): Int =
    (a.attributes.passing + a.attributes.finishing + a.attributes.positioning) / 3
