package me.redlez.venom.friends;

import me.redlez.dragonruntime.internal.Json;
import me.redlez.venom.game.GameService;

import javafx.animation.*;
import javafx.application.Platform;
import javafx.beans.property.*;
import javafx.collections.*;
import java.net.URI;
import java.net.http.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.prefs.*;

/** Talks to the public relays and keeps the friend list. Call its methods on the JavaFX thread. */
public final class FriendService {
 public static final ObservableList<Friend> friends = FXCollections.observableArrayList();
 public static final StringProperty status = new SimpleStringProperty(""), code = new SimpleStringProperty("");
 private static final String[] RELAYS = {"wss://relay.damus.io", "wss://nos.lol", "wss://relay.primal.net"};
 private static final HttpClient HTTP = HttpClient.newHttpClient();
 private static final Map<String, WebSocket> sockets = new ConcurrentHashMap<>();
 private static final Map<WebSocket, CompletableFuture<?>> sending = new WeakHashMap<>();
 private static final ScheduledExecutorService worker = Executors.newSingleThreadScheduledExecutor(r -> {
  var t = new Thread(r, "friends"); t.setDaemon(true); return t;
 });
 private static final Preferences store = GameService.prefs.node("friends");
 private static volatile byte[] secret;
 private static volatile String me, phrase;
 private static volatile int account; // goes up on restore, so old connections stop
 private static boolean started;
 public static final ObservableMap<String, String> presence = FXCollections.observableHashMap(); // friend key to label
 private static final Map<String, Presence> heard = new HashMap<>();
 private static final Set<String> seen = new LinkedHashSet<>();
 private static final Map<String, byte[]> conversations = new ConcurrentHashMap<>();
 private static boolean signedIn;
 private static String announced = "offline";
 private static long announcedAt;
 private static String announcedLan = "";
 private static String announcedName = "";
 private static String announcedSkin = "";
 private static Timeline timer;
 private static volatile String wanted; // the Venom code we're looking up
 private static CompletableFuture<Void> search;

 /** Loads or creates the account and connects. Safe to call more than once. */
 public static void start() {
  signedIn = true;
  if (timer == null) {
   timer = new Timeline(new KeyFrame(javafx.util.Duration.seconds(5), e -> tick()));
   timer.setCycleCount(Animation.INDEFINITE);
   timer.play();
  }
  if (started) { tick(); return; }
  started = true;
  status.set("Loading your account...");
  worker.execute(() -> {
   try {
    String words = Vault.load();
    if (words == null) { words = Crypto.newPhrase(); Vault.save(words); }
    use(words);
   } catch (Exception e) {
    Platform.runLater(() -> { started = false; status.set("Friends couldn't start: " + e.getMessage()); });
   }
  });
 }

 /** Shows us as offline to friends, for sign-out. */
 public static void signOut() {
  signedIn = false;
  tick();
 }

 /** Says goodbye as the launcher closes, waiting two seconds at most. */
 public static void shutdown() {
  signedIn = false;
  if (me == null || announced.equals("offline")) return;
  var goodbye = announce("offline", false, friendKeys());
  try { goodbye.get(2, TimeUnit.SECONDS); }
  catch (InterruptedException | ExecutionException | TimeoutException e) { /* friends will time us out */ }
 }

 public static boolean appearOffline() { return store.getBoolean("hidden", false); }
 public static void appearOffline(boolean hidden) { store.putBoolean("hidden", hidden); tick(); }

 private static String myState() {
  if (!signedIn || appearOffline()) return "offline";
  return "Minecraft is running".equals(GameService.status.get()) ? "playing" : "launcher";
 }

 /** Sends our status when it changes and once a minute, and times out quiet friends. */
 private static void tick() {
  if (me != null && !sockets.isEmpty()) {
   String state = myState();
   boolean changed = !state.equals(announced);
   String lan = state.equals("playing") ? LanLink.hosting() : "";
   boolean lanChanged = !lan.equals(announcedLan);
   if (changed || lanChanged || !state.equals("offline") && !Skins.mine().concat("|" + Skins.slim()).equals(announcedSkin) || !state.equals("offline") && !myName().equals(announcedName) || !state.equals("offline") && System.currentTimeMillis() - announcedAt >= 60_000) {
    announcedLan = lan;
    // Coming online asks friends to answer, so we don't wait a minute to see them.
    announce(state, changed && announced.equals("offline"), friendKeys());
   }
  }
  long now = System.currentTimeMillis();
  heard.forEach((key, p) -> presence.put(key, p.label(now)));
  LanLink.keepOnly(friendKeys().stream().filter(k -> !"offline".equals(presence.getOrDefault(k, "offline"))).toList());
  var list = new StringBuilder();
  for (Friend f : friends) {
   if (f.state() != Friend.State.FRIEND) continue;
   String status = LanLink.isHosting(f.key()) ? "hosting" : presence.getOrDefault(f.key(), "offline");
   list.append(f.name().isBlank() ? f.code() : f.name()).append('\t').append(status).append('\n');
  }
  LanLink.friends(list.toString());
  var folder = LanLink.folder();
  if (folder != null) Skins.export(folder, myName(), friends.stream().filter(f -> f.state() == Friend.State.FRIEND).toList());
 }

