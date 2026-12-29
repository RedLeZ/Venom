package me.redlez.venom.friends;

import me.redlez.dragonruntime.internal.Json;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;

/** Passes LAN addresses between the Venom LAN mod (through files) and friends (through presence). */
public final class LanLink {
 private static volatile Path folder; // the running game's "venom" folder
 private static final Map<String, String> offers = new LinkedHashMap<>(); // friend key to file text, newest last

 /** Call just before the game starts. */
 public static synchronized void gameStarting(Path gameDir) {
  folder = gameDir.resolve("venom");
  delete("lan-host.properties");
  write();
 }

 /** Call when the game closes. */
 public static synchronized void gameStopped() {
  delete("lan-host.properties");
  delete("lan-join.properties");
  delete("friends.txt");
  delete("skins.txt");
  folder = null;
 }

 /** Extra presence fields while our world is open to LAN, otherwise empty. */
 static String hosting() {
  Path dir = folder;
  if (dir == null) return "";
  var p = new Properties();
  try (var in = Files.newBufferedReader(dir.resolve("lan-host.properties"))) { p.load(in); }
  catch (IOException e) { return ""; }
  String lan = p.getProperty("lan", ""), session = p.getProperty("session", ""), mc = p.getProperty("mc", "");
  if (!valid(lan, session, mc)) return "";
  return ",\"lan\":\"" + lan + "\",\"session\":\"" + session + "\",\"mc\":\"" + mc + "\"";
 }

 /** A friend's status arrived. */
 static synchronized void heard(String key, String name, Object data) {
  String lan = Json.string(Json.get(data, "lan"), ""), session = Json.string(Json.get(data, "session"), ""),
    mc = Json.string(Json.get(data, "mc"), "");
  if (!valid(lan, session, mc)) offers.remove(key);
  else offers.put(key, "lan=" + lan + "\nsession=" + session + "\nmc=" + mc + "\nname=" + FriendBook.cleanName(name) + "\n");
  write();
 }

 /** Drops everyone who is no longer an online friend. */
 static synchronized void keepOnly(Collection<String> keys) {
  if (offers.keySet().retainAll(keys)) write();
 }

 /** Whether this friend has a world open right now. */
 static synchronized boolean isHosting(String key) { return offers.containsKey(key); }

 /** The friend list the in-game screen shows. */
 static synchronized void friends(String text) {
  if (folder == null) return;
  try {
   Files.createDirectories(folder);
   Files.writeString(folder.resolve("friends.txt"), text);
  } catch (IOException e) { System.err.println("LAN link: " + e); }
 }

 /** The running game's venom folder, or null. */
 static Path folder() { return folder; }

 // Friends' messages end up in a file and a connection, so only IPv4 and e4mc addresses get through.
 static boolean valid(String lan, String session, String mc) {
  String address = "((\\d{1,3}\\.){3}\\d{1,3}:\\d{1,5}|([a-z0-9-]+\\.)+e4mc\\.link)";
  return lan.length() <= 200 && lan.matches(address + "(," + address + ")*")
    && session.matches("[0-9a-f-]{36}") && mc.matches("[0-9A-Za-z._-]{1,30}");
 }

 private static void write() {
  if (folder == null) return;
  String newest = null;
  for (String offer : offers.values()) newest = offer;
  if (newest == null) { delete("lan-join.properties"); return; }
  try {
   Files.createDirectories(folder);
   Files.writeString(folder.resolve("lan-join.properties"), newest);
  } catch (IOException e) { System.err.println("LAN link: " + e); }
 }

 private static void delete(String name) {
  if (folder == null) return;
  try { Files.deleteIfExists(folder.resolve(name)); }
  catch (IOException e) { System.err.println("LAN link: " + e); }
 }
}
