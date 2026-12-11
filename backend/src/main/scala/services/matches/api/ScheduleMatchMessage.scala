package services.matches.api

import cats.effect.IO
import io.circe.{Decoder, Encoder, Json}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import io.circe.syntax.*
import java.sql.Connection
import services.career.objects.{CareerError, CareerEvent, SeasonId}
import services.matches.objects.MatchId
import services.squad.objects.TeamId
import services.career.objects.apiTypes.{CareerChange, WorldUpdate, WorldWrite}
import services.matches.utils.MatchRules
import services.career.tables.WorldFrameTable.WorldFrameTable
import services.system.api.APIMessage

final case class ScheduleMatchMessage(
  write: WorldWrite,
  matchId: MatchId,
  seasonId: SeasonId,
  home: TeamId,
  away: TeamId,
  kickoff: java.time.Instant
) extends APIMessage[Either[CareerError, WorldUpdate]]:
  override def plan(connection: Connection): IO[Either[CareerError, WorldUpdate]] =
    val request = Json.obj(getClass.getSimpleName -> this.asJson)
    WorldFrameTable.write(connection, write, request) { state =>
      MatchRules.scheduleMatch(state, matchId, seasonId, home, away, kickoff)
        .map(next => CareerChange(next, Vector(CareerEvent.MatchScheduled(matchId))))
    }

object ScheduleMatchMessage:
  given Encoder[ScheduleMatchMessage] = deriveEncoder
  given Decoder[ScheduleMatchMessage] = deriveDecoder
