package me.redlez.venom.integration;

import java.io.*;
import java.net.*;
import java.nio.*;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.UUID;
import java.util.concurrent.*;

/** Shows what the player is doing on their Discord profile, through the Discord app running on this PC. */
public final class DiscordPresence {
 // Application ID from the Discord developer portal (the same number as the OAuth2 Client ID). Not a secret.
 private static final String CLIENT_ID = "1585844642010890254";

 private record Activity(String details, String state, long since) {}
 private static final long opened = System.currentTimeMillis() / 1000;
 private static volatile Activity menus = new Activity("In the launcher", "", opened), game;
 private static ScheduledExecutorService worker;
 private static Pipe pipe; // only touched by the worker thread

 public static boolean configured() { return !clientId().isEmpty(); }

 public static void browsing(String state) { menus = new Activity("In the launcher", state, opened); refresh(); }
 public static void playing(String details, String state) { game = new Activity(details, state, System.currentTimeMillis() / 1000); refresh(); }
 public static void stopped() { if (game != null) { game = null; refresh(); } }

 /** Sends the current status soon, or clears it if the setting was turned off. */
 public static synchronized void refresh() {
  if (!configured()) return;
  if (worker == null) {
   worker = Executors.newSingleThreadScheduledExecutor(r -> { Thread t = new Thread(r, "venom-discord"); t.setDaemon(true); return t; });
   // Repeats so the status comes back if Discord is opened or restarted later.
   worker.scheduleWithFixedDelay(DiscordPresence::send, 15, 15, TimeUnit.SECONDS);
  }
  worker.execute(DiscordPresence::send);
 }

 private static String clientId() {
  String override = System.getenv("VENOM_DISCORD_CLIENT_ID");
  return override == null || override.isBlank() ? CLIENT_ID : override.trim();
 }

 private static boolean enabled() {
  return java.util.prefs.Preferences.userRoot().node("me/redlez/venom").getBoolean("discord", false);
 }

 private static void send() {
  try {
   if (!enabled()) {
    // Closing the connection also clears the status.
    close();
    return;
   }
   if (pipe == null) {
    pipe = open();
    if (pipe == null) return; // Discord isn't running
    String reply = exchange(0, "{\"v\":1,\"client_id\":" + quote(clientId()) + "}");
    if (!reply.contains("READY")) throw new IOException("Discord refused the connection: " + reply);
   }
   exchange(1, activityJson(game != null ? game : menus));
  } catch (Exception e) {
   System.err.println("Discord status: " + e.getMessage());
   close(); // try again on the next round
  }
 }

 private static String activityJson(Activity a) {
  return "{\"cmd\":\"SET_ACTIVITY\",\"nonce\":" + quote(UUID.randomUUID().toString())
    + ",\"args\":{\"pid\":" + ProcessHandle.current().pid() + ",\"activity\":{\"details\":" + quote(a.details())
    + (a.state().length() < 2 ? "" : ",\"state\":" + quote(a.state()))
    + ",\"timestamps\":{\"start\":" + a.since() + "}"
    + ",\"assets\":{\"large_image\":\"venom\",\"large_text\":\"Venom Launcher\"}}}}";
 }

 /** Discord accepts at most 128 characters per line. */
 private static String quote(String text) {
  var out = new StringBuilder("\"");
  for (char c : text.substring(0, Math.min(128, text.length())).toCharArray()) {
   if (c == '"' || c == '\\') out.append('\\').append(c);
   else if (c < 0x20) out.append(' ');
   else out.append(c);
  }
  return out.append('"').toString();
 }

 /** One message out, one reply back. Each is opcode, length (both little-endian) and JSON. */
 private static String exchange(int opcode, String json) throws IOException {
  byte[] body = json.getBytes(StandardCharsets.UTF_8);
  pipe.write(ByteBuffer.allocate(8 + body.length).order(ByteOrder.LITTLE_ENDIAN).putInt(opcode).putInt(body.length).put(body).array());
  var head = ByteBuffer.wrap(pipe.read(8)).order(ByteOrder.LITTLE_ENDIAN);
  int code = head.getInt(), length = head.getInt();
  if (length < 0 || length > 1 << 20) throw new IOException("Bad reply from Discord");
  String reply = new String(pipe.read(length), StandardCharsets.UTF_8);
  if (code == 2) throw new IOException("Discord closed the connection: " + reply);
  return reply;
 }

 private static void close() {
  if (pipe == null) return;
  try { pipe.close(); } catch (IOException ignored) {}
  pipe = null;
 }

 private interface Pipe extends Closeable {
  void write(byte[] data) throws IOException;
  byte[] read(int length) throws IOException;
 }

 /** A named pipe on Windows, a Unix socket elsewhere. Discord uses the first free number from 0 to 9. */
 private static Pipe open() {
  boolean windows = System.getProperty("os.name", "").startsWith("Windows");
  String folder = System.getenv("XDG_RUNTIME_DIR");
  if (folder == null) folder = System.getenv().getOrDefault("TMPDIR", "/tmp");
  for (int i = 0; i < 10; i++) {
   try {
    if (windows) {
     var file = new RandomAccessFile("\\\\.\\pipe\\discord-ipc-" + i, "rw");
     return new Pipe() {
      public void write(byte[] data) throws IOException { file.write(data); }
      public byte[] read(int n) throws IOException { byte[] b = new byte[n]; file.readFully(b); return b; }
      public void close() throws IOException { file.close(); }
     };
    }
    var socket = SocketChannel.open(UnixDomainSocketAddress.of(Path.of(folder, "discord-ipc-" + i)));
    return new Pipe() {
     public void write(byte[] data) throws IOException { var b = ByteBuffer.wrap(data); while (b.hasRemaining()) socket.write(b); }
     public byte[] read(int n) throws IOException {
      var b = ByteBuffer.allocate(n);
      while (b.hasRemaining()) if (socket.read(b) < 0) throw new EOFException("Discord disconnected");
      return b.array();
     }
     public void close() throws IOException { socket.close(); }
    };
   } catch (IOException e) {
    // Nothing on this number, try the next.
   }
  }
  return null;
 }
}
