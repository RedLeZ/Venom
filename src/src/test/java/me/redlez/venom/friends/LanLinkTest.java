package me.redlez.venom.friends;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class LanLinkTest {
 private static final String SESSION = "123e4567-e89b-12d3-a456-426614174000";

 @Test void onlyIpAndE4mcAddressesAreAccepted() {
  assertTrue(LanLink.valid("192.168.1.5:50000,100.64.0.2:50000", SESSION, "1.21.1"));
  assertTrue(LanLink.valid("192.168.1.5:50000,brave-fox.eu.e4mc.link", SESSION, "1.21.1"));
  assertFalse(LanLink.valid("evil.example.com:25565", SESSION, "1.21.1"));
  assertFalse(LanLink.valid("192.168.1.5:50000\nname=x", SESSION, "1.21.1"));
  assertFalse(LanLink.valid("", SESSION, "1.21.1"));
 }
}
