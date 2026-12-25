package me.redlez.venom.pack;

import me.redlez.venom.game.GameService;

import me.redlez.dragonruntime.internal.Json;
import java.io.*;
import java.net.URI;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

public final class PackDraft {
 public record Mod(String project, String file, String url, String sha1, String title, String target, String clashes) {
  @Override public String toString() { return title + "  (" + file + ")"; }
  String line() { return String.join("\t", project, file, url, sha1, title, target, clashes); }
  static Mod parse(String s) { String[] p = s.split("\t", -1); return new Mod(p[0], p[1], p[2], p[3], p[4], p[5], p[6]); }
 }
 public static String name = "", description = "", mc = "1.21.1", loader = "Fabric";
 public static final Map<String, Mod> mods = new LinkedHashMap<>();
 public static final Map<String, Path> extras = new LinkedHashMap<>(); // "folder/file" -> local file

 static String target() { return mc + " " + loader; }

 /** Finds the newest matching file and, if asked, everything it requires. Call off the UI thread. */
 public static void resolve(String project, boolean dependencies, Map<String, Mod> into) throws Exception {
  if (into.containsKey(project)) return;
  var list = Json.array(ModpackService.get("project/" + project + "/version?loaders=" + ModpackService.enc("[\"" + loader.toLowerCase(Locale.ROOT) + "\"]")
    + "&game_versions=" + ModpackService.enc("[\"" + mc + "\"]")));
  if (list.isEmpty()) throw new IOException("No file of " + project + " for " + target());
  Object version = list.get(0);
  var files = Json.array(Json.get(version, "files"));
  Object file = files.stream().filter(f -> Json.bool(Json.get(f, "primary"), false)).findFirst().orElse(files.get(0));
  var required = new ArrayList<String>(); var clashes = new ArrayList<String>();
  for (Object d : Json.array(Json.get(version, "dependencies"))) {
   String id = Json.string(Json.get(d, "project_id"), ""), type = Json.string(Json.get(d, "dependency_type"), "");
   if (id.isEmpty()) continue;
   if (type.equals("required")) required.add(id);
   if (type.equals("incompatible")) clashes.add(id);
  }
  String title = Json.string(Json.get(ModpackService.get("project/" + project), "title"), project);
  into.put(project, new Mod(project, Json.string(Json.get(file, "filename"), ""), Json.string(Json.get(file, "url"), ""),
    Json.string(Json.get(Json.get(file, "hashes"), "sha1"), ""), title.replace('\t', ' '), target(), String.join(",", clashes)));
  if (dependencies) for (String id : required) resolve(id, true, into);
 }

 public static List<String> problems() {
  var out = new ArrayList<String>();
  for (Mod m : mods.values()) {
   if (!m.target().equals(target())) out.add(m.title() + " was added for " + m.target() + ". Press Update all.");
   for (String other : m.clashes().split(","))
    if (mods.containsKey(other)) out.add(m.title() + " conflicts with " + mods.get(other).title());
  }
  return out;
 }

 public static void export(Path file) throws IOException {
  var info = new Properties();
  info.setProperty("name", name); info.setProperty("description", description);
  info.setProperty("mc", mc); info.setProperty("loader", loader);
  info.setProperty("mods", String.join("\n", mods.values().stream().map(Mod::line).toList()));
  try (var zip = new ZipOutputStream(Files.newOutputStream(file))) {
   zip.putNextEntry(new ZipEntry("venom.properties")); info.store(zip, null);
   for (var e : extras.entrySet()) { zip.putNextEntry(new ZipEntry("files/" + e.getKey())); Files.copy(e.getValue(), zip); }
  }
 }

 public static void load(Path file) throws IOException {
  Path unpacked = Files.createDirectories(GameService.gameDir().resolve("imports").resolve(UUID.randomUUID().toString()));
  try (var zip = new ZipFile(file.toFile())) {
   var info = new Properties();
   info.load(zip.getInputStream(zip.getEntry("venom.properties")));
   name = info.getProperty("name", ""); description = info.getProperty("description", "");
   mc = info.getProperty("mc", "1.21.1"); loader = info.getProperty("loader", "Fabric");
   mods.clear(); extras.clear();
   for (String line : info.getProperty("mods", "").split("\n"))
    if (!line.isBlank()) { Mod m = Mod.parse(line); mods.put(m.project(), m); }
   for (ZipEntry e : Collections.list(zip.entries())) {
    if (e.isDirectory() || !e.getName().startsWith("files/")) continue;
    String relative = e.getName().substring(6);
    Path target = ModpackService.safe(unpacked, relative);
    Files.createDirectories(target.getParent());
    Files.copy(zip.getInputStream(e), target);
    extras.put(relative, target);
   }
  }
 }

