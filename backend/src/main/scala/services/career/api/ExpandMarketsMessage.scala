package services.career.api

import cats.data.EitherT
import cats.effect.IO
import cats.syntax.all.*
import java.sql.Connection
import services.career.objects.{CareerError, CareerEvent}
import services.career.objects.apiTypes.WorldWrite
import services.career.tables.CareerTable.CareerTable
import services.squad.api.{GetTeamsMessage, RegisterMarketMessage}
import services.system.api.NoRequestMessage
import services.timeline.api.{ResolveRevisionMessage, TimelineWrite}
import services.timeline.objects.{TimelineCommand, WriteStep}

/** Add one revision to existing saves. Never rewrite their opening or historical squads. */
final case class ExpandMarketsMessage() extends NoRequestMessage[Either[CareerError, Unit]]:
  def plan(c: Connection): IO[Either[CareerError, Unit]] =
    CareerTable.forOpening(c, ExpandMarketsMessage.opening).flatMap { careers =>
      careers.traverse_ { (world, owner) =>
        for
          at <- EitherT(ResolveRevisionMessage(world).plan(c))
          teams <- EitherT(GetTeamsMessage(at).plan(c))
          _ <- EitherT(ExpandMarketsMessage.ExpandMarket(WorldWrite(world, at.revision, "expand-market-v1"), owner).plan(c))
            .whenA(!teams.exists(_.marketLeague.isDefined))
        yield ()
      }.value
    }

object ExpandMarketsMessage:
  private[career] val opening = "premier-league-real-2026-12-04-grf22-v1-fc99cc10ca68"

  private final case class ExpandMarket(write: WorldWrite, actor: String) extends TimelineWrite:
    protected def command = TimelineCommand.ExpandMarket
    protected def operationKey = io.circe.Json.fromString(opening)
    protected def execute(c: Connection, step: WriteStep, seed: Long) =
      EitherT(RegisterMarketMessage(step, opening).plan(c)).as(Vector(CareerEvent.MarketExpanded))
