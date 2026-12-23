package me.redlez.venom;

import javafx.application.Platform;
import javafx.scene.image.*;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.http.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;
import javax.imageio.ImageIO;

/** Loads remote pictures, including the WebP ones JavaFX can't read itself. */
final class Images {
 private static final HttpClient http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).build();
 private static final ExecutorService pool = Executors.newFixedThreadPool(4, r -> { Thread t = new Thread(r, "venom-images"); t.setDaemon(true); return t; });
 private static final Map<String, Image> cache = Collections.synchronizedMap(new LinkedHashMap<>(64, 0.75f, true) {
  @Override protected boolean removeEldestEntry(Map.Entry<String, Image> e) { return size() > 150; }
 });

 static void load(String url, int maxWidth, Consumer<Image> done) {
  if (url.isBlank()) return;
  String key = maxWidth + " " + url;
  Image cached = cache.get(key);
  if (cached != null) { done.accept(cached); return; }
  pool.execute(() -> {
   try {
    var request = HttpRequest.newBuilder(URI.create(url)).header("User-Agent", "VenomLauncher/1.0").timeout(java.time.Duration.ofSeconds(20)).build();
    byte[] data = http.send(request, HttpResponse.BodyHandlers.ofByteArray()).body();
    BufferedImage source = ImageIO.read(new ByteArrayInputStream(data));
    if (source == null) return; // unsupported format, keep the placeholder
    int w = Math.min(maxWidth, source.getWidth()), h = Math.max(1, source.getHeight() * w / source.getWidth());
    var scaled = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
    var g = scaled.createGraphics();
    g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
    g.drawImage(source, 0, 0, w, h, null);
    g.dispose();
    var image = new WritableImage(w, h);
    image.getPixelWriter().setPixels(0, 0, w, h, PixelFormat.getIntArgbInstance(), scaled.getRGB(0, 0, w, h, null, 0, w), 0, w);
    cache.put(key, image);
    Platform.runLater(() -> done.accept(image));
   } catch (Exception e) {
    System.err.println("Image failed: " + url + " (" + e.getMessage() + ")");
   }
  });
 }
}
