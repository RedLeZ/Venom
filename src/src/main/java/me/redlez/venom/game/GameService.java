package me.redlez.venom.game;

import me.redlez.venom.integration.DiscordPresence;
import me.redlez.venom.friends.LanLink;
import me.redlez.venom.ui.JavaPrompt;
import me.redlez.venom.pack.ModpackService;

import javafx.application.Platform;
import javafx.beans.property.*;
import me.redlez.dragonruntime.*;
import me.redlez.dragonruntime.model.*;
import java.nio.file.*;
import java.util.prefs.Preferences;

public final class GameService {
 public static String username;
 public static final StringProperty status = new SimpleStringProperty(""), log = new SimpleStringProperty("");
 public static final BooleanProperty busy = new SimpleBooleanProperty();
 public static final DoubleProperty progress = new SimpleDoubleProperty(-1);
 private static final java.util.concurrent.atomic.AtomicInteger done = new java.util.concurrent.atomic.AtomicInteger();
 private static volatile int total;
 public static final Preferences prefs = Preferences.userRoot().node("me/redlez/venom");
 private static volatile long lastProgress;

 public static Path gameDir() {
  String dir = prefs.get("gameDir", "");
  return dir.isBlank() ? MinecraftRuntime.defaultGameDirectory().resolveSibling(".venom") : Path.of(dir);
 }

 // TODO: ask your website whether this player signed in with a Minecraft account that owns the game.
 private static boolean verified() { return "1".equals(System.getenv("VENOM_DEV_OFFLINE")); }

 static { me.redlez.dragonruntime.internal.HttpFiles.localCopy = Library::localCopy; }

 public static final RuntimeListener LISTENER = new RuntimeListener() {
  @Override public void onLog(String m) {
   append(m);
   var files = java.util.regex.Pattern.compile(": (\\d+) files").matcher(m);
   if (files.find()) { done.set(0); total = Integer.parseInt(files.group(1)); }
   if (m.startsWith("Checking ")) Platform.runLater(() -> { progress.set(-1); status.set(m + "..."); });
   else if (m.startsWith("Installing ") && files.reset().find())
    Platform.runLater(() -> status.set(total == 0 ? "All game files are already there" : "Getting " + total + " missing files"));
  }
  @Override public void onTaskCompleted(String task) {
   int n = done.incrementAndGet(), all = total;
   if (all > 0 && (n % 25 == 0 || n >= all)) Platform.runLater(() -> progress.set(Math.min(1, (double) n / all)));
  }
  @Override public void onGameOutput(String line) { append(line); }
  @Override public void onProgress(String task, long done, long total) {
   long now = System.currentTimeMillis();
   boolean java = task.startsWith("Java ");
   if (now - lastProgress < 100 && !(java && done >= total)) return;
   lastProgress = now;
   if (java) JavaPrompt.progress(done, total);
   Platform.runLater(() -> status.set("Downloading " + task));
  }
 };

 private static final StringBuilder pending = new StringBuilder();
 private static void append(String line) {
  synchronized (pending) {
   boolean schedule = pending.length() == 0;
   pending.append(line).append('\n');
   if (schedule) Platform.runLater(() -> {
    String text;
    synchronized (pending) { text = log.get() + pending; pending.setLength(0); }
    log.set(text.substring(Math.max(0, text.length() - 20000)));
   });
  }
 }

 public static void play(String version, String loader, Runnable started) {
  play(version, loader, loader.equals("Forge") ? "recommended" : null, instanceFor(version), started);
 }

 /** Keeps the last three things played, newest first. */
 private static void remember(String version, String loader, String loaderVersion, Path instance) {
  String entry = String.join("\t", version, loader, loaderVersion == null ? "" : loaderVersion, instance.toString());
  var list = new java.util.ArrayList<>(prefs.get("recent", "").lines().toList());
  list.remove(entry); list.add(0, entry);
  prefs.put("recent", String.join("\n", list.subList(0, Math.min(3, list.size()))));
 }

