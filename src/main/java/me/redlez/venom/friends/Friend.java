package me.redlez.venom.friends;

public record Friend(String key, String name, State state, long time) {
 public enum State { INCOMING, OUTGOING, FRIEND, REMOVED, BLOCKED }

 public String code() { return FriendCode.of(key); }
 /** The first group of the code, to tell apart players with the same name. */
 public String tag() { return code().substring(6, 10); }

 public String title() { return name.isBlank() ? code() : name + "  (" + tag() + ")"; }

 @Override public String toString() {
  return title() + "  |  " + switch (state) {
   case INCOMING -> "wants to be your friend";
   case OUTGOING -> "request sent";
   case FRIEND -> "friend";
   case REMOVED -> "removed";
   case BLOCKED -> "blocked";
  };
 }
}
