package services.matches.objects.apiTypes

import io.circe.{Decoder, Encoder}

enum StatCoverage(val wire: String):
  case Complete extends StatCoverage("complete")
  case Partial extends StatCoverage("partial")
  case NotCollected extends StatCoverage("notCollected")

object StatCoverage:
  given Encoder[StatCoverage] = Encoder.encodeString.contramap(_.wire)
  given Decoder[StatCoverage] = Decoder.decodeString.emap(value =>
    values.find(_.wire == value).toRight("Unknown GRF statistics coverage"))
