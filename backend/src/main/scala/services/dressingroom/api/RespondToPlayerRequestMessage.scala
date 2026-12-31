package services.dressingroom.api

import cats.data.EitherT
import cats.effect.IO
import cats.syntax.all.*
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import io.circe.syntax.*
import java.sql.Connection
import services.career.objects.{CareerError, CareerEvent}
import services.career.objects.apiTypes.WorldWrite
import services.dressingroom.objects.{CoachConversation, ConversationSpeaker, RequestReply, RequestStatus}
import services.dressingroom.tables.ConversationTable.ConversationTable
import services.dressingroom.tables.PlayerRequestTable.PlayerRequestTable
import services.dressingroom.tables.RelationshipTable.RelationshipTable
import services.dressingroom.utils.PlayerRequests
import services.matches.api.CheckActivityWindowMessage
import services.squad.api.GetRegisteredSquadMessage
import services.squad.objects.{CoachControl, TeamId}
import services.timeline.api.TimelineWrite
import services.timeline.objects.{TimelineCommand, WriteStep}

final case class RespondToPlayerRequestMessage(write: WorldWrite, actor: String, teamId: TeamId,
    requestId: String, reply: RequestReply) extends TimelineWrite:
  protected def command = TimelineCommand.RespondToPlayerRequest
  protected def operationKey = this.asJson
  protected def execute(c: Connection, step: WriteStep, seed: Long): EitherT[IO, CareerError, Vector[CareerEvent]] =
    val at = step.base
    for
      _ <- EitherT(CheckActivityWindowMessage(at, teamId).plan(c))
      squad <- EitherT(GetRegisteredSquadMessage(at, teamId, at.instant).plan(c))
      requests <- EitherT.liftF(PlayerRequestTable.read(c, at, teamId))
      r <- EitherT.fromOption[IO](requests.find(r => r.id == requestId && squad.coach.contains(r.coach) &&
        r.coach.control == CoachControl.Player), CareerError.Missing("当前任期内没有这封来信"))
      _ <- EitherT.cond[IO](r.status == RequestStatus.Waiting && squad.members(r.athleteId), (),
        CareerError.Conflict("这封来信已经处理或球员已离队"))
      previous <- EitherT.liftF(RelationshipTable.read(c, at, teamId))
      answer = PlayerRequests.answer(r, reply)
      delta <- EitherT.liftF(EvaluateConversationImpactMessage(r, answer, PlayerRequests.score(previous, r)).plan(c))
      updated = answer.copy(scoreChange = delta)
      edges = PlayerRequests.applyChange(previous, updated)
      text <- EitherT.fromOption[IO](updated.reply, CareerError.InvalidState("缺少教练答复"))
      item = CoachConversation(r.coach, r.athleteId, at.instant, r.statement, text, Some(ConversationSpeaker.Player))
      _ <- EitherT.liftF(ConversationTable.append(c, step, item))
      _ <- EitherT.liftF(PlayerRequestTable.append(c, step, Vector(updated)))
      _ <- EitherT.liftF(RelationshipTable.append(c, step, teamId, edges).whenA(edges != previous))
    yield Vector(CareerEvent.ConversationRecorded(teamId, r.athleteId), PlayerRequests.event(updated)) ++
      Option.when(edges != previous)(CareerEvent.RelationshipsChanged(teamId))

object RespondToPlayerRequestMessage:
  given Encoder[RespondToPlayerRequestMessage] = deriveEncoder
  given Decoder[RespondToPlayerRequestMessage] = deriveDecoder
