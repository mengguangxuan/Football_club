package services.football.api

import cats.effect.IO
import io.circe.{Decoder, Encoder, Json}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import io.circe.syntax.*
import java.sql.Connection
import services.football.objects.*
import services.football.objects.apiTypes.{WorldUpdate, WorldWrite}
import services.football.utils.{WorldRules, WorldWrites}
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
    def update(change: CareerState => Either[CareerError, CareerState], event: CareerEvent): IO[Either[CareerError, WorldUpdate]] =
      WorldWrites(connection, write, request)(state => change(state).map(next => Vector(next -> event)))
    update(state => WorldRules.scheduleMatch(state, matchId, seasonId, home, away, kickoff), CareerEvent.MatchScheduled(matchId))

object ScheduleMatchMessage:
  given Encoder[ScheduleMatchMessage] = deriveEncoder
  given Decoder[ScheduleMatchMessage] = deriveDecoder
