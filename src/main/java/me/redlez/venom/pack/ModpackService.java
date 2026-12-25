package me.redlez.venom.pack;

import me.redlez.venom.game.GameService;

import javafx.application.Platform;
import me.redlez.dragonruntime.internal.*;
import java.io.*;
import java.net.*;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

public final class ModpackService {
 public static final HttpFiles http = new HttpFiles(HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).build(), GameService.LISTENER);
 static final Set<String> HOSTS = Set.of("cdn.modrinth.com", "github.com", "raw.githubusercontent.com", "gitlab.com");

 public static Object get(String path) throws Exception { return Json.parse(http.getText("https://api.modrinth.com/v2/" + path)); }
 public static String enc(String s) { return URLEncoder.encode(s, StandardCharsets.UTF_8); }
 public static Path instance(String projectId) { return GameService.gameDir().resolve("instances").resolve(projectId); }

 public static void install(String projectId, Object version) {
  GameService.progress.set(-1); GameService.busy.set(true); GameService.status.set("Installing modpack");
  Path dir = instance(projectId);
  Thread t = new Thread(() -> {
   String result = "Modpack installed";
   try {
    var files = Json.array(Json.get(version, "files"));
    Object file = files.stream().filter(f -> Json.bool(Json.get(f, "primary"), false)).findFirst().orElse(files.get(0));
    Path pack = dir.resolve("pack.mrpack");
    http.download(Json.string(Json.get(file, "url"), null), pack, Json.string(Json.get(Json.get(file, "hashes"), "sha1"), null), 0, "modpack");
    Properties info = new Properties();
    try (ZipFile zip = new ZipFile(pack.toFile())) {
     Object index = Json.parse(new String(zip.getInputStream(zip.getEntry("modrinth.index.json")).readAllBytes(), StandardCharsets.UTF_8));
     var deps = Json.object(Json.get(index, "dependencies"));
     info.setProperty("mc", Json.string(deps.get("minecraft"), ""));
     info.setProperty("loader", "Vanilla");
     info.setProperty("name", Json.string(Json.get(index, "name"), "Modpack"));
     for (String[] l : new String[][]{{"fabric-loader", "Fabric"}, {"quilt-loader", "Quilt"}, {"forge", "Forge"}, {"neoforge", "NeoForge"}})
      if (deps.containsKey(l[0])) { info.setProperty("loader", l[1]); info.setProperty("loaderVersion", Json.string(deps.get(l[0]), "")); }
     var mods = new ArrayList<String>();
     double count = Json.array(Json.get(index, "files")).size(); int step = 0;
     for (Object f : Json.array(Json.get(index, "files"))) {
      double fraction = ++step / count;
      Platform.runLater(() -> GameService.progress.set(fraction));
      if ("unsupported".equals(Json.string(Json.get(Json.get(f, "env"), "client"), ""))) continue;
      String url = Json.string(Json.array(Json.get(f, "downloads")).get(0), "");
      if (!HOSTS.contains(URI.create(url).getHost())) throw new IOException("Blocked download host: " + url);
      Path target = safe(dir, Json.string(Json.get(f, "path"), ""));
      http.download(url, target, Json.string(Json.get(Json.get(f, "hashes"), "sha1"), null), 0, target.getFileName().toString());
      mods.add(target.getFileName().toString());
     }
     info.setProperty("files", String.join("\n", mods));
     for (String prefix : List.of("overrides/", "client-overrides/"))
      for (ZipEntry e : Collections.list(zip.entries())) {
       if (e.isDirectory() || !e.getName().startsWith(prefix)) continue;
       Path target = safe(dir, e.getName().substring(prefix.length()));
       Files.createDirectories(target.getParent());
       try (InputStream in = zip.getInputStream(e)) { Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING); }
      }
    }
    try (var out = Files.newOutputStream(dir.resolve("venom-pack.properties"))) { info.store(out, null); }
   } catch (Exception e) { result = "Install failed: " + e.getMessage(); }
   String message = result;
   Platform.runLater(() -> { GameService.status.set(message); GameService.busy.set(false); });
  }, "venom-install");
  t.setDaemon(true); t.start();
 }

 static Path safe(Path dir, String relative) throws IOException {
  Path target = dir.resolve(relative).normalize();
  if (!target.startsWith(dir) || target.equals(dir)) throw new IOException("Unsafe path in modpack: " + relative);
  return target;
 }

 public static Properties installed(String projectId) {
  Path file = instance(projectId).resolve("venom-pack.properties");
  if (!Files.isRegularFile(file)) return null;
  try (var in = Files.newInputStream(file)) { var p = new Properties(); p.load(in); return p; }
  catch (IOException e) { return null; }
 }
}
