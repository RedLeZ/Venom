package me.redlez.venom.friends;

/** The rules for how a friendship changes. No networking here, so they're easy to test. */
final class FriendBook {
 record Result(Friend friend, String reply) { }

 /** Minecraft-style names only: letters, digits and _, 16 at most. */
 static String cleanName(String name) {
  String clean = name.replaceAll("[^A-Za-z0-9_]", "");
  return clean.length() > 16 ? clean.substring(0, 16) : clean;
 }

 /** What happens when a message arrives. "old" is null for a stranger. A null result means ignore it. */
 static Result receive(Friend old, String from, String type, String name, long time) {
  // Relays repeat messages and send old ones again, so only newer ones count.
  if (old != null && (old.state() == Friend.State.BLOCKED || time <= old.time())) return null;
  var state = old == null ? null : old.state();
  String clean = cleanName(name);
  return switch (type) {
   case "request" -> state == Friend.State.OUTGOING || state == Friend.State.FRIEND
     ? new Result(new Friend(from, clean, Friend.State.FRIEND, time), "accept")
     : new Result(new Friend(from, clean, Friend.State.INCOMING, time), null);
   case "accept" -> state == Friend.State.OUTGOING || state == Friend.State.FRIEND
     ? new Result(new Friend(from, clean, Friend.State.FRIEND, time), null) : null;
   case "remove" -> old == null ? null : new Result(new Friend(from, old.name(), Friend.State.REMOVED, time), null);
   default -> null;
  };
 }
}
