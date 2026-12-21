package services.matches.utils

import scala.collection.mutable
import services.matches.objects.MatchFrame
import services.athlete.objects.AthleteId

private[matches] object PlayerHeatmaps:
  private val columns = 10
  private val rows = 6

  private[matches] def build(frames: Vector[MatchFrame]): Map[AthleteId, Vector[Vector[Int]]] =
    def cell(coordinate: Double, size: Int): Int =
      (coordinate * size / 100).toInt.max(0).min(size - 1)

    val grids = mutable.Map.empty[AthleteId, Array[Array[Int]]]
    frames.iterator.flatMap(_.players).foreach { player =>
      val grid = grids.getOrElseUpdate(player.athleteId, Array.ofDim[Int](rows, columns))
      grid(cell(player.point.y, rows))(cell(player.point.x, columns)) += 1
    }
    grids.iterator.map { (athlete, grid) => athlete -> grid.iterator.map(_.toVector).toVector }.toMap
