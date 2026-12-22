package services.matches.api

import cats.data.EitherT
import cats.effect.IO
import io.circe.{Decoder, Encoder, Json}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import io.circe.syntax.*
import services.career.objects.apiTypes.WorldWrite
import services.matches.objects.*
import services.timeline.objects.TimelineCommand
import MatchWrite.{Check, Context}
import services.matches.tables.MatchPlaybackTable.MatchPlaybackTable
import services.matches.tables.MatchEngineStateTable.MatchEngineStateTable
import services.matches.tables.MatchReportTable.MatchReportTable
import services.matches.utils.FixtureRules
import services.matches.utils.grf.ManagerMatchEngine

final case class AdvanceMatchMessage(
  write: WorldWrite,
  actor: String,
  matchId: MatchId,
  targetMs: Option[Int] = None,
  stopAtRestart: Option[Boolean] = None,
  confirmWindow: Option[Int] = None,
  recordPlayback: Option[Boolean] = None
) extends MatchWrite:
  protected def command = TimelineCommand.AdvanceMatch
  protected def operationKey = Json.obj("match" -> matchId.asJson, "targetMs" -> target.asJson,
    "stopAtRestart" -> stop.asJson, "confirmWindow" -> confirmWindow.asJson, "recordPlayback" -> record.asJson)

  private def target = targetMs.getOrElse(5400000)
  private def stop = stopAtRestart.contains(true)
  private def record = recordPlayback.contains(true)

  private[matches] def play(ctx: Context): Check[Match] =
    val c = ctx.c
    val world = write.worldId
    val revision = ctx.step.at.revision
    for
      detail <- EitherT.fromEither[IO](FixtureRules.current(ctx.fixture))
      snapshot <- EitherT.liftF(MatchEngineStateTable.read(c, world, matchId))
      result <- EitherT(ManagerMatchEngine.advance(world, revision, ctx.seed, ctx.fixture, detail, snapshot,
        target, stop, confirmWindow, record))
      _ <- EitherT.liftF(MatchEngineStateTable.save(c, world, matchId, result.snapshot))
      _ <- EitherT.liftF(MatchPlaybackTable.append(c, world, matchId, revision, result.frames))
      _ <- EitherT.liftF(result.report.fold(IO.unit)(MatchReportTable.insert(c, world, matchId, _)))
    yield result.fixture

object AdvanceMatchMessage:
  given Encoder[AdvanceMatchMessage] = deriveEncoder
  given Decoder[AdvanceMatchMessage] = deriveDecoder
