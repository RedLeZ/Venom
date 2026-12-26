package me.redlez.venom.friends;

import java.math.BigInteger;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Venom-XXXX-XXXX-XXXX friend codes. A code is a fingerprint of the account's public key, so it can't
 * be turned back into the key: it is looked up on the relays, and the answer checked against the code.
 */
final class FriendCode {
 private static final String ALPHABET = "ABCDEFGHJKMNPQRSTVWXYZ23456789";
 /** Repeated hashing makes it far too expensive to create another key with the same code. Changing this changes every code. */
 private static final int ROUNDS = 50_000;
 private static final Map<String, String> cache = new ConcurrentHashMap<>();

 static String of(String publicKey) { return cache.computeIfAbsent(publicKey, FriendCode::derive); }

 private static String derive(String publicKey) {
  byte[] key = Crypto.unhex(publicKey), hash = Crypto.sha256(("venom-friend-v1" + publicKey).getBytes(java.nio.charset.StandardCharsets.UTF_8));
  byte[] both = Arrays.copyOf(hash, hash.length + key.length);
  for (int i = 0; i < ROUNDS; i++) {
   System.arraycopy(hash, 0, both, 0, hash.length);
   System.arraycopy(key, 0, both, hash.length, key.length);
   hash = Crypto.sha256(both);
  }
  var number = new BigInteger(1, hash);
  var code = new StringBuilder("Venom");
  var base = BigInteger.valueOf(ALPHABET.length());
  for (int i = 0; i < 12; i++) {
   var parts = number.divideAndRemainder(base);
   number = parts[0];
   if (i % 4 == 0) code.append('-');
   code.append(ALPHABET.charAt(parts[1].intValue()));
  }
  return code.toString();
 }

 /** Tidies a typed code (any case, spaces or dashes), or returns null if it isn't a Venom code. */
 static String parse(String typed) {
  String text = typed.replaceAll("[\\s-]", "").toUpperCase(Locale.ROOT);
  if (text.length() != 17 || !text.startsWith("VENOM")) return null;
  String body = text.substring(5);
  if (!body.chars().allMatch(c -> ALPHABET.indexOf(c) >= 0)) return null;
  return "Venom-" + body.substring(0, 4) + "-" + body.substring(4, 8) + "-" + body.substring(8);
 }
}
