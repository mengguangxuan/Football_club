package services.matches.api

import cats.data.EitherT
import cats.effect.IO
import io.circe.{Decoder, Encoder, Json}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import io.circe.syntax.*
import services.career.objects.{CareerError, CareerEvent}
import services.career.objects.apiTypes.WorldWrite
import services.matches.objects.*
import services.timeline.objects.TimelineCommand
import MatchWrite.{Change, Check, Context}
import services.matches.utils.LineupRules
import services.squad.objects.{CoachControl, TeamId}

final case class StartMatchMessage(
  write: WorldWrite,
  matchId: MatchId,
  home: MatchSelection,
  away: MatchSelection
) extends MatchWrite:
  private[matches] def command = TimelineCommand.StartMatch
  private[matches] def payload = this.asJson
  private[matches] def operationKey = Json.obj("match" -> matchId.asJson, "home" -> home.asJson, "away" -> away.asJson)

  private[matches] def play(ctx: Context): Check[Change] =
    def select(team: TeamId, selection: MatchSelection): Check[MatchPlan] =
      for
        squad <- ctx.squad(team)
        tactics <- ctx.tactics(team, selection)
        plan <- EitherT.fromEither[IO](LineupRules.validatePlan(tactics, team, MatchClock(0, 0), selection, squad))
      yield plan

    for
      _ <- ctx.kickoff
      left <- select(ctx.fixture.home, home)
      right <- select(ctx.fixture.away, away)
      plans = Vector(left, right)
      _ <- EitherT.cond[IO](!ctx.requiresManager || plans.exists(_.coach.exists(_.control == CoachControl.Player)), (),
        CareerError.InvalidState("The player does not manage either team"))
      ids <- EitherT.fromEither[IO](LineupRules.registration(plans))
      participants <- ctx.athletes(ids)
    yield Change(LineupRules.start(ctx.fixture, plans, participants), CareerEvent.MatchStarted(matchId))

object StartMatchMessage:
  given Encoder[StartMatchMessage] = deriveEncoder
  given Decoder[StartMatchMessage] = deriveDecoder
