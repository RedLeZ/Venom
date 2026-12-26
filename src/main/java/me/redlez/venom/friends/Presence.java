package me.redlez.venom.friends;

/** What we last heard from a friend. */
record Presence(boolean playing, boolean online, long heard, long sent) {
 /** A friend who sends nothing for this long is shown as offline. */
 static final long TIMEOUT = 150_000;

 String label(long now) {
  if (!online || now - heard > TIMEOUT) return "offline";
  return playing ? "playing" : "online";
 }
}
