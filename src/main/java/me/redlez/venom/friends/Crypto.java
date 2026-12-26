package me.redlez.venom.friends;

import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.*;
import java.io.*;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.text.Normalizer;
import java.util.*;

/** The parts of Nostr the friends list needs (BIP-39, NIP-06, BIP-340, NIP-44, npub), using only the JDK.
 *  The curve math is not constant-time: fine for a friend list, do not reuse it for money. */
final class Crypto {
 private static final BigInteger P = new BigInteger("FFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFEFFFFFC2F", 16);
 private static final BigInteger N = new BigInteger("FFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFEBAAEDCE6AF48A03BBFD25E8CD0364141", 16);
 private static final Point G = new Point(
  new BigInteger("79BE667EF9DCBBAC55A06295CE870B07029BFCDB2DCE28D959F2815B16F81798", 16),
  new BigInteger("483ADA7726A3C4655DA4FBFC0E1108A8FD17B448A68554199C47D08FFB10D4B8", 16));
 private static final SecureRandom RANDOM = new SecureRandom();
 private static final HexFormat HEX = HexFormat.of();

 private record Point(BigInteger x, BigInteger y) { }

 // --- curve ---
 private static Point add(Point a, Point b) {
  if (a == null) return b;
  if (b == null) return a;
  BigInteger slope;
  if (a.x.equals(b.x)) {
   if (!a.y.equals(b.y)) return null;
   slope = a.x.multiply(a.x).multiply(BigInteger.valueOf(3)).multiply(a.y.shiftLeft(1).modInverse(P)).mod(P);
  } else slope = b.y.subtract(a.y).multiply(b.x.subtract(a.x).mod(P).modInverse(P)).mod(P);
  BigInteger x = slope.multiply(slope).subtract(a.x).subtract(b.x).mod(P);
  return new Point(x, slope.multiply(a.x.subtract(x)).subtract(a.y).mod(P));
 }
 private static Point multiply(Point point, BigInteger k) {
  Point result = null;
  for (int i = k.bitLength() - 1; i >= 0; i--) {
   result = add(result, result);
   if (k.testBit(i)) result = add(result, point);
  }
  return result;
 }
 private static Point lift(BigInteger x) {
  if (x.compareTo(P) >= 0) throw new IllegalArgumentException("Not a public key");
  BigInteger square = x.pow(3).add(BigInteger.valueOf(7)).mod(P);
  BigInteger y = square.modPow(P.add(BigInteger.ONE).shiftRight(2), P);
  if (!y.multiply(y).mod(P).equals(square)) throw new IllegalArgumentException("Not a public key");
  return new Point(x, y.testBit(0) ? P.subtract(y) : y);
 }
 private static BigInteger secretScalar(byte[] secret) {
  BigInteger d = num(secret);
  if (d.signum() == 0 || d.compareTo(N) >= 0) throw new IllegalArgumentException("Bad secret key");
  return d;
 }
 static byte[] publicKey(byte[] secret) { return bytes(multiply(G, secretScalar(secret)).x); }

 // --- BIP-340 signatures ---
 static byte[] sign(byte[] message, byte[] secret) { return sign(message, secret, random(32)); }
 static byte[] sign(byte[] message, byte[] secret, byte[] aux) {
  BigInteger d = secretScalar(secret);
  Point pub = multiply(G, d);
  if (pub.y.testBit(0)) d = N.subtract(d);
  byte[] t = bytes(d), mask = tagged("BIP0340/aux", aux);
  for (int i = 0; i < 32; i++) t[i] ^= mask[i];
  BigInteger k = num(tagged("BIP0340/nonce", t, bytes(pub.x), message)).mod(N);
  Point r = multiply(G, k);
  if (r.y.testBit(0)) k = N.subtract(k);
  BigInteger e = num(tagged("BIP0340/challenge", bytes(r.x), bytes(pub.x), message)).mod(N);
  return concat(bytes(r.x), bytes(k.add(e.multiply(d)).mod(N)));
 }
 static boolean verify(byte[] message, byte[] publicKey, byte[] signature) {
  if (publicKey.length != 32 || signature.length != 64) return false;
  try {
   Point pub = lift(num(publicKey));
   BigInteger r = num(Arrays.copyOfRange(signature, 0, 32)), s = num(Arrays.copyOfRange(signature, 32, 64));
   if (r.compareTo(P) >= 0 || s.compareTo(N) >= 0) return false;
   BigInteger e = num(tagged("BIP0340/challenge", bytes(r), publicKey, message)).mod(N);
   Point check = add(multiply(G, s), multiply(pub, N.subtract(e)));
   return check != null && !check.y.testBit(0) && check.x.equals(r);
  } catch (IllegalArgumentException e) { return false; }
 }