 private static String myName() {
  return GameService.username == null ? "" : FriendBook.cleanName(GameService.username);
 }

 private static List<String> friendKeys() {
  return friends.stream().filter(f -> f.state() == Friend.State.FRIEND).map(Friend::key).toList();
 }

 private static CompletableFuture<Void> announce(String state, boolean askReply, List<String> to) {
  announced = state;
  announcedName = myName();
  announcedAt = System.currentTimeMillis();
  announcedSkin = Skins.mine() + "|" + Skins.slim();
  String skin = state.equals("offline") || Skins.mine().isEmpty() ? "" : ",\"skin\":\"" + Skins.mine() + "\",\"slim\":" + Skins.slim();
  return publish(Event.PRESENCE, to, "{\"type\":\"presence\",\"state\":\"" + state + "\",\"name\":\"" + announcedName + "\",\"reply\":" + askReply + skin + (state.equals("playing") ? LanLink.hosting() : "") + "}", now());
 }

 /** Called on the JavaFX thread when an accepted friend's status arrives. */
 private static void heardFrom(Event event, Object data) {
  Friend friend = find(event.from());
  if (friend == null || friend.state() != Friend.State.FRIEND) return;
  Presence old = heard.get(event.from());
  // Ignore stale or replayed messages.
  if (Math.abs(now() - event.time()) > 600 || old != null && event.time() < old.sent()) return;
  String state = Json.string(Json.get(data, "state"), "");
  var latest = new Presence(state.equals("playing"), state.equals("playing") || state.equals("launcher"),
    System.currentTimeMillis(), event.time());
  heard.put(event.from(), latest);
  LanLink.heard(event.from(), Json.string(Json.get(data, "name"), ""), data);
  // Status messages carry the current name, so a rename reaches friends.
  String name = FriendBook.cleanName(Json.string(Json.get(data, "name"), ""));
  if (!name.isEmpty() && !name.equals(friend.name()))
   put(new Friend(friend.key(), name, friend.state(), friend.time()));
  presence.put(event.from(), latest.label(latest.heard()));
  String hash = Json.string(Json.get(data, "skin"), "");
  if (Skins.heard(event.from(), hash, Json.bool(Json.get(data, "slim"), false)))
   sendSkinMessage(event.from(), "{\"type\":\"skinreq\",\"hash\":\"" + hash + "\"}");
  if (Json.bool(Json.get(data, "reply"), false) && !myState().equals("offline")) announce(myState(), false, List.of(event.from()));
 }

 /** Skin requests and replies, from accepted friends only. */
 private static void skinMessage(Event event, String type, Object data) {
  Friend friend = find(event.from());
  if (friend == null || friend.state() != Friend.State.FRIEND || Math.abs(now() - event.time()) > 600) return;
  if (type.equals("skin")) Skins.received(event.from(), Json.string(Json.get(data, "png"), ""));
  if (type.equals("skinreq") && !myState().equals("offline")) {
   String png = Skins.answer(event.from(), Json.string(Json.get(data, "hash"), ""));
   if (png != null) sendSkinMessage(event.from(), "{\"type\":\"skin\",\"png\":\"" + png + "\"}");
  }
 }

 private static void sendSkinMessage(String to, String text) { publish(Event.PRESENCE, List.of(to), text, now()); }

 public static void restore(String typed) {
  String words = Crypto.checkPhrase(typed);
  status.set("Restoring...");
  worker.execute(() -> {
   try {
    Vault.save(words);
    use(words);
   } catch (Exception e) { say("Couldn't restore: " + e.getMessage()); }
  });
 }

 private static void use(String words) {
  byte[] key = Crypto.secretFromPhrase(words);
  int mine = ++account;
  sockets.values().forEach(WebSocket::abort);
  sockets.clear();
  secret = key; phrase = words; me = Crypto.hex(Crypto.publicKey(key));
  String myCode = FriendCode.of(me);
  Platform.runLater(() -> {
   heard.clear(); presence.clear(); conversations.clear(); announced = "offline";
   code.set(myCode);
   load();
   status.set("Connecting...");
   for (String relay : RELAYS) connect(relay, mine);
  });
 }

 public static String phrase() { return phrase; }