 private static Path instanceFor(String version) {
  if (version == null || !prefs.getBoolean("separate", false)) return gameDir();
  String[] p = version.split("\\.");
  return gameDir().resolve("home").resolve(p.length > 1 ? p[0] + "." + p[1] : version);
 }

 public static void play(String version, String loader, String loaderVersion, Path instance, Runnable started) {
  if (version == null) { status.set("Pick a version first."); return; }
  if (loader.equals("NeoForge")) { status.set("NeoForge isn't supported yet."); return; }
  if (!verified()) { status.set("This account isn't verified yet, so it can't play."); return; }
  Path dir = gameDir();
  String name = username, java = prefs.get("java", ""), args = prefs.get("jvm", "").trim();
  int ram = Memory.chosen(), width = prefs.getInt("width", 0), height = prefs.getInt("height", 0);
  total = 0; progress.set(-1); me.redlez.dragonruntime.internal.JavaRuntime.consent = JavaPrompt::ask;
  me.redlez.dragonruntime.internal.JavaRuntime.outcome = JavaPrompt::finished;
  busy.set(true); status.set("Preparing Minecraft " + version);
  Thread worker = new Thread(() -> {
   try (MinecraftRuntime runtime = MinecraftRuntime.builder().gameDirectory(dir).listener(LISTENER).build()) {
    String id = version;
    if (loader.equals("Forge")) {
     Files.createDirectories(dir);
     Path profiles = dir.resolve("launcher_profiles.json");
     if (!Files.exists(profiles)) Files.writeString(profiles, "{\"profiles\":{}}");
     id = runtime.install(InstallRequest.builder(version).loader(InstallRequest.Loader.FORGE)
       .loaderVersion(loaderVersion).build()).installedVersionId();
    } else {
     runtime.install(InstallRequest.vanilla(version));
     if (!loader.equals("Vanilla")) id = FabricInstaller.install(loader.equals("Quilt"), version, loaderVersion, dir, LISTENER);
    }
    var request = LaunchRequest.builder(id, MinecraftSession.offline(name)).memory(512, ram).gameDirectory(instance);
    if (!java.isBlank()) request.javaExecutable(Path.of(java));
    if (prefs.getBoolean("fullscreen", false)) request.addGameArgument("--fullscreen");
    if (width > 0 && height > 0) request.resolution(width, height);
    if (!args.isEmpty()) for (String a : args.split("\\s+")) request.addJvmArgument(a);
    VenomConnect.remove(instance); // left over from a crash
    if (VenomConnect.enabled() && VenomConnect.supports(version, loader)) {
     Platform.runLater(() -> status.set("Adding Venom Connect..."));
     VenomConnect.install(instance);
    }
    LanLink.gameStarting(instance);
    GameProcess game = runtime.launch(request.build());
    remember(version, loader, loaderVersion, instance);
    long began = System.currentTimeMillis();
    prefs.putInt("launches", prefs.getInt("launches", 0) + 1);
    Platform.runLater(() -> { progress.set(1); status.set("Minecraft is running"); started.run(); });
    var pack = ModpackService.installed(instance.getFileName().toString());
    DiscordPresence.playing("Playing Minecraft " + version, pack == null ? loader : pack.getProperty("name", loader));
    int code = game.waitFor();
    VenomConnect.remove(instance);
    prefs.putLong("playSeconds", prefs.getLong("playSeconds", 0) + (System.currentTimeMillis() - began) / 1000);
    Platform.runLater(() -> status.set(code == 0 ? "Minecraft closed" : "Minecraft crashed (code " + code + "). See the log in Settings."));
   } catch (Exception e) {
    append(e.toString());
    Platform.runLater(() -> status.set("Couldn't start: " + e.getMessage()));
   } finally {
    DiscordPresence.stopped();
    LanLink.gameStopped();
    Platform.runLater(() -> busy.set(false));
   }
  }, "venom-game");
  worker.setDaemon(true);
  worker.start();
 }
}
