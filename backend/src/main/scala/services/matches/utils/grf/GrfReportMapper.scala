package services.matches.utils.grf

import io.circe.Json
import services.matches.objects.MatchResult
import services.matches.objects.apiTypes.MatchReport
import services.matches.utils.grf.GrfRequestBuilder.Prepared
import services.matches.utils.grf.protocol.{GrfEvent, GrfResponse}

private[matches] object GrfReportMapper:
  def officialReport(response: GrfResponse, prepared: Prepared, revision: Long): Option[MatchReport] =
    response.report.map { raw =>
      val header = Json.fromJsonObject(raw).hcursor
      val status = response.status
      require(header.get[Int]("schemaVersion").contains(MatchReport.schemaVersion) &&
        header.get[Int]("rulesVersion").contains(MatchReport.rulesVersion), "Unsupported GRF report")
      require(header.get[Vector[Int]]("score").contains(status.score) &&
        header.get[Vector[Int]]("halfTime").contains(status.halfTime), "GRF report score mismatch")
      // The final batch must continue the same event stream as the saved match.
      val events = header.get[Vector[GrfEvent]]("events").fold(throw _, identity)
      require(events.size == prepared.nextEvent + response.events.size &&
        events.drop(prepared.nextEvent) == response.events, "GRF event stream mismatch")
      GrfStateValidator.validateEvents(events, status, 0, 0, 0)
      val statistics = raw.remove("schemaVersion").remove("rulesVersion")
        .remove("score").remove("halfTime").remove("events")
      require(statistics.nonEmpty, "Missing GRF statistics")
      MatchReport(prepared.request.start.`match`, MatchReport.schemaVersion, MatchReport.rulesVersion,
        response.build, revision, MatchResult(status.score.head, status.score.last),
        MatchResult(status.halfTime.head, status.halfTime.last), prepared.teams, prepared.squads, statistics)
    }
