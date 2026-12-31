package services.dressingroom.api

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import cats.effect.IO
import java.sql.Connection
import services.career.objects.CareerError
import services.dressingroom.objects.CoachConversation
import services.dressingroom.tables.ConversationTable.ConversationTable
import services.squad.api.GetRegisteredCoachMessage
import services.squad.objects.{CoachControl, TeamId}
import services.system.api.APIMessage
import services.timeline.objects.ReadAt

final case class GetConversationsMessage(at: ReadAt, teamId: TeamId)
    extends APIMessage[Either[CareerError, Vector[CoachConversation]]]:
  def plan(c: Connection): IO[Either[CareerError, Vector[CoachConversation]]] =
    GetRegisteredCoachMessage(at, teamId, at.instant).plan(c).flatMap {
      case Left(error) => IO.pure(Left(error))
      case Right(Some(coach)) if coach.control == CoachControl.Player =>
        ConversationTable.read(c, at, teamId).map(items => Right(items.filter(_.coach == coach)))
      case _ => IO.pure(Right(Vector.empty))
    }

object GetConversationsMessage:
  given Encoder[GetConversationsMessage] = deriveEncoder
  given Decoder[GetConversationsMessage] = deriveDecoder
