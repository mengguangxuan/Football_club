package services.matches.utils.grf

import cats.effect.IO
import services.career.objects.{CareerError, CareerId}
import services.matches.objects.*
import services.matches.objects.apiTypes.MatchReport
import services.matches.utils.grf.protocol.GrfContinuation

private[matches] object ManagerMatchEngine:
  final case class Result(fixture: Match, snapshot: Option[String], frames: Vector[MatchFrame],
      report: Option[MatchReport])

  def advance(world: CareerId, revision: Long, seed: Long, fixture: Match, detail: DetailedMatch, saved: Option[String],
      target: Int, stop: Boolean, confirm: Option[Int], recordPlayback: Boolean): IO[Either[CareerError, Result]] =
    GrfStateValidator.inputError(detail, target, confirm, saved.isDefined) match
      case Some(error) => IO.pure(Left(error))
      case None => IO.blocking {
        val prepared = GrfRequestBuilder.prepare(world, seed, fixture, detail, saved.map(GrfContinuation.read),
          target, stop, confirm, recordPlayback)
        val response = GrfClient.invoke(prepared.request)
        GrfStateValidator.check(prepared, response, detail)
        val facts = GrfEventMapper.timeline(response.events, detail, prepared)
        val updated = GrfStateMapper.update(fixture, detail, prepared, response, facts)
        val frames = GrfPlaybackMapper.playback(response.frames, prepared.squads, detail.clock.matchTimeMs,
          prepared.priorTick, response.status)
        val report = GrfReportMapper.officialReport(response, prepared, revision)
        Result(updated, GrfContinuation.save(response, prepared.nextEvent), frames, report)
      }.attempt.map(_.left.map { error =>
        System.err.println(s"GRF manager ${fixture.id.value}: $error at ${error.getStackTrace.take(3).mkString(", ")}")
        CareerError.InvalidState("GRF 未确认本次推进，比赛进度已保留。")
      })
