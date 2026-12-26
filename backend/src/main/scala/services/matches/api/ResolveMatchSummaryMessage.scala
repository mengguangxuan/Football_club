package services.matches.api

import io.circe.{Decoder, Encoder, Json}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import io.circe.syntax.*
import services.career.objects.apiTypes.WorldWrite
import java.sql.Connection
import services.career.objects.CareerEvent
import services.timeline.objects.WriteStep
import services.timeline.api.ValidateStepMessage
import cats.data.EitherT
import services.matches.objects.*
import services.timeline.objects.TimelineCommand
import MatchWrite.{Check, Context}
import services.matches.utils.SummaryRules

final case class ResolveMatchSummaryMessage(
  write: WorldWrite,
  actor: String,
  matchId: MatchId
) extends MatchWrite:
  protected def command = TimelineCommand.ResolveMatchSummary
  protected def operationKey = matchId.asJson

  def planAt(c: Connection, step: WriteStep, seed: Long): Check[Vector[CareerEvent]] =
    EitherT(ValidateStepMessage(step).plan(c)).flatMap(_ => execute(c, step, seed))

  private[matches] def play(ctx: Context): Check[Match] =
    for
      _ <- ctx.kickoff
      home <- ctx.squad(ctx.fixture.home)
      away <- ctx.squad(ctx.fixture.away)
      athletes <- ctx.athletes(home.available ++ away.available)
      score = SummaryRules.simulateScore(ctx.seed, matchId, athletes, home, away)
      finished = ctx.fixture.copy(state = MatchState.Finished(score, None))
    yield finished

object ResolveMatchSummaryMessage:
  given Encoder[ResolveMatchSummaryMessage] = deriveEncoder
  given Decoder[ResolveMatchSummaryMessage] = deriveDecoder
