package services.matches

import services.athlete.objects.{AthleteId, Position}
import services.athlete.objects.apiTypes.PositionSuitability
import services.matches.utils.LineupRecommendations
import services.squad.objects.apiTypes.SquadDepth

object LineupBenchTest:
  def main(args: Array[String]): Unit = verify()

  def verify(): Unit =
    def rated(prefix: String, position: Position, scores: Range) = scores.toVector.map { score =>
      PositionSuitability(AthleteId(s"$prefix-$score"), position, Some(score), Vector.empty, Some(score))
    }
    val keepers = rated("keeper", Position.Goalkeeper, 95 to 97)
    val outfield = rated("wing", Position.Winger, 60 to 74)
    def bench(rows: Vector[PositionSuitability]) =
      val depth = SquadDepth(Vector.empty, 0, Vector.empty, rows)
      LineupRecommendations.select(depth, coverVacancies = false).lineup.substitutes
    assert(bench(keepers ++ outfield) == keepers.last.athleteId +: outfield.reverse.take(11).map(_.athleteId))
    assert(bench(outfield) == outfield.reverse.take(12).map(_.athleteId))
    assert(bench(keepers) == Vector(keepers.last.athleteId))
