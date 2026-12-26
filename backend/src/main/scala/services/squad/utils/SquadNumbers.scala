package services.squad.utils

import io.circe.parser.decode
import scala.io.Source
import scala.util.Using
import services.athlete.objects.AthleteId
import services.squad.objects.{ShirtNumber, SquadMembership, TeamId}

private[squad] object SquadNumbers:
  private lazy val reference =
    Using.resource(Source.fromResource("shirt-numbers-2026.json", getClass.getClassLoader)) { input =>
      val clubs = decode[Map[String, Map[String, Int]]](input.mkString).fold(throw _, identity)
      clubs.map { (club, shirts) =>
        require(shirts.values.toSet.size == shirts.size && shirts.values.forall(valid))
        TeamId(club) -> shirts.map((id, n) => AthleteId(id) -> n)
      }
    }

  private def valid(n: Int) = n >= 1 && n <= 99
  private def free(used: scala.collection.Set[Int], preferred: Option[Int]) =
    preferred.filter(n => valid(n) && !used(n)).orElse(((40 to 99) ++ (1 to 39)).find(n => !used(n)))

  /** Reserve real shirts before filling gaps in youth data or existing careers. */
  def current(team: TeamId, active: Vector[SquadMembership]): Vector[ShirtNumber] =
    val known = reference.getOrElse(team, Map.empty[AthleteId, Int])
    if known.isEmpty then Vector.empty
    else
      val ordered = active.sortBy(m => (m.assignedNumber.isEmpty, !known.contains(m.athleteId), m.startsAt, m.athleteId.value))
      val used = scala.collection.mutable.Set.empty[Int]
      ordered.flatMap { m =>
        val original = known.get(m.athleteId)
        free(used, m.assignedNumber.orElse(original)).map { n =>
          used += n
          ShirtNumber(m.athleteId, n, !original.contains(n))
        }
      }.sortBy(_.number)

  def incoming(team: TeamId, id: AthleteId, previous: Option[Int], occupied: Vector[ShirtNumber]): Option[Int] =
    reference.get(team).flatMap { known =>
      free(occupied.map(_.number).toSet, known.get(id).orElse(previous))
    }
