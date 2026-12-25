package me.redlez.venom.ui;

import me.redlez.venom.game.GameService;
import me.redlez.venom.game.Library;
import me.redlez.venom.game.Memory;
import me.redlez.venom.pack.ModpackService;

import javafx.animation.AnimationTimer;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.canvas.Canvas;
import javafx.scene.control.*;
import javafx.scene.image.ImageView;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import me.redlez.dragonruntime.internal.Json;
import java.nio.file.Path;

public class HomeController {
 @FXML private ComboBox<String> type, loader;
 @FXML private ComboBox<Library.Choice> version;
 @FXML private Button playButton;
 @FXML private Label greeting;
 @FXML private StackPane hero;
 @FXML private Canvas embers;
 @FXML private HBox stats, recent, popular;
 private java.util.List<me.redlez.dragonruntime.model.VersionInfo> all = java.util.List.of();

 @FXML void initialize() {
  int hour = java.time.LocalTime.now().getHour();
  greeting.setText((hour < 5 ? "Up late, " : hour < 12 ? "Good morning, " : hour < 18 ? "Good afternoon, " : "Good evening, ") + GameService.username);
  type.getItems().setAll("Release");
  if (GameService.prefs.getBoolean("snapshots", false)) type.getItems().add("Snapshot");
  if (GameService.prefs.getBoolean("beta", false)) type.getItems().add("Beta");
  if (GameService.prefs.getBoolean("alpha", false)) type.getItems().add("Alpha");
  type.valueProperty().addListener((o, x, t) -> showVersions());
  loader.getItems().setAll("Vanilla", "Fabric", "Forge", "NeoForge", "Quilt");
  loader.setValue(GameService.prefs.get("lastLoader", "Vanilla"));
  loader.valueProperty().addListener((o, x, l) -> showVersions());
  version.setCellFactory(list -> versionCell());
  version.setButtonCell(versionCell());
  version.setVisibleRowCount(12);
  version.valueProperty().addListener((o, x, c) -> {
   // A pack brings its own loader, so the loader menu only applies to plain versions.
   boolean pack = c != null && c.instance() != null;
   loader.setVisible(!pack); loader.setManaged(!pack);
  });
  // Recolour the list once a download finishes.
  GameService.busy.addListener(new javafx.beans.value.WeakChangeListener<>(busyListener));
  type.getSelectionModel().selectFirst();
  playButton.disableProperty().bind(GameService.busy);
  embers.widthProperty().bind(hero.widthProperty());
  animate();
  showStats();
  showRecent();
  background(() -> {
   try (var runtime = me.redlez.dragonruntime.MinecraftRuntime.builder().gameDirectory(GameService.gameDir()).build()) {
    var list = runtime.versions().list();
    Platform.runLater(() -> { all = list; showVersions(); });
   } catch (Exception e) { Platform.runLater(() -> GameService.status.set("Couldn't load versions. Check your connection.")); }
  });
  background(() -> {
   try {
    var hits = Json.array(Json.get(ModpackService.get("search?limit=4&index=follows&facets=" + ModpackService.enc("[[\"project_type:modpack\"]]")), "hits"));
    Platform.runLater(() -> hits.forEach(this::addPack));
   } catch (Exception e) { Platform.runLater(() -> popular.getChildren().setAll(new Label("Couldn't reach Modrinth."))); }
  });
 }

 private final javafx.beans.value.ChangeListener<Boolean> busyListener = (o, was, busy) -> { if (!busy) showVersions(); };

 private ListCell<Library.Choice> versionCell() {
  return new ListCell<>() {
   @Override protected void updateItem(Library.Choice c, boolean empty) {
    super.updateItem(c, empty);
    getStyleClass().removeAll("v-installed", "v-custom", "v-modpack");
    setText(empty || c == null ? null : c.label());
    if (!empty && c != null && !c.kind().isEmpty()) getStyleClass().add("v-" + c.kind());
   }
  };
 }

 private void background(Runnable work) { Thread t = new Thread(work); t.setDaemon(true); t.start(); }

 /** Slow red embers rising behind the Play button. */
 private void animate() {
  double[][] dots = new double[40][4];
  var random = new java.util.Random();
  for (double[] d : dots) { d[0] = random.nextDouble(); d[1] = random.nextDouble() * 230; d[2] = 1 + random.nextDouble() * 3; d[3] = 0.15 + random.nextDouble() * 0.4; }
  new AnimationTimer() {
   private boolean attached;
   @Override public void handle(long now) {
    if (embers.getScene() != null) attached = true;
    else if (attached) { stop(); return; }
    var g = embers.getGraphicsContext2D();
    g.clearRect(0, 0, embers.getWidth(), 230);
    for (double[] d : dots) {
     d[1] -= d[3];
     if (d[1] < 0) d[1] = 230;
     g.setFill(Color.rgb(255, 74, 87, 0.6 * d[1] / 230));
     g.fillOval(d[0] * embers.getWidth(), d[1], d[2], d[2]);
    }
   }
  }.start();
 }

