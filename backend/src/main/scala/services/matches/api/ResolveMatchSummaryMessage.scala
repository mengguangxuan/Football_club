package services.matches.api

import io.circe.{Decoder, Encoder, Json}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import io.circe.syntax.*
import services.career.objects.CareerEvent
import services.career.objects.apiTypes.WorldWrite
import services.matches.objects.*
import services.timeline.objects.TimelineCommand
import MatchWrite.{Change, Check, Context}
import services.matches.utils.SummaryRules

final case class ResolveMatchSummaryMessage(
  write: WorldWrite,
  actor: String,
  matchId: MatchId
) extends MatchWrite:
  protected def command = TimelineCommand.ResolveMatchSummary
  protected def operationKey = matchId.asJson

  private[matches] def play(ctx: Context): Check[Change] =
    for
      _ <- ctx.kickoff
      home <- ctx.squad(ctx.fixture.home)
      away <- ctx.squad(ctx.fixture.away)
      athletes <- ctx.athletes(home.available ++ away.available)
      score = SummaryRules.simulateScore(ctx.seed, matchId, athletes, home, away)
      finished = ctx.fixture.copy(state = MatchState.Finished(score, None))
    yield Change(finished, CareerEvent.MatchFinished(matchId))

object ResolveMatchSummaryMessage:
  given Encoder[ResolveMatchSummaryMessage] = deriveEncoder
  given Decoder[ResolveMatchSummaryMessage] = deriveDecoder
