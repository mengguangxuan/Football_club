package services.dressingroom.objects

import io.circe.{Decoder, Encoder}

enum RequestStatus:
  case Waiting, Explained, Declined, Promised, Fulfilled, Broken, Withdrawn, Cancelled

object RequestStatus:
  given Encoder[RequestStatus] = Encoder.encodeString.contramap(_.productPrefix)
  given Decoder[RequestStatus] = Decoder.decodeString.emap(s =>
    values.find(_.productPrefix == s).toRight("Invalid RequestStatus"))
