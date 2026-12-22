package services.system

import cats.effect.IO
import services.athlete.api.CalculateMatchFatigueMessage
import services.matches.objects.apiTypes.PlayingTime
import SmokeData.*

private[system] object MatchFatigueRegression:
  def run(database: Database): IO[Unit] = database.run { connection =>
    val entrant = PlayingTime(substitute, false, Some(0))
    val starter = PlayingTime(homeRoster.head.id, true, Some(5400000))
    val players = homeRoster.updated(0, homeRoster.head.copy(condition = homeRoster.head.condition.copy(fitness = 4)))
    def calculate(played: PlayingTime*) = CalculateMatchFatigueMessage(players, played.toVector).plan(connection)
    for
      updated <- calculate(starter, entrant)
      duplicate <- calculate(entrant, entrant)
      unused <- calculate(entrant.copy(durationMs = None))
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
