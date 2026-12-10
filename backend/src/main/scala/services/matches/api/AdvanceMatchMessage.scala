package services.matches.api

import cats.effect.IO
import io.circe.{Decoder, Encoder, Json}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import io.circe.syntax.*
import java.sql.Connection
import services.career.objects.CareerError
import services.matches.objects.MatchId
import services.career.objects.apiTypes.{WorldUpdate, WorldWrite}
import services.career.tables.WorldFrameTable.WorldFrameTable
import services.matches.tables.MatchEngineStateTable.MatchEngineStateTable
import services.matches.tables.MatchPlaybackTable.MatchPlaybackTable
import services.matches.utils.MatchRules
import services.system.api.APIMessage

final case class AdvanceMatchMessage(
  write: WorldWrite,
  matchId: MatchId
) extends APIMessage[Either[CareerError, WorldUpdate]]:
  override def plan(connection: Connection): IO[Either[CareerError, WorldUpdate]] =
    val request = Json.obj(getClass.getSimpleName -> this.asJson)
    WorldFrameTable.writeChanges(connection, write, request) { state =>
      MatchEngineStateTable.read(connection, write.worldId, matchId).flatMap { snapshot =>
        MatchRules.advance(connection, state, matchId, snapshot).map(_.map { (step, playback, saved) =>
          Vector(step) -> (playback -> saved)
        })
      }
    } { (revision, extra) =>
      val (playback, snapshot) = extra
      MatchPlaybackTable.append(connection, write.worldId, matchId, revision, playback) *>
        MatchEngineStateTable.save(connection, write.worldId, matchId, snapshot)
    }

object AdvanceMatchMessage:
  given Encoder[AdvanceMatchMessage] = deriveEncoder
  given Decoder[AdvanceMatchMessage] = deriveDecoder
