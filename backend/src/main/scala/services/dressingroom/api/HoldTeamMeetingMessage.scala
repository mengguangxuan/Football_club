package services.dressingroom.api

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import cats.data.EitherT
import cats.effect.IO
import cats.syntax.all.*
import io.circe.syntax.*
import java.sql.Connection
import services.athlete.objects.AthleteId
import services.career.objects.{CareerError, CareerEvent}
import services.career.objects.apiTypes.WorldWrite
import services.dressingroom.objects.{RequestReply, RequestStatus, TeamMeeting}
import services.dressingroom.tables.PlayerRequestTable.PlayerRequestTable
import services.dressingroom.tables.RelationshipTable.RelationshipTable
import services.dressingroom.tables.TeamMeetingTable.TeamMeetingTable
import services.dressingroom.utils.PlayerRequests
import services.matches.api.{CheckActivityWindowMessage, GetTeamFixturesMessage}
import services.matches.objects.MatchState
import services.squad.api.GetRegisteredSquadMessage
import services.squad.objects.{CoachControl, TeamId}
import services.timeline.api.TimelineWrite
import services.timeline.objects.{TimelineCommand, WriteStep}
import services.training.api.{GetNextTrainingEndMessage, GetTrainingSessionsMessage}
import services.training.objects.TrainingState

final case class HoldTeamMeetingMessage(write: WorldWrite, actor: String, teamId: TeamId, topic: String,
    opening: String, participants: Vector[AthleteId], decisions: Map[String, RequestReply]) extends TimelineWrite:
  protected def command = TimelineCommand.HoldTeamMeeting
  protected def operationKey = this.asJson
  protected def execute(c: Connection, step: WriteStep, seed: Long): EitherT[IO, CareerError, Vector[CareerEvent]] =
    val at = step.base
    val end = at.instant.plusSeconds(command.minutes * 60L)
    for
      _ <- EitherT.cond[IO](topic.strip.nonEmpty && topic.length <= 80 && opening.strip.nonEmpty &&
        opening.length <= 600, (), CareerError.InvalidInput("请填写议题和教练发言，分别限 80 和 600 字"))
      _ <- EitherT(CheckActivityWindowMessage(at, teamId).plan(c))
      fixtures <- EitherT(GetTeamFixturesMessage(at, teamId, at.instant, end).plan(c))
      training <- EitherT.liftF(GetNextTrainingEndMessage(at).plan(c))
      _ <- EitherT.cond[IO](!fixtures.exists(_.state == MatchState.Scheduled) && !training.exists(_.isBefore(end)),
        (), CareerError.Conflict("会议需要完整的 15 分钟，请先处理临近的比赛或训练结算"))
      sessions <- EitherT(GetTrainingSessionsMessage(at, teamId).plan(c))
      _ <- EitherT.cond[IO](!sessions.exists(s => s.state == TrainingState.Scheduled &&
        s.startsAt.isBefore(end) && s.endsAt.isAfter(at.instant)), (), CareerError.Conflict("会议与本队训练重叠"))
      squad <- EitherT(GetRegisteredSquadMessage(at, teamId, at.instant).plan(c))
      coach <- EitherT.fromOption[IO](squad.coach.filter(_.control == CoachControl.Player),
        CareerError.InvalidState("只能为当前执教的球队开会"))
      invited = participants.toSet
      _ <- EitherT.cond[IO](invited.size >= 2 && invited.size == participants.size && invited.subsetOf(squad.members),
        (), CareerError.InvalidInput("请邀请至少两名不同的在队球员"))
      records <- EitherT.liftF(PlayerRequestTable.read(c, at, teamId))
      pending = records.filter(r => r.coach == coach && r.status == RequestStatus.Waiting &&
        invited(r.athleteId) && decisions.contains(r.id))
      _ <- EitherT.cond[IO](pending.size == decisions.size && pending.map(_.athleteId).distinct.size == pending.size,
        (), CareerError.Conflict("只能逐人答复参会球员尚未处理的来信"))
      before <- EitherT.liftF(RelationshipTable.read(c, at, teamId))
      changes <- EitherT.liftF(pending.traverse { r =>
        val answer = PlayerRequests.answer(r, decisions(r.id))
        EvaluateConversationImpactMessage(r, answer, PlayerRequests.score(before, r)).plan(c)
          .map(delta => answer.copy(scoreChange = delta))
      })
      after = changes.foldLeft(before)(PlayerRequests.applyChange)
      replies = changes.map(r => r.athleteId -> decisions(r.id)).toMap
      responses = participants.map(id => replies.get(id) match
        case Some(RequestReply.Promise) => "我会做好准备，希望能得到约定的半小时。"
        case Some(RequestReply.Explain) => "明白了，我会继续争取轮换机会。"
        case Some(RequestReply.Decline) => "我还想争取上场，对这个安排有保留。"
        case None if id == participants.head && replies.isEmpty => "收到，教练。我会按今天讨论的安排准备。"
        case None => "旁听，未发言。")
      meeting = TeamMeeting(step.at.revision, coach, at.instant, topic.strip, opening.strip, participants.zip(responses), decisions)
      _ <- EitherT.liftF(TeamMeetingTable.append(c, step, meeting))
      _ <- EitherT.liftF(PlayerRequestTable.append(c, step, changes).whenA(changes.nonEmpty))
      _ <- EitherT.liftF(RelationshipTable.append(c, step, teamId, after).whenA(before != after))
    yield Vector(CareerEvent.TeamMeetingHeld(teamId, meeting.id)) ++ changes.map(PlayerRequests.event) ++
      Option.when(before != after)(CareerEvent.RelationshipsChanged(teamId))

object HoldTeamMeetingMessage:
  given Encoder[HoldTeamMeetingMessage] = deriveEncoder
  given Decoder[HoldTeamMeetingMessage] = deriveDecoder