 /** Accepts a Venom code or an older npub code. Fails with a message for the player. */
 public static CompletableFuture<Void> add(String typed) {
  if (me == null) throw new IllegalArgumentException("Your account isn't ready yet");
  String venom = FriendCode.parse(typed);
  if (venom == null) {
   if (!typed.strip().toLowerCase(Locale.ROOT).startsWith("npub1"))
    throw new IllegalArgumentException("A friend code looks like Venom-XXXX-XXXX-XXXX");
   addKey(Crypto.hex(Crypto.parseFriendCode(typed)));
   return CompletableFuture.completedFuture(null);
  }
  Friend known = friends.stream().filter(f -> f.code().equals(venom)).findFirst().orElse(null);
  if (venom.equals(code.get()) || known != null) {
   addKey(known == null ? me : known.key());
   return CompletableFuture.completedFuture(null);
  }
  if (sockets.isEmpty()) throw new IllegalArgumentException("Not connected yet. Try again in a moment");
  if (search != null && !search.isDone()) throw new IllegalArgumentException("Still looking for the last code");
  var found = search = new CompletableFuture<>();
  wanted = venom;
  status.set("Looking for " + venom + "...");
  sockets.values().forEach(socket -> write(socket,
    "[\"REQ\",\"find\",{\"kinds\":[" + Event.LOOKUP + "],\"#d\":[\"" + venom + "\"],\"limit\":10}]"));
  var timeout = new PauseTransition(javafx.util.Duration.seconds(8));
  timeout.setOnFinished(e -> {
   if (found.isDone()) return;
   stopSearching();
   status.set("Connected");
   found.completeExceptionally(new IllegalArgumentException(
     "Nobody found with that code. Check it, and make sure your friend has opened the updated Venom"));
  });
  timeout.play();
  return found;
 }

 private static void stopSearching() {
  wanted = null;
  sockets.values().forEach(socket -> write(socket, "[\"CLOSE\",\"find\"]"));
 }

 private static void found(String key) {
  var result = search;
  if (result == null || result.isDone()) return;
  stopSearching();
  try {
   addKey(key);
   result.complete(null);
  } catch (IllegalArgumentException e) { result.completeExceptionally(e); }
 }

 private static void addKey(String key) {
  if (key.equals(me)) throw new IllegalArgumentException("That's your own friend code");
  Friend old = find(key);
  if (old != null && old.state() == Friend.State.FRIEND) throw new IllegalArgumentException("You're already friends");
  if (old != null && old.state() == Friend.State.INCOMING) { accept(old); return; }
  change(old, key, Friend.State.OUTGOING, "request");
 }
 public static void accept(Friend f) { if (f.state() == Friend.State.INCOMING) change(f, f.key(), Friend.State.FRIEND, "accept"); }
 public static void remove(Friend f) { change(f, f.key(), Friend.State.REMOVED, "remove"); }
 public static void block(Friend f) { change(f, f.key(), Friend.State.BLOCKED, "remove"); }

 /** Only saves the change once a relay has been given the message. */
 private static void change(Friend old, String key, Friend.State state, String message) {
  if (sockets.isEmpty()) throw new IllegalArgumentException("Not connected yet. Try again in a moment");
  long time = Math.max(now(), old == null ? 0 : old.time() + 1);
  put(new Friend(key, old == null ? "" : old.name(), state, time));
  send(key, message, time);
  status.set("Sent");
 }

 private static void send(String to, String type, long time) {
  String name = myName();
  publish(Event.KIND, List.of(to), "{\"type\":\"" + type + "\",\"name\":\"" + name + "\"}", time);
 }

 /** Locks, signs and sends one message per person, off the JavaFX thread. */
 private static CompletableFuture<Void> publish(int kind, List<String> to, String text, long time) {
  byte[] key = secret;
  return CompletableFuture.supplyAsync(() -> {
   var sent = new ArrayList<CompletableFuture<?>>();
   for (String friend : to) {
    String content = Crypto.encrypt(text, conversation(key, friend));
    String message = "[\"EVENT\"," + Event.create(key, kind, friend, time, content).json() + "]";
    sockets.values().forEach(socket -> sent.add(write(socket, message)));
   }
   return CompletableFuture.allOf(sent.toArray(CompletableFuture[]::new));
  }, worker).thenCompose(all -> all);
 }
 private static byte[] conversation(byte[] key, String friend) {
  return conversations.computeIfAbsent(friend, f -> Crypto.conversationKey(key, Crypto.unhex(f)));
 }

 // A WebSocket allows one send at a time, so each one waits for the previous.
 private static synchronized CompletableFuture<?> write(WebSocket socket, String message) {
  var before = sending.getOrDefault(socket, CompletableFuture.completedFuture(null));
  var next = before.handle((a, b) -> null).thenCompose(x -> socket.sendText(message, true));
  sending.put(socket, next);
  return next;
 }

