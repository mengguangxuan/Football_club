package services.athlete

import io.circe.Json
import io.circe.syntax.*
import services.athlete.objects.{AthleteAttributes, Attribute}
import java.nio.file.{Files, Path}

object AttributeRegression:
  def main(args: Array[String]): Unit = verify()

  def verify(): Unit =
    val enumText = Files.readString(Path.of("football/third_party/gfootball_engine/src/utils.hpp"))
      .split("enum PlayerStat \\{")(1).split("player_stat_max").head
    val keys = enumText.split(",").map(_.trim).filter(_.nonEmpty).toVector
    assert(keys.distinct.size == 22)
    val attrs = Json.fromFields(keys.zipWithIndex.reverse.map((key, i) =>
      key -> Json.fromFloatOrNull((i + 1) / 100f)))
    val values = attrs.as[AthleteAttributes].fold(throw _, identity)
    assert(values.asJson == attrs)
    assert(Attribute.values.length == keys.size)
    Attribute.values.zipWithIndex.foreach { (attribute, i) =>
      assert(attribute.read(values) == (i + 1) / 100f, keys(i))
      assert(attribute.asJson.as[Attribute].contains(attribute))
    }
    assert(values.physicalVelocity == .04f && values.technicalShot == .15f)
    assert(values.technicalShortPass == .12f)
    assert(attrs.mapObject(_.remove("physical_velocity")).as[AthleteAttributes].isLeft)
    assert(attrs.mapObject(_.add("extra", Json.Null)).as[AthleteAttributes].isLeft)
    for bad <- Vector(Json.Null, Json.True, Json.fromInt(0), Json.fromInt(2)) do
      assert(attrs.mapObject(_.add("technical_shot", bad)).as[AthleteAttributes].isLeft)
    assert(!AthleteAttributes.valid(values.copy(technicalShot = Float.NaN)))
