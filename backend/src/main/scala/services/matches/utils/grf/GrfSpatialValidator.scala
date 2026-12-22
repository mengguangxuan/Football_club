package services.matches.utils.grf

import services.matches.objects.apiTypes.*
import services.matches.utils.grf.protocol.GrfReport

private[matches] object GrfSpatialValidator:
  def check(report: GrfReport): Unit =
    val live = report.openPlayMs
    report.teams.foreach { team =>
      val side = team.side
      val shape = team.shape
      require((shape.firstHalf.samples.toLong + shape.secondHalf.samples) * 10 <= live)
      require((shape.firstHalf.lineSamples.toLong + shape.secondHalf.lineSamples) * 10 <= live)
      val passes = team.movement.passes
      verifyPasses(side, passes, team.passContext)
      val byPlayer = passes.groupBy(_.passer)
      val players = report.players.filter(_.side == side)
      players.foreach { player =>
        val space = player.spatial
        require((space.firstHalf.samples.toLong + space.secondHalf.samples) * 10 <= live)
        verifyPasses(side, byPlayer.getOrElse(player.squadIndex, Vector.empty), player.passContext)
      }
      require(players.map(p => p.spatial.firstHalf.samples.toLong + p.spatial.secondHalf.samples).sum * 10 <= live * 11L)
    }

  def verifyPasses(side: Int, passes: Vector[PassAttempt[Int]], context: PassContext): Unit =
    def count(group: Vector[PassAttempt[Int]]): PassGroup =
      PassGroup(group.size, group.count(_.result == PassOutcome.Completed),
        group.count(_.result == PassOutcome.Unresolved))
    val direction = if side == 0 then 1 else -1
    val (defensive, rest) = passes.partition(_.start.xMeters * direction < -55.0 / 3)
    val (middle, attacking) = rest.partition(_.start.xMeters * direction < 55.0 / 3)
    require(context == PassContext(count(defensive), count(middle), count(attacking),
      count(passes.filter(_.nearbyOpponent)), count(passes.filter(_.cross))), "GRF pass groups disagree with release samples")
