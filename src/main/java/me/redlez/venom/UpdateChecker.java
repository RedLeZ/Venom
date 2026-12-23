package me.redlez.venom;

import javafx.application.Platform;
import javafx.beans.property.*;
import me.redlez.dragonruntime.internal.Json;
import java.util.concurrent.*;

final class UpdateChecker {
 static final String REPO = "Redlez/Venom"; // TODO: your public GitHub repo
 static final String VERSION = "1.0.1";   // raise this with every release
 static final StringProperty latest = new SimpleStringProperty("");
 private static volatile String page = "";

 static void start() {
  var timer = Executors.newSingleThreadScheduledExecutor(r -> { Thread t = new Thread(r, "venom-updates"); t.setDaemon(true); return t; });
  timer.scheduleWithFixedDelay(UpdateChecker::check, 6, 6, TimeUnit.HOURS);
 }

 /** Returns a short line saying what was found, for the splash screen. */
 static String check() {
  try {
   Object release = Json.parse(ModpackService.http.getText("https://api.github.com/repos/" + REPO + "/releases/latest"));
   String tag = Json.string(Json.get(release, "tag_name"), "").replaceFirst("^[vV]", "");
   String url = Json.string(Json.get(release, "html_url"), "");
   if (!newer(tag, VERSION) || !url.startsWith("https://github.com/")) return "You're up to date (" + VERSION + ")";
   page = url;
   Platform.runLater(() -> latest.set(tag));
   return "Version " + tag + " is available";
  } catch (Exception e) {
   // Offline, rate limited or no release yet: try again next time.
   return "Couldn't check for updates, skipping";
  }
 }

 private static boolean newer(String a, String b) {
  if (!a.matches("\\d{1,6}(\\.\\d{1,6})*")) return false;
  String[] x = a.split("\\."), y = b.split("\\.");
  for (int i = 0; i < Math.max(x.length, y.length); i++) {
   int m = i < x.length ? Integer.parseInt(x[i]) : 0, n = i < y.length ? Integer.parseInt(y[i]) : 0;
   if (m != n) return m > n;
  }
  return false;
 }

 static void openPage() {
  try { new ProcessBuilder("rundll32", "url.dll,FileProtocolHandler", page).start(); }
  catch (java.io.IOException e) { GameService.status.set("Couldn't open the browser: " + e.getMessage()); }
 }
}
