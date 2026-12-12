package services.matches.api

import cats.effect.IO
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import java.sql.Connection
import services.career.objects.{CareerError, CareerId}
import services.matches.objects.{MatchId, MatchState}
import services.matches.objects.apiTypes.MatchPlayerAnalysis
import services.matches.tables.MatchPlaybackTable.MatchPlaybackTable
import services.matches.utils.MatchAnalysis
import services.system.api.APIMessage

final case class GetMatchAnalysisMessage(worldId: CareerId, matchId: MatchId)
  extends APIMessage[Either[CareerError, Vector[MatchPlayerAnalysis]]]:
  override def plan(connection: Connection): IO[Either[CareerError, Vector[MatchPlayerAnalysis]]] =
    GetMatchMessage(worldId, matchId, None).plan(connection).flatMap {
      case Left(error) => IO.pure(Left(error))
      case Right(fixture) => fixture.state match
        case MatchState.Finished(_, Some(detail)) =>
          MatchPlaybackTable.read(connection, worldId, matchId, 0, detail.clock.minute).map { playback =>
            Right(MatchAnalysis.players(fixture, detail, playback))
          }
        case MatchState.Finished(_, None) => IO.pure(Right(Vector.empty))
        case _ => IO.pure(Left(CareerError.InvalidState("比赛结束后才能查看赛后分析。")))
    }

object GetMatchAnalysisMessage:
  given Encoder[GetMatchAnalysisMessage] = deriveEncoder
  given Decoder[GetMatchAnalysisMessage] = deriveDecoder
