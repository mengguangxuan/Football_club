package services.dressingroom.api

import cats.effect.IO
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import io.circe.syntax.*
import java.sql.Connection
import services.career.objects.{CareerError, CareerEvent}
import services.athlete.objects.AthleteId
import services.squad.objects.TeamId
import services.career.objects.apiTypes.WorldWrite
import cats.data.EitherT
import services.timeline.api.TimelineWrite
import services.timeline.objects.{TimelineCommand, WriteStep}
import services.dressingroom.utils.DressingRoom
import services.squad.api.GetRegisteredSquadMessage
import services.dressingroom.tables.ConversationTable.ConversationTable

final case class RecordConversationMessage(
  write: WorldWrite, actor: String,
  teamId: TeamId,
  athleteId: AthleteId,
  playerStatement: String,
  coachReply: String
) extends TimelineWrite:
  protected def command = TimelineCommand.RecordConversation
  protected def operationKey = this.asJson
  protected def execute(c: Connection, step: WriteStep, seed: Long): EitherT[IO, CareerError, Vector[CareerEvent]] =
    val at = step.base
    for
      roster <- EitherT(GetRegisteredSquadMessage(at, teamId, at.instant).plan(c))
      item <- EitherT.fromEither[IO](DressingRoom.conversation(at.instant, roster, athleteId, playerStatement, coachReply))
      _ <- EitherT.liftF(ConversationTable.append(c, step, item))
    yield Vector(CareerEvent.ConversationRecorded(teamId, athleteId))

object RecordConversationMessage:
  given Encoder[RecordConversationMessage] = deriveEncoder
  given Decoder[RecordConversationMessage] = deriveDecoder