 private static void connect(String relay, int mine) {
  if (mine != account) return;
  HTTP.newWebSocketBuilder().connectTimeout(java.time.Duration.ofSeconds(10))
    .buildAsync(URI.create(relay), new WebSocket.Listener() {
   private final StringBuilder text = new StringBuilder();
   @Override public CompletionStage<?> onText(WebSocket socket, CharSequence part, boolean last) {
    if (text.length() + part.length() > 200_000) { socket.abort(); lost(relay, mine); return null; }
    text.append(part);
    if (last) { String message = text.toString(); text.setLength(0); worker.execute(() -> handle(message, mine)); }
    socket.request(1);
    return null;
   }
   @Override public CompletionStage<?> onClose(WebSocket socket, int status, String reason) { lost(relay, mine); return null; }
   @Override public void onError(WebSocket socket, Throwable error) { lost(relay, mine); }
  }).whenComplete((socket, error) -> {
   if (error != null) { lost(relay, mine); return; }
   if (mine != account) { socket.abort(); return; }
   boolean first = sockets.isEmpty();
   sockets.put(relay, socket);
   write(socket, "[\"REQ\",\"friends\",{\"kinds\":[" + Event.KIND + "," + Event.PRESENCE + "],\"#p\":[\"" + me + "\"],\"limit\":500}]");
   write(socket, "[\"EVENT\"," + Event.lookup(secret, now()) + "]"); // so friends can find us by code
   say("Connected");
   if (first) Platform.runLater(() -> { announced = "offline"; tick(); });
  });
 }

 private static void lost(String relay, int mine) {
  if (mine != account) return;
  sockets.remove(relay);
  if (sockets.isEmpty()) say("Offline, retrying...");
  worker.schedule(() -> connect(relay, mine), 15, TimeUnit.SECONDS);
 }

 private static void handle(String message, int mine) {
  try {
   var parts = Json.array(Json.parse(message));
   if (parts.size() >= 4 && "OK".equals(parts.get(0)) && Boolean.FALSE.equals(parts.get(2))) say("A relay refused the message: " + parts.get(3));
   if (parts.size() < 3 || !"EVENT".equals(parts.get(0)) || mine != account) return;
   if ("find".equals(parts.get(1))) {
    String code = wanted, key = code == null ? null : Event.lookupOwner(parts.get(2), code);
    if (key != null) Platform.runLater(() -> { if (mine == account && code.equals(wanted)) found(key); });
    return;
   }
   Event event = Event.verified(parts.get(2), me);
   if (event == null || event.from().equals(me) || event.time() > now() + 600) return;
   var data = Json.parse(Crypto.decrypt(event.content(), conversation(secret, event.from())));
   String type = Json.string(Json.get(data, "type"), ""), name = Json.string(Json.get(data, "name"), "");
   Platform.runLater(() -> {
    if (mine != account || !seen.add(event.id())) return; // every relay delivers its own copy
    if (seen.size() > 500) seen.remove(seen.iterator().next());
    if (event.kind() == Event.PRESENCE) {
     if (type.equals("presence")) heardFrom(event, data);
     else skinMessage(event, type, data);
     return;
    }
    var result = FriendBook.receive(find(event.from()), event.from(), type, name, event.time());
    if (result == null) return;
    put(result.friend());
    // A new friend should see us right away.
    if (result.friend().state() == Friend.State.FRIEND && !myState().equals("offline")) announce(myState(), true, List.of(event.from()));
    if (result.reply() != null) send(event.from(), result.reply(), Math.max(now(), event.time() + 1));
   });
  } catch (Exception e) {
   // Anyone can send anything to a relay, so junk is ignored.
  }
 }

 private static Friend find(String key) { return friends.stream().filter(f -> f.key().equals(key)).findFirst().orElse(null); }
 private static void put(Friend friend) {
  Friend old = find(friend.key());
  if (old == null) friends.add(friend);
  else friends.set(friends.indexOf(old), friend); // keeps its place in the list
  account().put(friend.key(), friend.state() + "|" + friend.time() + "|" + friend.name());
 }
 // Each account has its own list, so restoring a different phrase doesn't mix them.
 private static Preferences account() { return store.node(me.substring(0, 32)); }
 private static void load() {
  friends.clear();
  try {
   for (String key : account().keys()) {
    String[] v = account().get(key, "").split("\\|", -1);
    friends.add(new Friend(key, v[2], Friend.State.valueOf(v[0]), Long.parseLong(v[1])));
   }
  } catch (BackingStoreException | RuntimeException e) { status.set("Couldn't read the saved friend list"); }
 }
 private static long now() { return System.currentTimeMillis() / 1000; }
 private static void say(String text) { Platform.runLater(() -> status.set(text)); }
}
