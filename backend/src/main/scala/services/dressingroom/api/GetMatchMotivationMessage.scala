package services.dressingroom.api

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import cats.data.EitherT
import cats.effect.IO
import cats.syntax.all.*
import java.sql.Connection
import services.athlete.api.GetConditionHistoryMessage
import services.athlete.objects.AthleteId
import services.career.objects.CareerError
import services.dressingroom.objects.{RelationshipPerson, RequestStatus}
import services.dressingroom.objects.apiTypes.MatchMotivation
import services.dressingroom.tables.PlayerRequestTable.PlayerRequestTable
import services.dressingroom.tables.RelationshipTable.RelationshipTable
import services.dressingroom.utils.PlayingOpportunities
import services.matches.api.{GetMatchMessage, GetRecentMatchPlayersMessage}
import services.matches.objects.{MatchId, MatchState}
import services.squad.api.{GetAthleteClubHistoryMessage, GetRegisteredSquadMessage}
import services.squad.objects.{CoachControl, TeamId}
import services.system.api.APIMessage
import services.timeline.objects.ReadAt

final case class GetMatchMotivationMessage(at: ReadAt, teamId: TeamId, matchId: Option[MatchId],
    candidates: Set[AthleteId]) extends APIMessage[Either[CareerError, Vector[MatchMotivation]]]:
  def plan(c: Connection): IO[Either[CareerError, Vector[MatchMotivation]]] =
    (for
      _ <- matchId.traverse_ { id =>
        EitherT(GetMatchMessage(at, id).plan(c)).flatMap { game =>
          EitherT.cond[IO](game.state == MatchState.Scheduled && !game.kickoff.isBefore(at.instant) &&
            (game.home == teamId || game.away == teamId), (), CareerError.InvalidInput("请选择本队未开赛的比赛"))
        }
      }
      squad <- EitherT(GetRegisteredSquadMessage(at, teamId, at.instant).plan(c))
      coach <- EitherT.fromOption[IO](squad.coach.filter(_.control == CoachControl.Player),
        CareerError.InvalidState("只能查询当前执教球队的赛前态度"))
      _ <- EitherT.cond[IO](candidates.nonEmpty && candidates.subsetOf(squad.members), (),
        CareerError.InvalidInput("请选择当前在队球员"))
      games <- EitherT.liftF(GetRecentMatchPlayersMessage(at, teamId, Some(coach)).plan(c).map(_.take(4)))
      from = games.lastOption.fold(at.instant)(_.kickoff)
      until = at.instant.plusNanos(1)
      periods <- EitherT(GetAthleteClubHistoryMessage(at, candidates, from, until).plan(c))
      samples <- EitherT(GetConditionHistoryMessage(at, candidates, from, until).plan(c))
      requests <- EitherT.liftF(PlayerRequestTable.read(c, at, teamId))
      edges <- EitherT.liftF(RelationshipTable.read(c, at, teamId))
    yield
      val missed = if games.isEmpty then Map.empty[AthleteId, Vector[MatchId]]
        else PlayingOpportunities.missed(teamId, candidates, games,
          periods.filter(_.endsAt.forall(_.isAfter(at.instant))), samples)
      val since = periods.filter(p => p.teamId == teamId && p.endsAt.forall(_.isAfter(at.instant)))
        .map(p => p.athleteId -> p.startsAt).toMap
      val overdue = requests.filter(r => r.coach == coach && r.status == RequestStatus.Waiting &&
        r.missed.size >= 3).map(_.athleteId).toSet
      val scores = edges.collect {
        case e if e.to == RelationshipPerson.Coach(coach.coachId) => e.from -> e.score
      }.toMap
      candidates.toVector.sortBy(_.value).map { id =>
        val starts = games.count(g => since.get(id).exists(!_.isAfter(g.kickoff)) &&
          g.players.exists(p => p.athleteId == id && p.started))
        val unused = missed.getOrElse(id, Vector.empty).size
        val score = scores.getOrElse(RelationshipPerson.Player(id), 0)
        val role = if starts >= 3 then 15 else if unused >= 2 then -20 else 0
        val waiting = if overdue(id) then -10 else 0
        MatchMotivation(id, starts, unused, score, role, waiting, (score + role + waiting).max(-100).min(100))
      }).value

object GetMatchMotivationMessage:
  given Encoder[GetMatchMotivationMessage] = deriveEncoder
  given Decoder[GetMatchMotivationMessage] = deriveDecoder
