package me.redlez.venom.friends;

import me.redlez.dragonruntime.internal.Json;
import java.nio.charset.StandardCharsets;

/** A signed Nostr event addressed to one person. */
record Event(String id, int kind, String from, long time, String to, String content, String signature) {
 static final int KIND = 4515;
 /** In Nostr's temporary range: relays pass it on without keeping it. */
 static final int PRESENCE = 24515;

 /** A public record that lets others find an account by its Venom code. Relays keep the latest one. */
 static final int LOOKUP = 30515;

 static String lookup(byte[] secret, long time) {
  String from = Crypto.hex(Crypto.publicKey(secret)), code = FriendCode.of(from);
  byte[] id = lookupHash(from, time, code);
  return "{\"id\":\"" + Crypto.hex(id) + "\",\"pubkey\":\"" + from + "\",\"created_at\":" + time + ",\"kind\":" + LOOKUP
    + ",\"tags\":[[\"d\",\"" + code + "\"]],\"content\":\"\",\"sig\":\"" + Crypto.hex(Crypto.sign(id, secret)) + "\"}";
 }
 /** The public key behind a code, or null unless the record is really signed by the key the code belongs to. */
 static String lookupOwner(Object json, String code) {
  try {
   String from = Json.string(Json.get(json, "pubkey"), "");
   if (!from.matches("[0-9a-f]{64}") || Json.integer(Json.get(json, "kind"), 0) != LOOKUP || !FriendCode.of(from).equals(code)) return null;
   byte[] id = lookupHash(from, Json.longValue(Json.get(json, "created_at"), 0), code);
   byte[] signature = Crypto.unhex(Json.string(Json.get(json, "sig"), ""));
   return Crypto.verify(id, Crypto.unhex(from), signature) ? from : null;
  } catch (RuntimeException e) { return null; }
 }
 private static byte[] lookupHash(String from, long time, String code) {
  String data = "[0,\"" + from + "\"," + time + "," + LOOKUP + ",[[\"d\",\"" + code + "\"]],\"\"]";
  return Crypto.sha256(data.getBytes(StandardCharsets.UTF_8));
 }

 static Event create(byte[] secret, int kind, String to, long time, String content) {
  String from = Crypto.hex(Crypto.publicKey(secret));
  byte[] id = hash(kind, from, time, to, content);
  return new Event(Crypto.hex(id), kind, from, time, to, content, Crypto.hex(Crypto.sign(id, secret)));
 }
 // "to" and "from" are hex and content is base64, so none of them need JSON escaping.
 private static byte[] hash(int kind, String from, long time, String to, String content) {
  String data = "[0,\"" + from + "\"," + time + "," + kind + ",[[\"p\",\"" + to + "\"]],\"" + content + "\"]";
  return Crypto.sha256(data.getBytes(StandardCharsets.UTF_8));
 }
 String json() {
  return "{\"id\":\"" + id + "\",\"pubkey\":\"" + from + "\",\"created_at\":" + time + ",\"kind\":" + kind
    + ",\"tags\":[[\"p\",\"" + to + "\"]],\"content\":\"" + content + "\",\"sig\":\"" + signature + "\"}";
 }
 /** Returns the event only if it's for me and the signature is real, otherwise null. */
 static Event verified(Object json, String me) {
  try {
   String from = Json.string(Json.get(json, "pubkey"), ""), content = Json.string(Json.get(json, "content"), "");
   long time = Json.longValue(Json.get(json, "created_at"), 0);
   int kind = Json.integer(Json.get(json, "kind"), 0);
   if (kind != KIND && kind != PRESENCE) return null;
   String signature = Json.string(Json.get(json, "sig"), "");
   var tag = Json.array(Json.array(Json.get(json, "tags")).get(0));
   if (!from.matches("[0-9a-f]{64}") || !content.matches("[A-Za-z0-9+/=]+")) return null;
   if (!"p".equals(tag.get(0)) || !me.equals(tag.get(1))) return null;
   byte[] id = hash(kind, from, time, me, content);
   if (!Crypto.verify(id, Crypto.unhex(from), Crypto.unhex(signature))) return null;
   return new Event(Crypto.hex(id), kind, from, time, me, content, signature);
  } catch (RuntimeException e) { return null; }
 }
}
