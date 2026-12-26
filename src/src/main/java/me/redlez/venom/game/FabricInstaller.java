package me.redlez.venom.game;

import me.redlez.dragonruntime.RuntimeListener;
import me.redlez.dragonruntime.internal.*;
import java.net.http.HttpClient;
import java.nio.file.*;
import java.util.*;

public final class FabricInstaller {
 static String install(boolean quilt, String mc, String loader, Path dir, RuntimeListener listener) throws Exception {
  var http = new HttpFiles(HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).build(), listener);
  String base = (quilt ? "https://meta.quiltmc.org/v3" : "https://meta.fabricmc.net/v2") + "/versions/loader/" + mc;
  if (loader == null) loader = Json.string(Json.get(Json.get(Json.array(Json.parse(http.getText(base))).get(0), "loader"), "version"), null);
  String text = http.getText(base + "/" + loader + "/profile/json");
  var profile = Json.object(Json.parse(text));
  String id = Json.string(profile.get("id"), null);
  var libraries = new ArrayList<String>();
  // Rewrite the library list into the Mojang layout the runtime understands.
  for (Object raw : Json.array(profile.get("libraries"))) {
   String name = Json.string(Json.get(raw, "name"), ""), repo = Json.string(Json.get(raw, "url"), "");
   String[] p = name.split(":");
   String path = p[0].replace('.', '/') + "/" + p[1] + "/" + p[2] + "/" + p[1] + "-" + p[2] + (p.length > 3 ? "-" + p[3] : "") + ".jar";
   Path target = dir.resolve("libraries").resolve(path).normalize();
   if (!target.startsWith(dir.resolve("libraries"))) throw new java.io.IOException("Unsafe library: " + name);
   http.download(repo + path, target, Json.string(Json.get(raw, "sha1"), null), 0, name);
   libraries.add("{\"name\":" + quote(name) + ",\"downloads\":{\"artifact\":{\"path\":" + quote(path) + "}}}");
  }
  var out = new StringBuilder("{\"id\":" + quote(id) + ",\"inheritsFrom\":" + quote(mc)
    + ",\"mainClass\":" + quote(Json.string(profile.get("mainClass"), "")) + ",\"libraries\":[" + String.join(",", libraries) + "],\"arguments\":{");
  var keys = new ArrayList<String>();
  for (String key : List.of("jvm", "game")) {
   var values = new ArrayList<String>();
   for (Object v : Json.array(Json.get(profile.get("arguments"), key))) if (v instanceof String a) values.add(quote(a));
   keys.add(quote(key) + ":[" + String.join(",", values) + "]");
  }
  out.append(String.join(",", keys)).append("}}");
  Path json = dir.resolve("versions").resolve(id).resolve(id + ".json");
  Files.createDirectories(json.getParent());
  Files.writeString(json, out);
  return id;
 }
 private static String quote(String s) { return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\""; }
}
