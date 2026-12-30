package me.redlez.venom.integration;

import me.redlez.venom.game.GameService;
import java.io.*;
import java.net.URI;
import java.net.http.*;
import java.nio.file.*;
import java.security.*;
import java.util.HexFormat;
import java.util.zip.*;
import javafx.application.Platform;

/**
 * Downloads a new release, unpacks it next to the installed app, then hands over to a small
 * PowerShell script that swaps the files once the launcher has closed and starts it again.
 */
public final class SelfUpdater {
 private static final Object LOCK = new Object();
 /** The release zip: where it is and what it must look like. sha256 is empty if GitHub didn't give one. */
 record Package(String url, long size, String sha256) {}

 static boolean mac() { return System.getProperty("os.name", "").startsWith("Mac"); }

 /** Where an update is unpacked. On a Mac that is beside Venom.app, never inside it. */
 private static Path workFolder(Path dir) {
  if (setup(dir)) return Path.of(System.getProperty("java.io.tmpdir"), "venom-update"); // Program Files is read-only for us
  return mac() ? dir.resolveSibling(".venom-update") : dir.resolve(".update");
 }

 /** True when the Windows installer put us here; it leaves its uninstaller beside the app. */
 static boolean setup(Path dir) { return Files.isRegularFile(dir.resolve("unins000.exe")); }

 /** The installed app's folder, or null when running from an IDE or anywhere we can't replace it. */
 static Path installFolder() {
  String exe = System.getProperty("jpackage.app-path"); // set by the packaged Venom.exe
  if (exe == null || !mac() && !System.getProperty("os.name", "").startsWith("Windows")) return null;
  // Venom.app/Contents/MacOS/Venom on a Mac, Venom/Venom.exe on Windows.
  Path dir = mac() ? Path.of(exe).getParent().getParent().getParent() : Path.of(exe).getParent();
  if (!mac() && setup(dir)) return dir; // updated by running the new installer
  try {
   Files.delete(Files.createTempFile(mac() ? dir.getParent() : dir, "write-test", null));
   return dir;
  } catch (IOException e) {
   return null; // for example inside Program Files
  }
 }

 /** Runs in the background. The progress shows in the bar at the bottom of the window. */
 static void install(Package update, Path dir) {
  GameService.busy.set(true); GameService.progress.set(0); GameService.status.set("Downloading update...");
  Thread t = new Thread(() -> {
   Path work = workFolder(dir);
   try {
    synchronized (LOCK) { delete(work); }  // wait for the startup clean-up, if it is still going
    Files.createDirectories(work);
    Path zip = work.resolve("update.zip");
    download(update, zip);
    if (setup(dir)) {
     Path installer = Files.move(zip, work.resolve("Venom-setup.exe"));
     status("Starting the installer...");
     // Windows asks for permission; the installer replaces the app and starts it again.
     new ProcessBuilder(installer.toString(), "/SILENT", "/CLOSEAPPLICATIONS").start();
     Platform.runLater(() -> { Platform.exit(); System.exit(0); });
     return;
    }
    status("Unpacking update...");
    Path fresh = unzip(zip, work.resolve("new"));
    Files.delete(zip);
    status("Restarting...");
    startSwap(dir, fresh, work);
    Platform.runLater(() -> { Platform.exit(); System.exit(0); });
   } catch (Exception e) {
    try { delete(work); } catch (IOException ignored) {}
    Platform.runLater(() -> { GameService.busy.set(false); GameService.status.set("Update failed: " + e.getMessage()); });
   }
  }, "venom-self-update");
  t.setDaemon(true); t.start();
 }

