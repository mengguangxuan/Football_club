package services.football.api

import cats.effect.IO
import io.circe.{Decoder, Encoder, Json}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import io.circe.syntax.*
import java.sql.Connection
import services.football.objects.*
import services.football.objects.apiTypes.{WorldUpdate, WorldWrite}
import services.football.utils.{MatchRules, WorldWrites}
import services.system.api.APIMessage

final case class ResolveMatchSummaryMessage(
  write: WorldWrite,
  matchId: MatchId
) extends APIMessage[Either[WorldError, WorldUpdate]]:
  override def plan(connection: Connection): IO[Either[WorldError, WorldUpdate]] =
    val request = Json.obj(getClass.getSimpleName -> this.asJson)
    def update(change: WorldState => Either[WorldError, WorldState], event: WorldEvent): IO[Either[WorldError, WorldUpdate]] =
      WorldWrites(connection, write, request)(state => change(state).map(next => Vector(next -> event)))
    update(state => MatchRules.summary(state, matchId), WorldEvent.MatchFinished(matchId))

object ResolveMatchSummaryMessage:
  given Encoder[ResolveMatchSummaryMessage] = deriveEncoder
  given Decoder[ResolveMatchSummaryMessage] = deriveDecoder
