package me.redlez.venom.game;

import me.redlez.dragonruntime.internal.HttpFiles;
import me.redlez.dragonruntime.internal.Json;
import me.redlez.venom.pack.ModpackService;

import java.io.IOException;
import java.io.InputStream;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.ZipFile;

/** Puts the Venom Connect mod, and the two mods it needs, into a game folder for one session. */
public final class VenomConnect {
 /** The only combination the mod is built for. */
 public static final String LOADER = "Fabric", MC = "1.21.1";
 private static final String PREFIX = "venom-connect-"; // files we own, and may delete

 public static boolean supports(String mc, String loader) { return MC.equals(mc) && LOADER.equals(loader); }
 public static boolean enabled() { return GameService.prefs.getBoolean("venomConnect", false); }
 public static void enabled(boolean on) { GameService.prefs.putBoolean("venomConnect", on); }

 static void remove(Path instance) {
  Path mods = instance.resolve("mods");
  if (!Files.isDirectory(mods)) return;
  try (var files = Files.newDirectoryStream(mods, PREFIX + "*.jar")) {
   for (Path file : files) Files.deleteIfExists(file);
  } catch (IOException e) { System.err.println("Venom Connect: " + e); } // in use; removed next time
 }

 static void install(Path instance) throws Exception {
  Path mods = instance.resolve("mods");
  Files.createDirectories(mods);
  Set<String> present = ids(mods);
  if (!present.contains("venomlan")) {
   try (InputStream jar = bundled()) {
    Files.copy(jar, mods.resolve(PREFIX + "mod.jar"), StandardCopyOption.REPLACE_EXISTING);
   }
  }
  if (!present.contains("fabric-api")) fetch("fabric-api", mods);
  if (!present.contains("e4mc") && !present.contains("e4mc_minecraft")) fetch("e4mc", mods);
 }

 /** The jar packed into the launcher, or the one built in mod/ when running from the source folder. */
 private static InputStream bundled() throws IOException {
  InputStream inside = VenomConnect.class.getResourceAsStream("/me/redlez/venom/mods/venom-connect.jar");
  if (inside != null) return inside;
  Path built = Path.of("mod", "build", "libs", "venom-lan-1.0.0.jar");
  if (Files.isRegularFile(built)) return Files.newInputStream(built);
  throw new IOException("Venom Connect isn't built yet. Run gradlew build in the mod folder");
 }

 /** Downloads the newest matching version from Modrinth. */
 private static void fetch(String project, Path mods) throws Exception {
  Object versions = ModpackService.get("project/" + project + "/version?loaders=" + ModpackService.enc("[\"fabric\"]")
    + "&game_versions=" + ModpackService.enc("[\"" + MC + "\"]"));
  Object file = Json.array(Json.get(Json.array(versions).get(0), "files")).get(0);
  var http = new HttpFiles(HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).build(), GameService.LISTENER);
  http.download(Json.string(Json.get(file, "url"), ""), mods.resolve(PREFIX + project + ".jar"),
    Json.string(Json.get(Json.get(file, "hashes"), "sha1"), null), 0, project);
 }

 /** Mod ids already in the folder, so we never add a second copy. */
 private static Set<String> ids(Path mods) throws IOException {
  var found = new HashSet<String>();
  try (var files = Files.newDirectoryStream(mods, "*.jar")) {
   for (Path file : files) {
    try (var zip = new ZipFile(file.toFile())) {
     var entry = zip.getEntry("fabric.mod.json");
     if (entry == null) continue;
     Object info = Json.parse(new String(zip.getInputStream(entry).readAllBytes(), StandardCharsets.UTF_8));
     found.add(Json.string(Json.get(info, "id"), ""));
    } catch (IOException | RuntimeException e) { /* not a readable mod */ }
   }
  }
  return found;
 }
}