 /** Downloads the draft into its own game folder. Call off the UI thread. */
 public static Path build() throws Exception {
  Path dir = GameService.gameDir().resolve("instances").resolve("custom-" + name.replaceAll("[^A-Za-z0-9_-]", "_"));
  Path modDir = Files.createDirectories(dir.resolve("mods"));
  // Remove jars from earlier builds so deleted or updated mods don't linger.
  var wanted = mods.values().stream().map(Mod::file).collect(java.util.stream.Collectors.toSet());
  try (var old = Files.list(modDir)) { for (Path p : old.filter(p -> p.toString().endsWith(".jar") && !wanted.contains(p.getFileName().toString())).toList()) Files.delete(p); }
  for (Mod m : mods.values()) {
   if (!ModpackService.HOSTS.contains(URI.create(m.url()).getHost())) throw new IOException("Blocked download host: " + m.url());
   ModpackService.http.download(m.url(), ModpackService.safe(modDir, m.file()), m.sha1(), 0, m.file());
  }
  for (var e : extras.entrySet()) {
   Path target = ModpackService.safe(dir, e.getKey());
   Files.createDirectories(target.getParent());
   Files.copy(e.getValue(), target, StandardCopyOption.REPLACE_EXISTING);
  }
  // Lets the version menu on the Home page list this pack.
  var info = new Properties();
  info.setProperty("name", name); info.setProperty("mc", mc); info.setProperty("loader", loader);
  try (var out = Files.newOutputStream(dir.resolve("venom-pack.properties"))) { info.store(out, null); }
  return dir;
 }

 public static void reset() { name = ""; description = ""; mc = "1.21.1"; loader = "Fabric"; mods.clear(); extras.clear(); }

 public static void loadMrpack(Path file) throws Exception {
  Path unpacked = Files.createDirectories(GameService.gameDir().resolve("imports").resolve(UUID.randomUUID().toString()));
  try (var zip = new ZipFile(file.toFile())) {
   Object index = Json.parse(new String(zip.getInputStream(zip.getEntry("modrinth.index.json")).readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
   var deps = Json.object(Json.get(index, "dependencies"));
   reset();
   name = Json.string(Json.get(index, "name"), "Imported pack");
   description = Json.string(Json.get(index, "summary"), "");
   mc = Json.string(deps.get("minecraft"), mc);
   for (String[] l : new String[][]{{"fabric-loader", "Fabric"}, {"quilt-loader", "Quilt"}, {"forge", "Forge"}, {"neoforge", "NeoForge"}})
    if (deps.containsKey(l[0])) loader = l[1];
   for (Object f : Json.array(Json.get(index, "files"))) {
    String path = Json.string(Json.get(f, "path"), ""), url = Json.string(Json.array(Json.get(f, "downloads")).get(0), "");
    String sha1 = Json.string(Json.get(Json.get(f, "hashes"), "sha1"), ""), jar = path.substring(path.lastIndexOf('/') + 1);
    if (path.startsWith("mods/")) {
     String[] parts = url.split("/data/");
     String project = parts.length > 1 ? parts[1].split("/")[0] : url;
     mods.put(project, new Mod(project, jar, url, sha1, jar, target(), ""));
    } else {
     if (!ModpackService.HOSTS.contains(URI.create(url).getHost())) throw new IOException("Blocked download host: " + url);
     Path target = ModpackService.safe(unpacked, path);
     ModpackService.http.download(url, target, sha1, 0, jar);
     extras.put(path, target);
    }
   }
   for (String prefix : new String[]{"overrides/", "client-overrides/"})
    for (ZipEntry e : Collections.list(zip.entries())) {
     if (e.isDirectory() || !e.getName().startsWith(prefix)) continue;
     String relative = e.getName().substring(prefix.length());
     Path target = ModpackService.safe(unpacked, relative);
     Files.createDirectories(target.getParent());
     Files.copy(zip.getInputStream(e), target, StandardCopyOption.REPLACE_EXISTING);
     extras.put(relative, target);
    }
  }
 }
}
