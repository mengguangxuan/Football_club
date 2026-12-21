package services.system

import cats.effect.IO
import services.athlete.api.CalculateMatchFatigueMessage
import services.matches.objects.{LineupStatus, Player}
import SmokeData.*

private[system] object MatchFatigueRegression:
  def run(database: Database): IO[Unit] = database.run { connection =>
    val entrant = Player(fixture, home, substitute, false, 0, LineupStatus.OnField("s10"), Some(5400000))
    val starter = entrant.copy(athleteId = homeRoster.head.id, started = true, enteredMs = Some(0),
      playedMs = 5400000, leftMs = Some(5400000), status = LineupStatus.Withdrawn)
    val players = homeRoster.updated(0, homeRoster.head.copy(condition = homeRoster.head.condition.copy(fitness = 4)))
    def calculate(played: Player*) = CalculateMatchFatigueMessage(players, played.toVector).plan(connection)
    for
      updated <- calculate(starter, entrant)
      duplicate <- calculate(entrant, entrant)
      unused <- calculate(entrant.copy(enteredMs = None, status = LineupStatus.Substitute))
      missing <- calculate(entrant.copy(athleteId = awayRoster.head.id))
      _ <- IO {
        val result = updated.toOption.get
        assert(result.head.condition.fitness == 0)
        assert(result.last.condition.fitness == players.last.condition.fitness - 7)
        assert(result.tail.init == players.tail.init)
        assert(duplicate.isLeft && unused.isLeft && missing.isLeft)
      }
    yield ()
  }
