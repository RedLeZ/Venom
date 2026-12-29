package me.redlez.venom.friends;

import me.redlez.venom.game.GameService;

import javax.imageio.ImageIO;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.prefs.*;

/** Our skin and friends' skins, cached on this PC and named by their SHA-256. */
public final class Skins {
 static final int MAX_BYTES = 24_000; // small enough to fit in one relay message
 private static final Path CACHE = Path.of(System.getProperty("user.home"), ".venom", "skins");
 private static final Preferences store = GameService.prefs.node("skins");
 private static final Map<String, Long> asked = new HashMap<>(), answered = new HashMap<>();

 /** Picks our skin. Fails with a message for the player. */
 public static void choose(Path png, boolean slim) {
  try {
   if (Files.size(png) > MAX_BYTES) throw new IllegalArgumentException("That file is too big for a skin");
   String hash = save(Files.readAllBytes(png));
   if (hash == null) throw new IllegalArgumentException("A skin must be a 64x64 PNG");
   store.put("mine", hash);
   store.putBoolean("slim", slim);
  } catch (IOException e) { throw new IllegalArgumentException("Couldn't read that skin: " + e.getMessage()); }
 }

 public static boolean slim() { return store.getBoolean("slim", false); }
 public static void slim(boolean slim) { store.putBoolean("slim", slim); }
 static String mine() { return store.get("mine", ""); }
 /** Our skin's file, or null if we haven't picked one. */
 public static Path current() { return !mine().isEmpty() && Files.isRegularFile(file(mine())) ? file(mine()) : null; }
 public static void clear() { store.remove("mine"); }

 /** Remembers which skin a friend uses. Returns true if we should ask them for it now. */
 static boolean heard(String key, String hash, boolean slim) {
  if (!hash.matches("[0-9a-f]{64}")) return false;
  store.put(key, hash + "|" + slim);
  if (Files.isRegularFile(file(hash))) return false;
  return due(asked, key + hash);
 }

 /** Our skin as base64 if a friend asked for the one we use now, otherwise null. */
 static String answer(String key, String hash) {
  if (!hash.equals(mine()) || !due(answered, key + hash)) return null;
  try { return Base64.getEncoder().encodeToString(Files.readAllBytes(file(hash))); }
  catch (IOException e) { return null; }
 }

 /** A friend sent a skin. It is kept only if it's the one they announced. */
 static void received(String key, String base64) {
  if (base64.length() > MAX_BYTES * 2) return;
  byte[] png = Base64.getDecoder().decode(base64);
  String wanted = store.get(key, "").split("\\|")[0];
  if (Crypto.hex(Crypto.sha256(png)).equals(wanted)) save(png);
 }

 /** Writes venom/skins.txt and the PNGs for the mod. Our own name comes first and wins. */
 static void export(Path venom, String myName, List<Friend> friends) {
  var lines = new LinkedHashMap<String, String>();
  add(venom, lines, myName, mine(), slim());
  for (Friend f : friends) {
   String[] v = store.get(f.key(), "").split("\\|");
   if (v.length == 2) add(venom, lines, f.name(), v[0], Boolean.parseBoolean(v[1]));
  }
  try {
   Files.createDirectories(venom);
   Files.writeString(venom.resolve("skins.txt"), String.join("", lines.values()));
  } catch (IOException e) { System.err.println("Skins: " + e); }
 }

 private static void add(Path venom, Map<String, String> lines, String name, String hash, boolean slim) {
  if (name.isBlank() || hash.isEmpty() || !Files.isRegularFile(file(hash))) return;
  try {
   Path copy = venom.resolve("skins").resolve(hash + ".png");
   Files.createDirectories(copy.getParent());
   if (!Files.exists(copy)) Files.copy(file(hash), copy);
   lines.putIfAbsent(name.toLowerCase(Locale.ROOT), name + "\t" + slim + "\t" + hash + "\n");
  } catch (IOException e) { System.err.println("Skins: " + e); }
 }

 /** At most once every 30 seconds for the same thing. */
 private static boolean due(Map<String, Long> last, String what) {
  long now = System.currentTimeMillis();
  if (now - last.getOrDefault(what, 0L) < 30_000) return false;
  last.put(what, now);
  return true;
 }

 private static Path file(String hash) { return CACHE.resolve(hash + ".png"); }

 /** Checks the size from the header before trusting the image. Returns its hash, or null. */
 private static String save(byte[] png) {
  if (png.length > MAX_BYTES) return null;
  try (var in = ImageIO.createImageInputStream(new ByteArrayInputStream(png))) {
   var readers = ImageIO.getImageReaders(in);
   if (!readers.hasNext()) return null;
   var reader = readers.next();
   try {
    reader.setInput(in);
    if (!reader.getFormatName().equalsIgnoreCase("png") || reader.getWidth(0) != 64 || reader.getHeight(0) != 64) return null;
    reader.read(0);
   } finally { reader.dispose(); }
   String hash = Crypto.hex(Crypto.sha256(png));
   Files.createDirectories(CACHE);
   Files.write(file(hash), png);
   return hash;
  } catch (IOException | RuntimeException e) { return null; }
 }
}
