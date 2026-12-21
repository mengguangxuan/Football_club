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
import services.matches.utils.{FixtureRules, LineupRules}
import services.squad.objects.{CoachControl, TeamId}

final case class ChangeMatchPlanMessage(
  write: WorldWrite,
  matchId: MatchId,
  teamId: TeamId,
  selection: MatchSelection
) extends MatchWrite:
  private[matches] def command = TimelineCommand.ChangeMatchPlan
  private[matches] def payload = this.asJson
  private[matches] def operationKey = Json.obj("match" -> matchId.asJson,
    "team" -> teamId.asJson, "selection" -> selection.asJson)

  private[matches] def play(ctx: Context): Check[Change] =
    for
      detail <- EitherT.fromEither[IO](FixtureRules.current(ctx.fixture))
      previous <- EitherT.fromOption[IO](detail.plans.findLast(_.teamId == teamId),
        CareerError.InvalidInput("Team does not play in this match"))
      roster <- ctx.matchSquad(teamId, detail)
      _ <- EitherT.cond[IO](!ctx.requiresManager ||
        (roster.coach == previous.coach && roster.coach.exists(_.control == CoachControl.Player)), (),
        CareerError.InvalidState("The player does not manage this team"))
      tactics <- ctx.tactics(teamId, selection)
      revised <- EitherT.fromEither[IO](LineupRules.change(ctx.fixture, detail, previous, tactics, selection, roster))
    yield Change(revised, CareerEvent.MatchChanged(matchId))

object ChangeMatchPlanMessage:
  given Encoder[ChangeMatchPlanMessage] = deriveEncoder
  given Decoder[ChangeMatchPlanMessage] = deriveDecoder
