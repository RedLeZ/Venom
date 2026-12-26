package me.redlez.venom.friends;

import me.redlez.dragonruntime.internal.Json;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FriendCodeTest {
 private final byte[] secret = Crypto.sha256(new byte[] { 1 }), other = Crypto.sha256(new byte[] { 2 });
 private final String key = Crypto.hex(Crypto.publicKey(secret)), code = FriendCode.of(key);

 @Test void looksRightAndStaysTheSame() {
  assertTrue(code.matches("Venom-[A-Z2-9]{4}-[A-Z2-9]{4}-[A-Z2-9]{4}"), code);
  assertEquals(code, FriendCode.of(key));
  assertNotEquals(code, FriendCode.of(Crypto.hex(Crypto.publicKey(other))));
 }

 @Test void typingIsForgiving() {
  assertEquals(code, FriendCode.parse("  " + code.toLowerCase() + " "));
  assertEquals(code, FriendCode.parse(code.replace("-", "")));
  assertNull(FriendCode.parse("Venom-1234"));
  assertNull(FriendCode.parse(Crypto.friendCode(Crypto.unhex(key))));
 }

 @Test void lookupFindsTheOwnerOnly() throws Exception {
  var record = Json.parse(Event.lookup(secret, 100));
  assertEquals(key, Event.lookupOwner(record, code));
  // Someone else publishing under our code is ignored.
  String forged = Event.lookup(other, 100).replace(FriendCode.of(Crypto.hex(Crypto.publicKey(other))), code);
  assertNull(Event.lookupOwner(Json.parse(forged), code));
 }
}
