package services.finance.api

import cats.data.EitherT
import cats.effect.IO
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import java.sql.Connection
import services.career.objects.CareerError
import services.competition.api.{CalculateStandingsMessage, GetSeasonsMessage}
import services.finance.objects.apiTypes.ClubFinances
import services.finance.tables.TransferLedgerTable.TransferLedgerTable
import services.finance.utils.{BoardPolicy, DecisionRules}
import services.finance.tables.ClubDecisionTable.ClubDecisionTable
import services.squad.api.GetTeamsMessage
import services.squad.objects.TeamId
import services.system.api.APIMessage
import services.timeline.objects.ReadAt

final case class GetClubFinancesMessage(at: ReadAt) extends APIMessage[Either[CareerError, ClubFinances]]:
  def plan(c: Connection): IO[Either[CareerError, ClubFinances]] =
    val year = BoardPolicy.season(at.instant)
    (for
      teams <- EitherT(GetTeamsMessage(at).plan(c))
      seasons <- EitherT(GetSeasonsMessage(at).plan(c))
      opening = seasons.find(s => BoardPolicy.season(s.startsAt) == year &&
        s.initialStandings.exists(_.size == 20) && s.teams.size == 20)
      danger <- EitherT.liftF(opening match
        case Some(s) => CalculateStandingsMessage(s, Vector.empty).plan(c).map(_.takeRight(3).map(_.teamId).toSet)
        case None => IO.pure(Set.empty[TeamId]))
      payments <- EitherT.liftF(TransferLedgerTable.list(c, at, year))
      decisions <- EitherT.liftF(ClubDecisionTable.list(c, at, year))
      policy <- EitherT.liftF(BoardPolicy.load)
      budgets = teams.map(t => DecisionRules.applyGrant(
        policy.budget(t, year, danger(t.id), payments), decisions, payments))
    yield ClubFinances(year, budgets, payments, BoardPolicy.salePercent, BoardPolicy.unpricedFeeEur, decisions)).value

object GetClubFinancesMessage:
  given Encoder[GetClubFinancesMessage] = deriveEncoder
  given Decoder[GetClubFinancesMessage] = deriveDecoder
