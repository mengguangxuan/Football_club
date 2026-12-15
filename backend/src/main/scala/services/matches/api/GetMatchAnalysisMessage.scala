package services.matches.api

import cats.effect.IO
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import java.sql.Connection
import services.career.objects.{CareerError, CareerId}
import services.matches.objects.MatchId
import services.matches.objects.apiTypes.MatchPlayerAnalysis
import services.system.api.APIMessage

final case class GetMatchAnalysisMessage(worldId: CareerId, matchId: MatchId)
  extends APIMessage[Either[CareerError, Vector[MatchPlayerAnalysis]]]:
  override def plan(connection: Connection): IO[Either[CareerError, Vector[MatchPlayerAnalysis]]] =
    GetMatchReportMessage(worldId, matchId).plan(connection).map(_.map(_.players))

object GetMatchAnalysisMessage:
  given Encoder[GetMatchAnalysisMessage] = deriveEncoder
  given Decoder[GetMatchAnalysisMessage] = deriveDecoder
