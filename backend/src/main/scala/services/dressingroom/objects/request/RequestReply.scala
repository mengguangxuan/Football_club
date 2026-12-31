package services.dressingroom.objects

import io.circe.{Decoder, Encoder}

enum RequestReply:
  case Explain, Decline, Promise

object RequestReply:
  given Encoder[RequestReply] = Encoder.encodeString.contramap(_.productPrefix)
  given Decoder[RequestReply] = Decoder.decodeString.emap(s =>
    values.find(_.productPrefix == s).toRight("Invalid RequestReply"))
