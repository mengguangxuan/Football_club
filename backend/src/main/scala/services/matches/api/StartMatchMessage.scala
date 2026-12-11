package services.matches.api

import cats.effect.IO
import io.circe.{Decoder, Encoder, Json}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import io.circe.syntax.*
import java.sql.Connection
import services.career.objects.{CareerError, CareerEvent}
import services.matches.objects.{MatchId, MatchSelection}
import services.career.objects.apiTypes.{CareerChange, WorldUpdate, WorldWrite}
import services.matches.utils.MatchRules
import services.career.tables.WorldFrameTable.WorldFrameTable
import services.system.api.APIMessage

final case class StartMatchMessage(
  write: WorldWrite,
  matchId: MatchId,
  home: MatchSelection,
  away: MatchSelection
) extends APIMessage[Either[CareerError, WorldUpdate]]:
  override def plan(connection: Connection): IO[Either[CareerError, WorldUpdate]] =
    val request = Json.obj(getClass.getSimpleName -> this.asJson)
    WorldFrameTable.writeSteps(connection, write, request) { state =>
      MatchRules.start(connection, state, matchId, home, away)
        .map(_.map(next => Vector(CareerChange(next, Vector(CareerEvent.MatchStarted(matchId))))))
    }

object StartMatchMessage:
  given Encoder[StartMatchMessage] = deriveEncoder
  given Decoder[StartMatchMessage] = deriveDecoder
