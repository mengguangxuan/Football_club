package services.accounts.utils

import cats.effect.IO
import java.nio.charset.StandardCharsets.UTF_8
import java.security.{MessageDigest, SecureRandom}
import java.sql.Connection
import java.time.Instant
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import services.accounts.objects.{Account, AccountCredentials}
import services.accounts.objects.apiTypes.AccountSession
import services.accounts.tables.SessionTable.SessionTable

private[accounts] object AccountSecurity:
  private val random = new SecureRandom()
  private val encoder = Base64.getUrlEncoder.withoutPadding()
  private val decoder = Base64.getUrlDecoder
  private val fakeSalt = encoder.encodeToString(new Array[Byte](16))
  private val tokenLength = 43

  private[accounts] def validUsername(value: String): Boolean = value.matches("[A-Za-z0-9_]{3,24}")
  private[accounts] def validPassword(value: String): Boolean = value.length >= 8 && value.length <= 128
  private[accounts] def validToken(value: String): Boolean =
    value.length == tokenLength && value.matches("[A-Za-z0-9_-]+")

  private[accounts] def credentials(account: Account, password: String): IO[AccountCredentials] =
    IO.blocking {
      val salt = randomCode(16)
      AccountCredentials(account, salt, encoder.encodeToString(derive(password, salt)))
    }

  private[accounts] def check(password: String, stored: Option[AccountCredentials]): IO[Boolean] =
    IO.blocking {
      val computed = derive(password, stored.map(_.salt).getOrElse(fakeSalt))
      stored.exists(value => MessageDigest.isEqual(computed, decoder.decode(value.hash)))
    }

  private[accounts] def hashToken(token: String): String =
    encoder.encodeToString(MessageDigest.getInstance("SHA-256").digest(token.getBytes(UTF_8)))

  private[accounts] def issue(connection: Connection, account: Account): IO[AccountSession] =
    IO.blocking(randomCode(32)).flatMap { token =>
      val expiresAt = Instant.now().plusSeconds(12 * 3600).getEpochSecond
      SessionTable.insert(connection, hashToken(token), account.id, expiresAt).as(AccountSession(account, token))
    }

  private def randomCode(size: Int): String =
    val bytes = new Array[Byte](size)
    random.nextBytes(bytes)
    encoder.encodeToString(bytes)

  private def derive(password: String, salt: String): Array[Byte] =
    val spec = new PBEKeySpec(password.toCharArray, decoder.decode(salt), 600000, 256)
    try SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded
    finally spec.clearPassword()
