package services.system

import cats.effect.{IO, IOApp}
import services.ai.objects.AIError
import services.career.api.CreateWorldMessage
import services.career.objects.CareerError
import services.dressingroom.api.{GetConversationsMessage, TalkToPlayerMessage}
import services.finance.api.{GetClubFinancesMessage, NegotiateTransferMessage, RequestBudgetMessage}
import services.finance.objects.ClubDecision
import services.system.api.APIMessage
import services.tactics.api.TranslateCoachTacticMessage
import services.timeline.api.ResolveRevisionMessage
import SmokeData.*

/** Exercise the production AI plans and local decisions with the external client disabled. */
object OfflineAIRegression extends IOApp.Simple:
  def run: IO[Unit] = SmokeDatabase.use { db =>
    def ok[A](message: APIMessage[Either[CareerError, A]]) =
      db.runTransaction(message.plan).map(_.fold(e => throw new AssertionError(e), identity))
    for
      _ <- IO(require(sys.env.get("FOOTBALL_AI_ENABLED").contains("0"), "Set FOOTBALL_AI_ENABLED=0"))
      initial <- ok(CreateWorldMessage(world, "open", setup))
      at <- ok(ResolveRevisionMessage(world))
      translate <- ok(TranslateCoachTacticMessage(at, home, None, tactic.formation, Some(a.lineup), None, "多直塞"))
      talk <- ok(TalkToPlayerMessage(write(initial, "talk"), world.value, home, homeRoster.head.id, "准备好了吗？"))
      ask <- ok(NegotiateTransferMessage(write(initial, "ask"), world.value, home, away, awayBench, None, ""))
      result <- translate
      quote <- ask
      before <- ok(ResolveRevisionMessage(world))
      _ <- IO(assert(result == Left(AIError.Disabled) && before == at))
      quoted <- ok(quote)
      late <- talk
      conflict <- db.runTransaction(late.plan)
      request = RequestBudgetMessage(write(quoted, "board"), world.value, home, 1000000, "补强")
      board <- ok(request)
      decision <- board
      approved <- ok(decision)
      replay <- ok(request).flatten.flatMap(ok)
      current <- ok(ResolveRevisionMessage(world))
      finances <- ok(GetClubFinancesMessage(current))
      talks <- ok(GetConversationsMessage(current, home))
      _ <- IO {
        assert(conflict.left.exists(_.isInstanceOf[CareerError.Conflict]) && talks.isEmpty, conflict)
        assert(replay == approved && current.revision == approved.revision, current)
        assert(current.instant == start.plusSeconds(35 * 60), current)
        assert(finances.decisions.collect { case t: ClubDecision.Transfer => t.ai } == Vector(false), finances.decisions)
        assert(finances.decisions.collect { case b: ClubDecision.Budget => b.grantedEur -> b.ai } ==
          Vector(1000000L -> false), finances.decisions)
      }
    yield ()
  }
