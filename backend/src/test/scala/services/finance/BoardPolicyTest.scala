package services.finance

import cats.effect.{IO, IOApp}
import java.time.Instant
import services.finance.utils.BoardPolicy
import services.squad.objects.{BoardAmbition, Team, TeamBoard, TeamId}

object BoardPolicyTest extends IOApp.Simple:
  def run: IO[Unit] = for
    policy <- BoardPolicy.load
    again <- BoardPolicy.load
    _ <- IO(assert(policy eq again))
    _ <- IO(verify(policy))
  yield ()

  private def verify(policy: BoardPolicy): Unit =
    val united = Team(TeamId("man-utd"), "Manchester United",
      Some(TeamBoard("Chair", BoardAmbition.AvoidRelegation)))
    val winter = policy.budget(united, 2026, true, Vector.empty)
    assert(winter.annualEur == 171432800 && winter.summerNetEur == 117875000)
    assert(winter.emergencyEur == 23000000 && winter.availableEur == 76557800)
    assert(policy.budget(united, 2026, false, Vector.empty).emergencyEur == 0)
    val next = policy.budget(united, 2027, true, Vector.empty)
    assert(next.availableEur == winter.annualEur && next.summerNetEur == 0 && next.emergencyEur == 0)
    assert(BoardPolicy.season(Instant.parse("2027-06-30T15:59:59Z")) == 2026)
    assert(BoardPolicy.season(Instant.parse("2027-06-30T16:00:00Z")) == 2027)
    val hull = policy.budget(united.copy(id = TeamId("hull")), 2026, false, Vector.empty)
    assert(hull.supportEur > 0 && hull.availableEur == hull.annualEur / 4)
    val chelsea = policy.budget(united.copy(id = TeamId("chelsea")), 2026, false, Vector.empty)
    assert(chelsea.summerNetEur < 0 && chelsea.availableEur > chelsea.annualEur)
    val madrid = Team(TeamId("market-541"), "Real Madrid", marketLeague = Some(services.accounts.objects.ClubLeague.LaLiga))
    val estimate = policy.budget(madrid, 2026, false, Vector.empty)
    assert(estimate.accounts.isEmpty && estimate.availableEur == 149500000L)
    assert(policy.fee(services.athlete.objects.AthleteId("api-football-653")) == 4000000L)
    println("Board grants, summer spending, support and July rollover passed")
