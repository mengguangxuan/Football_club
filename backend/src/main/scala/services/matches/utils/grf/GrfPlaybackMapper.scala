package services.matches.utils.grf

import services.athlete.objects.AthleteId
import services.matches.objects.*
import services.matches.utils.grf.protocol.GrfResponse.{Sample, Status}

private[matches] object GrfPlaybackMapper:
  def playback(samples: Vector[Sample], squads: Vector[Vector[AthleteId]], fromMs: Int,
      priorTick: Int, status: Status): Vector[MatchFrame] =
    def point(x: Double, y: Double): PitchPoint =
      require(x.isFinite && y.isFinite)
      PitchPoint((x + 1) * 50, (y / 0.42 + 1) * 50)
    var lastMs = fromMs
    var lastTick = priorTick
    samples.zipWithIndex.map { (sample, index) =>
      require(sample.ms >= lastMs && sample.ms <= status.matchTimeMs)
      require(sample.tick >= lastTick && sample.tick <= status.physicsTick)
      require(sample.ball.size == 3 && sample.ball.last.isFinite && sample.teams.size == squads.size)
      lastMs = sample.ms
      lastTick = sample.tick
      val players = sample.teams.zip(squads).flatMap { (team, ids) =>
        require(team.size <= 11 && team.map(_.id).distinct.size == team.size && team.forall(p => ids.indices.contains(p.id)))
        team.map(p => PlayerPosition(ids(p.id), point(p.x, p.y)))
      }
      MatchFrame(MatchClock(sample.ms, index), point(sample.ball(0), sample.ball(1)), Some(sample.ball(2)), players)
    }
