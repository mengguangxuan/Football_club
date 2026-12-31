package services.dressingroom.api

import cats.effect.IO
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import java.sql.Connection
import java.time.Instant
import services.athlete.objects.AthleteId
import services.career.objects.CareerError
import services.dressingroom.objects.TeamMeeting
import services.dressingroom.tables.TeamMeetingTable.TeamMeetingTable
import services.squad.api.GetRegisteredCoachMessage
import services.squad.objects.{CoachControl, TeamId}
import services.system.api.APIMessage
import services.timeline.objects.ReadAt

final case class GetTeamMeetingsMessage(at: ReadAt, teamId: TeamId, participant: Option[AthleteId] = None,
    from: Option[Instant] = None, until: Option[Instant] = None)
    extends APIMessage[Either[CareerError, Vector[TeamMeeting]]]:
  def plan(c: Connection): IO[Either[CareerError, Vector[TeamMeeting]]] =
    if from.exists(start => until.exists(!_.isAfter(start))) then
      IO.pure(Left(CareerError.InvalidInput("请选择有效的会议时段")))
    else GetRegisteredCoachMessage(at, teamId, at.instant).plan(c).flatMap {
      case Left(error) => IO.pure(Left(error))
      case Right(Some(coach)) if coach.control == CoachControl.Player =>
        TeamMeetingTable.read(c, at, teamId).map(all => Right(all.filter { m =>
          m.coach == coach && participant.forall(id => m.responses.exists(_._1 == id)) &&
            from.forall(!m.startedAt.isBefore(_)) && until.forall(m.startedAt.isBefore)
        }))
      case _ => IO.pure(Right(Vector.empty))
    }

object GetTeamMeetingsMessage:
  given Encoder[GetTeamMeetingsMessage] = deriveEncoder
  given Decoder[GetTeamMeetingsMessage] = deriveDecoder
