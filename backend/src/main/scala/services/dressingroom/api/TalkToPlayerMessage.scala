package services.dressingroom.api

import cats.data.EitherT
import cats.effect.IO
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import io.circe.syntax.*
import java.sql.Connection
import services.ai.api.GenerateTextMessage
import services.athlete.api.GetAthletesMessage
import services.athlete.objects.AthleteId
import services.career.objects.{CareerError, CareerEvent}
import services.career.objects.apiTypes.WorldWrite
import services.dressingroom.objects.CoachConversation
import services.dressingroom.tables.ConversationTable.ConversationTable
import services.dressingroom.utils.{DressingRoom, PlayerReply}
import services.matches.api.{GetRecentMatchPlayersMessage, CheckActivityWindowMessage}
import services.squad.api.GetRegisteredSquadMessage
import services.squad.objects.TeamId
import services.system.api.DeferredRoute
import services.timeline.api.{BeginOperationMessage, TimelineWrite}
import services.timeline.objects.{Operation, TimelineCommand, WriteStep}

final case class TalkToPlayerMessage(write: WorldWrite, actor: String, teamId: TeamId, athleteId: AthleteId, message: String)
    extends DeferredRoute.Request:
  def plan(c: Connection): IO[Either[CareerError, IO[TimelineWrite]]] =
    (for
      op <- EitherT(BeginOperationMessage(write, actor, TimelineCommand.TalkToPlayer, this.asJson).plan(c))
      job <- op match
        case Operation.Replay(_) => EitherT.rightT[IO, CareerError](IO.pure[TimelineWrite](SaveTalk(this, None)))
        case pending: Operation.Pending =>
          val at = pending.base
          for
            _ <- EitherT(CheckActivityWindowMessage(at, teamId).plan(c))
            roster <- EitherT(GetRegisteredSquadMessage(at, teamId, at.instant).plan(c))
            recent <- EitherT.liftF(GetRecentMatchPlayersMessage(at, teamId, None).plan(c))
            latest = recent.headOption.flatMap(_.players.find(_.athleteId == athleteId))
            athletes <- EitherT(GetAthletesMessage(at, Set(athleteId)).plan(c))
            all <- EitherT.liftF(ConversationTable.read(c, at, teamId))
            history = all.filter(t => t.athleteId == athleteId && roster.coach.contains(t.coach))
            fallback <- EitherT.fromEither[IO](DressingRoom.talk(at.instant, athletes, history.nonEmpty,
              roster, teamId, athleteId, message, latest))
            player <- EitherT.fromOption[IO](athletes.find(_.id == athleteId), CareerError.Missing("未找到球员"))
            prompt = PlayerReply.request(player, roster.available.contains(athleteId), latest, history, message)
            generate <- EitherT.liftF(GenerateTextMessage(prompt).plan(c))
          yield generate.map[TimelineWrite] { result =>
            SaveTalk(this, Some(PlayerReply.resolve(fallback, result.toOption)))
          }
    yield job).value

object TalkToPlayerMessage:
  given Encoder[TalkToPlayerMessage] = deriveEncoder
  given Decoder[TalkToPlayerMessage] = deriveDecoder

private final case class SaveTalk(request: TalkToPlayerMessage, talk: Option[CoachConversation]) extends TimelineWrite:
  def write = request.write
  def actor = request.actor
  protected def command = TimelineCommand.TalkToPlayer
  protected def operationKey = request.asJson
  protected def execute(c: Connection, step: WriteStep, seed: Long): EitherT[IO, CareerError, Vector[CareerEvent]] =
    for
      item <- EitherT.fromOption[IO](talk, CareerError.Conflict("请重新发起谈话"))
      _ <- EitherT.liftF(ConversationTable.append(c, step, item))
    yield Vector(CareerEvent.ConversationRecorded(request.teamId, request.athleteId))