 private void showStats() {
  long seconds = GameService.prefs.getLong("playSeconds", 0);
  stat("Time played", seconds / 3600 + " h " + seconds % 3600 / 60 + " min");
  stat("Launches", "" + GameService.prefs.getInt("launches", 0));
  stat("Memory for Minecraft", String.format("%.1f GB", Memory.chosen() / 1024.0));
 }
 private void stat(String name, String value) {
  Label number = new Label(value), caption = new Label(name);
  number.getStyleClass().add("heading"); caption.getStyleClass().add("muted");
  VBox box = new VBox(4, number, caption);
  box.getStyleClass().add("stat");
  HBox.setHgrow(box, Priority.ALWAYS);
  box.setMaxWidth(Double.MAX_VALUE);
  stats.getChildren().add(box);
 }

 private void showRecent() {
  for (String line : GameService.prefs.get("recent", "").lines().toList()) {
   String[] p = line.split("\t");
   if (p.length < 4) continue;
   Path instance = Path.of(p[3]);
   String folder = String.valueOf(instance.getFileName());
   String title = folder.startsWith("custom-") ? folder.substring(7) : p[3].contains("instances") ? "Modpack" : "Minecraft";
   Button button = new Button(title + "\n" + p[1] + " " + p[0]);
   button.getStyleClass().add("stat");
   button.disableProperty().bind(GameService.busy);
   button.setOnAction(e -> GameService.play(p[0], p[1], p[2].isEmpty() ? null : p[2], instance, this::afterStart));
   recent.getChildren().add(button);
  }
  if (recent.getChildren().isEmpty()) recent.getChildren().add(new Label("Your recent games will show up here."));
 }

 private void addPack(Object hit) {
  String id = Json.string(Json.get(hit, "project_id"), ""), title = Json.string(Json.get(hit, "title"), "");
  ImageView icon = new ImageView();
  icon.setFitWidth(56); icon.setFitHeight(56); icon.setPreserveRatio(true);
  Images.load(Json.string(Json.get(hit, "icon_url"), ""), 112, icon::setImage);
  Button button = new Button(title, icon);
  button.setContentDisplay(ContentDisplay.TOP);
  button.getStyleClass().add("stat");
  button.setPrefWidth(200); button.setMaxWidth(Double.MAX_VALUE);
  HBox.setHgrow(button, Priority.ALWAYS);
  button.setOnAction(e -> { ModpacksController.pending = new String[]{id, title}; ShellController.instance.openPage("Modpacks"); });
  popular.getChildren().add(button);
 }

 private void showVersions() {
  String wanted = switch (type.getValue()) { case "Snapshot" -> "snapshot"; case "Beta" -> "old_beta"; case "Alpha" -> "old_alpha"; default -> "release"; };
  Library.Choice current = version.getValue();
  String last = current != null ? current.key() : GameService.prefs.get("lastChoice", "");
  var packs = Library.packs();
  var plain = Library.versions(all.stream().filter(v -> v.type().equals(wanted)).map(v -> v.id()).filter(id -> GameService.prefs.getBoolean("oldReleases", true) || !wanted.equals("release") || !id.matches("1\\.[0-6](\\..*)?|1\\.7(\\.[0-9])?"))
    .filter(id -> id.matches("[A-Za-z0-9._-]+")).toList(), loader.getValue());
  var choices = new java.util.ArrayList<>(packs);
  choices.addAll(plain);
  version.getItems().setAll(choices);
  version.setValue(choices.stream().filter(c -> c.key().equals(last)).findFirst()
    .orElse(plain.isEmpty() ? null : plain.get(0)));
 }

 @FXML void openAternos() {
  String url = "https://aternos.org/servers/";
  // A real Edge window without tabs or address bar. The launcher never sees the login.
  for (String root : new String[]{System.getenv("ProgramFiles(x86)"), System.getenv("ProgramFiles")}) {
   if (root == null) continue;
   var edge = java.nio.file.Path.of(root, "Microsoft", "Edge", "Application", "msedge.exe");
   if (java.nio.file.Files.exists(edge)) { start(edge.toString(), "--app=" + url); return; }
  }
  start("rundll32", "url.dll,FileProtocolHandler", url);
 }
 private void start(String... command) {
  try { new ProcessBuilder(command).start(); }
  catch (java.io.IOException e) { GameService.status.set("Couldn't open the browser: " + e.getMessage()); }
 }

 private void afterStart() {
  if (GameService.prefs.getBoolean("minimize", false)) ((javafx.stage.Stage) playButton.getScene().getWindow()).setIconified(true);
 }
 @FXML void play() {
  GameService.prefs.put("lastLoader", loader.getValue());
  Library.Choice c = version.getValue();
  if (c == null) { GameService.status.set("Pick a version first."); return; }
  GameService.prefs.put("lastChoice", c.key());
  if (c.instance() == null) GameService.play(c.mc(), loader.getValue(), this::afterStart);
  else GameService.play(c.mc(), c.loader(), c.loaderVersion() != null ? c.loaderVersion() : c.loader().equals("Forge") ? "recommended" : null, c.instance(), this::afterStart);
 }
}
