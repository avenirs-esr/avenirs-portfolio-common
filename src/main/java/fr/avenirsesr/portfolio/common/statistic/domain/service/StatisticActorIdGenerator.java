package fr.avenirsesr.portfolio.common.statistic.domain.service;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.HexFormat;
import java.util.Locale;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Computes the pseudonymized id of an actor: HMAC-SHA256 of its normalized eppn (trimmed and in
 * lower case) with a secret shared by the emitting services, as 64 lowercase hexadecimal
 * characters. The same eppn always gives the same id, whatever its case, as long as the secret does
 * not change.
 */
public class StatisticActorIdGenerator {
  public static final int ACTOR_ID_LENGTH = 64;
  private static final String ALGORITHM = "HmacSHA256";

  private final SecretKeySpec key;

  public StatisticActorIdGenerator(String secret) {
    if (secret == null || secret.isBlank()) {
      throw new IllegalArgumentException("The statistic actor secret must be configured");
    }
    this.key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), ALGORITHM);
  }

  public String generate(String eppn) {
    if (eppn == null || eppn.isBlank()) {
      throw new IllegalArgumentException("The eppn is required to compute the actor id");
    }
    try {
      Mac mac = Mac.getInstance(ALGORITHM);
      mac.init(key);
      return HexFormat.of()
          .formatHex(mac.doFinal(normalize(eppn).getBytes(StandardCharsets.UTF_8)));
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException("Unable to compute the statistic actor id", e);
    }
  }

  private static String normalize(String eppn) {
    return eppn.strip().toLowerCase(Locale.ROOT);
  }
}
