package me.redlez.venom.game;

import me.redlez.venom.pack.ModpackService;

import me.redlez.dragonruntime.MinecraftRuntime;
import me.redlez.dragonruntime.internal.HttpFiles;
import me.redlez.dragonruntime.internal.Json;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.ZipFile;

/** What is already on this PC: installed versions, packs, and files that don't need downloading again. */
public final class Library {
 /** One row of the version menu. Packs have their own folder; plain versions have a null instance. */
 public record Choice(String label, String kind, String mc, String loader, String loaderVersion, Path instance) {
  public String key() { return instance == null ? mc : instance.getFileName().toString(); }
 }

 public static List<Choice> versions(List<String> ids, String loader) {
  Set<String> profiles = new HashSet<>();
  for (Path dir : folders(GameService.gameDir().resolve("versions"))) {
   String id = dir.getFileName().toString();
   if (Files.isRegularFile(dir.resolve(id + ".json"))) profiles.add(id);
  }
  return ids.stream().map(id -> installed(profiles, id, loader)
    ? new Choice(id + "  (installed)", "installed", id, null, null, null)
    : new Choice(id, "", id, null, null, null)).toList();
 }

 private static boolean installed(Set<String> profiles, String mc, String loader) {
  Path base = GameService.gameDir().resolve("versions").resolve(mc);
  if (!profiles.contains(mc) || !Files.isRegularFile(base.resolve(mc + ".jar")) || Files.exists(base.resolve(".incomplete"))) return false;
  return switch (loader) {
   case "Vanilla" -> true;
   case "Fabric" -> profiles.stream().anyMatch(p -> p.startsWith("fabric-loader-") && p.endsWith("-" + mc));
   case "Quilt" -> profiles.stream().anyMatch(p -> p.startsWith("quilt-loader-") && p.endsWith("-" + mc));
   case "Forge" -> profiles.stream().anyMatch(p -> p.startsWith(mc + "-forge-"));
   default -> false;
  };
 }

 /** Custom packs from the pack maker and installed modpacks, custom ones first. */
 public static List<Choice> packs() {
  var out = new ArrayList<Choice>();
  for (Path dir : folders(GameService.gameDir().resolve("instances"))) {
   String folder = dir.getFileName().toString();
   boolean custom = folder.startsWith("custom-");
   Properties info = ModpackService.installed(folder);
   if (info == null && custom) info = fromRecent(dir);
   if (info == null || info.getProperty("mc", "").isBlank()) continue;
   String mc = info.getProperty("mc"), loader = info.getProperty("loader", "Vanilla");
   String name = info.getProperty("name", custom ? folder.substring(7) : packName(dir));
   out.add(new Choice(name + "  (" + (custom ? "custom" : "modpack") + ", " + loader + " " + mc + ")", custom ? "custom" : "modpack",
     mc, loader, info.getProperty("loaderVersion"), dir));
  }
  out.sort(Comparator.comparing(Choice::kind).thenComparing(Choice::label, String.CASE_INSENSITIVE_ORDER));
  return out;
 }

 /** Custom packs built before they saved their own details can be recognised if played recently. */
 private static Properties fromRecent(Path dir) {
  for (String line : GameService.prefs.get("recent", "").lines().toList()) {
   String[] p = line.split("\t");
   if (p.length < 4 || !p[3].equals(dir.toString())) continue;
   var info = new Properties();
   info.setProperty("mc", p[0]); info.setProperty("loader", p[1]);
   if (!p[2].isEmpty()) info.setProperty("loaderVersion", p[2]);
   return info;
  }
  return null;
 }

 private static String packName(Path dir) {
  try (var zip = new ZipFile(dir.resolve("pack.mrpack").toFile())) {
   Object index = Json.parse(new String(zip.getInputStream(zip.getEntry("modrinth.index.json")).readAllBytes(), StandardCharsets.UTF_8));
   return Json.string(Json.get(index, "name"), "Modpack");
  } catch (Exception e) { return "Modpack"; }
 }

 /**
  * Finds a file we were about to download: in the official .minecraft folder, or, for mods,
  * in another pack. A file with a known SHA-1 must match it exactly.
  */
 static Path localCopy(Path destination, String sha1) {
  Path root = GameService.gameDir().toAbsolutePath().normalize(), target = destination.toAbsolutePath().normalize();
  if (!target.startsWith(root)) return null;
  Path relative = root.relativize(target), official = MinecraftRuntime.defaultGameDirectory();
  var candidates = new ArrayList<Path>();
  boolean checked = sha1 != null && !sha1.isBlank();
  // Without a hash, only libraries are safe to take: their version is part of the path.
  if (checked || relative.startsWith("libraries")) candidates.add(official.resolve(relative));
  Path parent = target.getParent();
  if (checked && parent.endsWith("mods")) {
   candidates.add(official.resolve("mods").resolve(target.getFileName()));
   for (Path pack : folders(root.resolve("instances"))) candidates.add(pack.resolve("mods").resolve(target.getFileName()));
  }
  for (Path c : candidates) {
   try {
    if (c.toAbsolutePath().normalize().equals(target) || !HttpFiles.isValid(c, sha1, 0)) continue;
    if (!checked) try (var jar = new ZipFile(c.toFile())) { /* opens, so it isn't cut off */ }
    return c;
   } catch (IOException e) {
    // Unreadable or damaged: try the next one.
   }
  }
  return null;
 }

 private static List<Path> folders(Path dir) {
  if (!Files.isDirectory(dir)) return List.of();
  try (var list = Files.list(dir)) { return list.filter(Files::isDirectory).toList(); }
  catch (IOException e) { return List.of(); }
 }
}