 // --- 12-word phrase (BIP-39) to Nostr key (NIP-06, path m/44'/1237'/0'/0/0) ---
 private static List<String> wordList() {
  try (var in = Crypto.class.getResourceAsStream("/me/redlez/venom/friends/english.txt")) {
   return new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().toList();
  } catch (IOException e) { throw new UncheckedIOException(e); }
 }
 static String newPhrase() {
  byte[] entropy = random(16);
  BigInteger bits = num(entropy).shiftLeft(4).or(BigInteger.valueOf((sha256(entropy)[0] & 0xff) >>> 4));
  var words = wordList();
  var out = new StringJoiner(" ");
  for (int i = 11; i >= 0; i--) out.add(words.get(bits.shiftRight(i * 11).intValue() & 2047));
  return out.toString();
 }
 /** Tidies the typed phrase and rejects typos (unknown word or wrong checksum). */
 static String checkPhrase(String typed) {
  String[] parts = typed.trim().toLowerCase(Locale.ROOT).split("\\s+");
  if (parts.length != 12) throw new IllegalArgumentException("The phrase must be 12 words");
  var words = wordList();
  BigInteger bits = BigInteger.ZERO;
  for (String part : parts) {
   int i = words.indexOf(part);
   if (i < 0) throw new IllegalArgumentException("\"" + part + "\" isn't one of the phrase words");
   bits = bits.shiftLeft(11).or(BigInteger.valueOf(i));
  }
  byte[] entropy = Arrays.copyOfRange(bytes(bits.shiftRight(4)), 16, 32);
  if ((sha256(entropy)[0] & 0xff) >>> 4 != (bits.intValue() & 15))
   throw new IllegalArgumentException("That phrase has a mistake in it. Check the words and their order");
  return String.join(" ", parts);
 }
 static byte[] secretFromPhrase(String phrase) {
  try {
   var spec = new PBEKeySpec(Normalizer.normalize(phrase, Normalizer.Form.NFKD).toCharArray(), "mnemonic".getBytes(StandardCharsets.UTF_8), 2048, 512);
   byte[] seed = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA512").generateSecret(spec).getEncoded();
   byte[] node = hmac("HmacSHA512", "Bitcoin seed".getBytes(StandardCharsets.UTF_8), seed);
   for (long step : new long[]{0x8000002CL, 0x800004D5L, 0x80000000L, 0, 0}) {
    byte[] key = Arrays.copyOfRange(node, 0, 32), chain = Arrays.copyOfRange(node, 32, 64);
    byte[] data = step >= 0x80000000L ? concat(new byte[1], key) : compressed(key);
    byte[] index = {(byte) (step >>> 24), (byte) (step >>> 16), (byte) (step >>> 8), (byte) step};
    byte[] next = hmac("HmacSHA512", chain, concat(data, index));
    BigInteger child = num(Arrays.copyOfRange(next, 0, 32)).add(num(key)).mod(N);
    node = concat(bytes(child), Arrays.copyOfRange(next, 32, 64));
   }
   return Arrays.copyOfRange(node, 0, 32);
  } catch (GeneralSecurityException e) { throw new IllegalStateException(e); }
 }
 private static byte[] compressed(byte[] secret) {
  Point p = multiply(G, num(secret));
  return concat(new byte[]{(byte) (p.y.testBit(0) ? 3 : 2)}, bytes(p.x));
 }