 static void download(Package update, Path to) throws Exception {
  var client = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).connectTimeout(java.time.Duration.ofSeconds(20)).build();
  var request = HttpRequest.newBuilder(URI.create(update.url())).header("User-Agent", "VenomLauncher").build();
  var response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
  var hash = MessageDigest.getInstance("SHA-256");
  long copied = 0, shown = 0;
  try (InputStream in = response.body(); OutputStream out = Files.newOutputStream(to)) {
   if (response.statusCode() != 200) throw new IOException("GitHub answered " + response.statusCode());
   byte[] buffer = new byte[64 * 1024];
   for (int n; (n = in.read(buffer)) != -1; ) {
    out.write(buffer, 0, n); hash.update(buffer, 0, n); copied += n;
    if (copied - shown < 512 * 1024 && copied != update.size()) continue;
    shown = copied;
    long done = copied;
    Platform.runLater(() -> {
     GameService.progress.set(Math.min(1, (double) done / update.size()));
     GameService.status.set("Downloading update: " + done / 1_000_000 + " of " + update.size() / 1_000_000 + " MB");
    });
   }
  }
  if (copied != update.size()) throw new IOException("the download was cut off");
  if (!update.sha256().isEmpty() && !update.sha256().equalsIgnoreCase(HexFormat.of().formatHex(hash.digest())))
   throw new IOException("the download is damaged (checksum mismatch)");
 }

 /** Unpacks the zip and returns its Venom folder, after making sure it really holds the app. */
 static Path unzip(Path zip, Path into) throws IOException {
  if (mac()) return unzipMac(zip, into);
  Path root = Files.createDirectories(into).toAbsolutePath().normalize();
  try (var in = new ZipInputStream(Files.newInputStream(zip))) {
   for (ZipEntry e; (e = in.getNextEntry()) != null; ) {
    String name = e.getName().replace('\\', '/');
    Path target = root.resolve(name).normalize();
    if (!target.startsWith(root)) throw new IOException("unsafe path in the update: " + name);
    if (name.endsWith("/")) Files.createDirectories(target);
    else {
     Files.createDirectories(target.getParent());
     Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
    }
   }
  }
  Path app = root.resolve("Venom");
  if (!Files.isRegularFile(app.resolve("Venom.exe")) || !Files.isDirectory(app.resolve("app")) || !Files.isDirectory(app.resolve("runtime")))
   throw new IOException("the download doesn't contain the launcher");
  return app;
 }

 /** ditto keeps the links and run permissions that Java's zip reader would lose. */
 private static Path unzipMac(Path zip, Path into) throws IOException {
  Files.createDirectories(into);
  var process = new ProcessBuilder("/usr/bin/ditto", "-x", "-k", zip.toString(), into.toString())
    .redirectOutput(ProcessBuilder.Redirect.DISCARD).redirectError(ProcessBuilder.Redirect.DISCARD).start();
  try { if (process.waitFor() != 0) throw new IOException("couldn't unpack the update"); }
  catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new IOException(e); }
  Path app = into.resolve("Venom.app");
  if (!Files.isExecutable(app.resolve("Contents/MacOS/Venom"))) throw new IOException("the download doesn't contain the launcher");
  return app;
 }

 private static void startSwap(Path dir, Path fresh, Path work) throws IOException {
  if (mac()) {
   Path script = work.resolve("apply-update.sh");
   try (var in = SelfUpdater.class.getResourceAsStream("/me/redlez/venom/update/apply-update.sh")) {
       assert in != null;
       Files.copy(in, script);
   }
   new ProcessBuilder("/bin/sh", script.toString(), Long.toString(ProcessHandle.current().pid()), dir.toString(), fresh.toString())
     .directory(new File(System.getProperty("java.io.tmpdir")))
     .redirectOutput(ProcessBuilder.Redirect.DISCARD).redirectError(ProcessBuilder.Redirect.DISCARD)
     .start();
   return;
  }
  Path script = work.resolve("apply-update.ps1");
  try (var in = SelfUpdater.class.getResourceAsStream("/me/redlez/venom/update/apply-update.ps1")) {
      assert in != null;
      Files.copy(in, script);
  }
  new ProcessBuilder("powershell.exe", "-NoProfile", "-ExecutionPolicy", "Bypass", "-WindowStyle", "Hidden",
    "-File", script.toString(), "-ProcessId", Long.toString(ProcessHandle.current().pid()),
    "-Install", dir.toString(), "-New", fresh.toString())
    // Its working folder must not be inside the files it is about to move.
    .directory(new File(System.getProperty("java.io.tmpdir")))
    .redirectOutput(ProcessBuilder.Redirect.DISCARD).redirectError(ProcessBuilder.Redirect.DISCARD)
    .start();
 }

 /** Removes what a finished update left behind. */
 static void cleanUp() {
  Path dir = installFolder();
  if (dir == null) return;
  Thread t = new Thread(() -> {
   try { synchronized (LOCK) { delete(workFolder(dir)); } }
   catch (IOException ignored) {} // something still open: the next start tries again
  }, "venom-update-cleanup");
  t.setDaemon(true); t.start();
 }

 private static void delete(Path folder) throws IOException {
  if (!Files.exists(folder)) return;
  try (var walk = Files.walk(folder)) {
   for (Path p : walk.sorted(java.util.Comparator.reverseOrder()).toList()) Files.delete(p);
  }
 }

 private static void status(String text) { Platform.runLater(() -> { GameService.progress.set(-1); GameService.status.set(text); }); }
}
