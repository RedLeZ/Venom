package me.redlez.venom;

import javafx.fxml.*;
import javafx.scene.*;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.*;

public class HomeController {
 @FXML private ComboBox<String> type, version, loader;
 @FXML private Button playButton;
 @FXML private Label status;
 private java.util.List<me.redlez.dragonruntime.model.VersionInfo> all = java.util.List.of();
 @FXML void initialize() {
  type.getItems().setAll("Release");
  if (GameService.prefs.getBoolean("snapshots", false)) type.getItems().add("Snapshot");
  if (GameService.prefs.getBoolean("beta", false)) type.getItems().add("Beta");
  if (GameService.prefs.getBoolean("alpha", false)) type.getItems().add("Alpha");
  type.valueProperty().addListener((o, x, t) -> showVersions());
  status.textProperty().bind(GameService.status);
  playButton.disableProperty().bind(GameService.busy);
  Thread loading = new Thread(() -> {
   try (var runtime = me.redlez.dragonruntime.MinecraftRuntime.builder().gameDirectory(GameService.gameDir()).build()) {
    var list = runtime.versions().list();
    javafx.application.Platform.runLater(() -> { all = list; showVersions(); });
   } catch (Exception e) {
    javafx.application.Platform.runLater(() -> GameService.status.set("Couldn't load versions. Check your connection."));
   }
  });
  loading.setDaemon(true); loading.start();
  type.getSelectionModel().selectFirst();
  loader.getItems().setAll("Vanilla", "Fabric", "Forge", "NeoForge", "Quilt");
  loader.getSelectionModel().selectFirst();
 }
 private void showVersions() {
  String wanted = switch (type.getValue()) { case "Snapshot" -> "snapshot"; case "Beta" -> "old_beta"; case "Alpha" -> "old_alpha"; default -> "release"; };
  version.getItems().setAll(all.stream().filter(v -> v.type().equals(wanted)).map(v -> v.id()).filter(id -> GameService.prefs.getBoolean("oldReleases", true) || !wanted.equals("release") || !id.matches("1\\.[0-6](\\..*)?|1\\.7(\\.[0-9])?"))
    .filter(id -> id.matches("[A-Za-z0-9._-]+")).toList());
  version.getSelectionModel().selectFirst();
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
 @FXML void play() {
  var window = (javafx.stage.Stage) playButton.getScene().getWindow();
  GameService.play(version.getValue(), loader.getValue(), () -> { if (GameService.prefs.getBoolean("minimize", false)) window.setIconified(true); });
 }
}
