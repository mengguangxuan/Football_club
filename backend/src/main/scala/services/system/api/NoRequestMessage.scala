package services.system.api

/** A command or query with no business input. The caller still owns the connection. */
trait NoRequestMessage[Response] extends APIMessage[Response]
