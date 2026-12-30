package me.redlez.venom.integration;

import me.redlez.venom.game.GameService;
import me.redlez.venom.pack.ModpackService;

import javafx.application.Platform;
import javafx.beans.property.*;
import me.redlez.dragonruntime.internal.Json;
import java.util.concurrent.*;

public final class UpdateChecker {
 static final String REPO = "Redlez/Venom"; // TODO: your public GitHub repo
 public static final String VERSION = "1.0.1";   // raise this with every release
 public static final StringProperty latest = new SimpleStringProperty("");
 private static volatile String page = "";
 private static volatile SelfUpdater.Package download;

 public static void start() {
  SelfUpdater.cleanUp();
  var timer = Executors.newSingleThreadScheduledExecutor(r -> { Thread t = new Thread(r, "venom-updates"); t.setDaemon(true); return t; });
  timer.scheduleWithFixedDelay(UpdateChecker::check, 6, 6, TimeUnit.HOURS);
 }

 /** Returns a short line saying what was found, for the splash screen. */
 public static String check() {
  try {
   Object release = Json.parse(ModpackService.http.getText("https://api.github.com/repos/" + REPO + "/releases/latest"));
   String tag = Json.string(Json.get(release, "tag_name"), "").replaceFirst("^[vV]", "");
   String url = Json.string(Json.get(release, "html_url"), "");
   if (!newer(tag) || !url.startsWith("https://github.com/")) return "You're up to date (" + VERSION + ")";
   page = url;
   download = findDownload(release);
   Platform.runLater(() -> latest.set(tag));
   return "Version " + tag + " is available";
  } catch (Exception e) {
   // Offline, rate limited or no release yet: try again next time.
   return "Couldn't check for updates, skipping";
  }
 }

 private static SelfUpdater.Package findDownload(Object release) {
  for (Object asset : Json.array(Json.get(release, "assets"))) {
   String name = Json.string(Json.get(asset, "name"), ""), url = Json.string(Json.get(asset, "browser_download_url"), "");
   long size = Json.longValue(Json.get(asset, "size"), 0);
   // Only ever install a file from this project's own releases.
   if (name.endsWith(suffix()) && size > 0 && url.toLowerCase().startsWith("https://github.com/" + REPO.toLowerCase() + "/releases/download/"))
    return new SelfUpdater.Package(url, size, Json.string(Json.get(asset, "digest"), "").replaceFirst("^sha256:", ""));
  }
  return null;
 }

 private static String suffix() {
  if (!SelfUpdater.mac()) {
   var dir = SelfUpdater.installFolder();
   return dir != null && SelfUpdater.setup(dir) ? "-setup.exe" : "-windows.zip";
  }
  return System.getProperty("os.arch", "").equals("aarch64") ? "-mac-arm64.zip" : "-mac-intel.zip";
 }

 /** Installs the update in place. Where that isn't possible, opens the download page instead. */
 public static void update() {
  var dir = SelfUpdater.installFolder();
  if (dir == null || download == null) openPage();
  else SelfUpdater.install(download, dir);
 }

 private static boolean newer(String a) {
  if (!a.matches("\\d{1,6}(\\.\\d{1,6})*")) return false;
  String[] x = a.split("\\."), y = UpdateChecker.VERSION.split("\\.");
  for (int i = 0; i < Math.max(x.length, y.length); i++) {
   int m = i < x.length ? Integer.parseInt(x[i]) : 0, n = i < y.length ? Integer.parseInt(y[i]) : 0;
   if (m != n) return m > n;
  }
  return false;
 }

 private static void openPage() {
  try {
   if (SelfUpdater.mac()) new ProcessBuilder("/usr/bin/open", page).start();
   else if (System.getProperty("os.name", "").startsWith("Linux")) new ProcessBuilder("xdg-open", page).start();
   else new ProcessBuilder("rundll32", "url.dll,FileProtocolHandler", page).start();
  }
  catch (java.io.IOException e) { GameService.status.set("Couldn't open the browser: " + e.getMessage()); }
 }
}
