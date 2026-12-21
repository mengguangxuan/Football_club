package services.dressingroom.api

import cats.effect.IO
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import io.circe.syntax.*
import java.sql.Connection
import services.career.objects.{CareerError, CareerEvent}
import services.matches.api.GetRecentMatchPlayersMessage
import services.athlete.objects.AthleteId
import services.squad.objects.TeamId
import services.career.objects.apiTypes.WorldWrite
import services.dressingroom.utils.DressingRoom
import cats.data.EitherT
import services.timeline.api.TimelineWrite
import services.timeline.objects.{TimelineCommand, WriteStep}
import services.squad.api.GetRegisteredSquadMessage
import services.dressingroom.tables.ConversationTable.ConversationTable
import services.athlete.api.GetAthletesMessage

final case class TalkToPlayerMessage(write: WorldWrite, actor: String, teamId: TeamId, athleteId: AthleteId, message: String)
  extends TimelineWrite:
  protected def command = TimelineCommand.TalkToPlayer
  protected def operationKey = this.asJson
  protected def execute(c: Connection, step: WriteStep, seed: Long): EitherT[IO, CareerError, Vector[CareerEvent]] =
    val at = step.base
    for
      roster <- EitherT(GetRegisteredSquadMessage(at, teamId, at.instant).plan(c))
      recent <- EitherT.liftF(GetRecentMatchPlayersMessage(at, teamId, None).plan(c))
      latest = recent.headOption.flatMap(_._2.find(_.athleteId == athleteId))
      athletes <- EitherT(GetAthletesMessage(at, Set(athleteId)).plan(c))
      history <- EitherT.liftF(ConversationTable.read(c, at, teamId))
      item <- EitherT.fromEither[IO](DressingRoom.talk(at.instant, athletes, history.exists(_.athleteId == athleteId),
        roster, teamId, athleteId, message, latest))
      _ <- EitherT.liftF(ConversationTable.append(c, step, item))
    yield Vector(CareerEvent.ConversationRecorded(teamId, athleteId))

object TalkToPlayerMessage:
  given Encoder[TalkToPlayerMessage] = deriveEncoder
  given Decoder[TalkToPlayerMessage] = deriveDecoder
