package services.dressingroom.api

import cats.effect.IO
import io.circe.{Decoder, Encoder, Json}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import io.circe.syntax.*
import java.sql.Connection
import services.career.objects.{CareerError, CareerEvent}
import services.matches.api.GetMatchPlayersMessage
import services.matches.objects.{Match, MatchState}
import services.athlete.objects.AthleteId
import services.squad.objects.TeamId
import services.career.objects.apiTypes.{CareerChange, WorldUpdate, WorldWrite}
import services.dressingroom.utils.DressingRoom
import services.career.tables.WorldFrameTable.WorldFrameTable
import services.squad.api.GetSquadAtMessage
import services.system.api.APIMessage

final case class TalkToPlayerMessage(write: WorldWrite, teamId: TeamId, athleteId: AthleteId, message: String)
  extends APIMessage[Either[CareerError, WorldUpdate]]:
  override def plan(connection: Connection): IO[Either[CareerError, WorldUpdate]] =
    WorldFrameTable.writeSteps(connection, write, Json.obj(getClass.getSimpleName -> this.asJson)) { state =>
      val latest = state.matches.filter(m => (m.home == teamId || m.away == teamId) && m.state.isInstanceOf[MatchState.Finished])
        .maxByOption(_.kickoff)
      val participation = latest match
        case Some(Match(id, _, _, _, _, MatchState.Finished(_, Some(detail)))) =>
          GetMatchPlayersMessage(id, detail, teamId).plan(connection).map(_.find(_.athleteId == athleteId))
        case _ => IO.pure(None)
      for
        roster <- GetSquadAtMessage(state.squads, state.appointments, state.athletes, teamId, state.at).plan(connection)
        player <- participation
      yield
        DressingRoom.talk(state, roster, teamId, athleteId, message, player)
          .map(next => Vector(CareerChange(next, Vector(CareerEvent.ConversationRecorded(teamId, athleteId)))))
    }

object TalkToPlayerMessage:
  given Encoder[TalkToPlayerMessage] = deriveEncoder
  given Decoder[TalkToPlayerMessage] = deriveDecoder