 // --- NIP-44 v2 encryption ---
 static byte[] conversationKey(byte[] mySecret, byte[] theirPublic) {
  byte[] shared = bytes(multiply(lift(num(theirPublic)), secretScalar(mySecret)).x);
  return hmac("HmacSHA256", "nip44-v2".getBytes(StandardCharsets.UTF_8), shared);
 }
 static String encrypt(String text, byte[] conversationKey) { return encrypt(text, conversationKey, random(32)); }
 static String encrypt(String text, byte[] conversationKey, byte[] nonce) {
  byte[] plain = text.getBytes(StandardCharsets.UTF_8);
  if (plain.length < 1 || plain.length > 65535) throw new IllegalArgumentException("Bad message length");
  byte[] padded = new byte[2 + paddedLength(plain.length)];
  padded[0] = (byte) (plain.length >>> 8); padded[1] = (byte) plain.length;
  System.arraycopy(plain, 0, padded, 2, plain.length);
  byte[] keys = expand(conversationKey, nonce);
  byte[] sealed = chacha(keys, padded);
  byte[] mac = hmac("HmacSHA256", Arrays.copyOfRange(keys, 44, 76), concat(nonce, sealed));
  return Base64.getEncoder().encodeToString(concat(new byte[]{2}, nonce, sealed, mac));
 }
 static String decrypt(String payload, byte[] conversationKey) {
  if (payload.length() < 132 || payload.length() > 87472) throw new IllegalArgumentException("Bad payload");
  byte[] data = Base64.getDecoder().decode(payload);
  if (data.length < 99 || data[0] != 2) throw new IllegalArgumentException("Bad payload");
  byte[] nonce = Arrays.copyOfRange(data, 1, 33), sealed = Arrays.copyOfRange(data, 33, data.length - 32);
  byte[] keys = expand(conversationKey, nonce);
  byte[] mac = hmac("HmacSHA256", Arrays.copyOfRange(keys, 44, 76), concat(nonce, sealed));
  if (!MessageDigest.isEqual(mac, Arrays.copyOfRange(data, data.length - 32, data.length))) throw new IllegalArgumentException("Bad MAC");
  byte[] padded = chacha(keys, sealed);
  int length = (padded[0] & 0xff) << 8 | padded[1] & 0xff;
  if (length == 0 || padded.length != 2 + paddedLength(length)) throw new IllegalArgumentException("Bad padding");
  return new String(padded, 2, length, StandardCharsets.UTF_8);
 }
 private static int paddedLength(int length) {
  if (length <= 32) return 32;
  int next = Integer.highestOneBit(length - 1) << 1;
  int chunk = next <= 256 ? 32 : next / 8;
  return chunk * ((length - 1) / chunk + 1);
 }
 private static byte[] expand(byte[] key, byte[] info) {
  byte[] out = new byte[0], block = new byte[0];
  for (int i = 1; out.length < 76; i++) {
   block = hmac("HmacSHA256", key, concat(block, info, new byte[]{(byte) i}));
   out = concat(out, block);
  }
  return Arrays.copyOf(out, 76);
 }
 private static byte[] chacha(byte[] keys, byte[] data) {
  try {
   Cipher c = Cipher.getInstance("ChaCha20");
   c.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(keys, 0, 32, "ChaCha20"), new ChaCha20ParameterSpec(Arrays.copyOfRange(keys, 32, 44), 0));
   return c.doFinal(data);
  } catch (GeneralSecurityException e) { throw new IllegalStateException(e); }
 }

 // --- npub friend codes (bech32) ---
 private static final String CHARS = "qpzry9x8gf2tvdw0s3jn54khce6mua7l";
 private static int polymod(int[] values) {
  int[] gen = {0x3b6a57b2, 0x26508e6d, 0x1ea119fa, 0x3d4233dd, 0x2a1462b3};
  int check = 1;
  for (int v : values) {
   int top = check >>> 25;
   check = (check & 0x1ffffff) << 5 ^ v;
   for (int i = 0; i < 5; i++) if ((top >> i & 1) != 0) check ^= gen[i];
  }
  return check;
 }
 /** "npub" expanded as bech32 wants it, followed by the data. */
 private static int[] checksumInput(int[] data) {
  int[] all = new int[9 + data.length];
  String prefix = "npub";
  for (int i = 0; i < 4; i++) { all[i] = prefix.charAt(i) >> 5; all[5 + i] = prefix.charAt(i) & 31; }
  System.arraycopy(data, 0, all, 9, data.length);
  return all;
 }
 static String friendCode(byte[] publicKey) {
  int[] data = new int[58];
  BigInteger bits = num(publicKey).shiftLeft(4);
  for (int i = 0; i < 52; i++) data[i] = bits.shiftRight((51 - i) * 5).intValue() & 31;
  int check = polymod(checksumInput(data)) ^ 1;
  for (int i = 0; i < 6; i++) data[52 + i] = check >> 5 * (5 - i) & 31;
  var out = new StringBuilder("npub1");
  for (int v : data) out.append(CHARS.charAt(v));
  return out.toString();
 }
 static byte[] parseFriendCode(String typed) {
  String code = typed.trim().toLowerCase(Locale.ROOT);
  var bad = new IllegalArgumentException("That isn't a valid friend code");
  if (code.length() != 63 || !code.startsWith("npub1")) throw bad;
  int[] data = new int[58];
  for (int i = 0; i < 58; i++) if ((data[i] = CHARS.indexOf(code.charAt(5 + i))) < 0) throw bad;
  if (polymod(checksumInput(data)) != 1) throw bad;
  BigInteger bits = BigInteger.ZERO;
  for (int i = 0; i < 52; i++) bits = bits.shiftLeft(5).or(BigInteger.valueOf(data[i]));
  byte[] key = bytes(bits.shiftRight(4));
  lift(num(key));
  return key;
 }

 // --- helpers ---
 static String hex(byte[] b) { return HEX.formatHex(b); }
 static byte[] unhex(String s) { return HEX.parseHex(s); }
 static byte[] sha256(byte[] data) {
  try { return MessageDigest.getInstance("SHA-256").digest(data); }
  catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
 }
 private static byte[] tagged(String tag, byte[]... parts) {
  byte[] t = sha256(tag.getBytes(StandardCharsets.UTF_8));
  return sha256(concat(t, t, concat(parts)));
 }
 private static byte[] hmac(String algorithm, byte[] key, byte[] data) {
  try { Mac m = Mac.getInstance(algorithm); m.init(new SecretKeySpec(key, algorithm)); return m.doFinal(data); }
  catch (GeneralSecurityException e) { throw new IllegalStateException(e); }
 }
 private static byte[] random(int n) { byte[] b = new byte[n]; RANDOM.nextBytes(b); return b; }
 private static BigInteger num(byte[] b) { return new BigInteger(1, b); }
 private static byte[] bytes(BigInteger n) {
  byte[] raw = n.toByteArray(), out = new byte[32];
  int copy = Math.min(raw.length, 32);
  System.arraycopy(raw, raw.length - copy, out, 32 - copy, copy);
  return out;
 }
 private static byte[] concat(byte[]... parts) {
  var out = new ByteArrayOutputStream();
  for (byte[] p : parts) out.writeBytes(p);
  return out.toByteArray();
 }
}
