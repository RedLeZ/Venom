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
 @FXML private ListView<String> servers;
 @FXML void initialize() {
  type.getItems().setAll("Release", "Snapshot", "Beta", "Alpha");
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
  servers.getItems().setAll("Sample SMP  |  online  |  1.21.1", "Sample Skyblock  |  offline  |  1.20.1");
 }
 private void showVersions() {
  String wanted = switch (type.getValue()) { case "Snapshot" -> "snapshot"; case "Beta" -> "old_beta"; case "Alpha" -> "old_alpha"; default -> "release"; };
  version.getItems().setAll(all.stream().filter(v -> v.type().equals(wanted)).map(v -> v.id())
    .filter(id -> id.matches("[A-Za-z0-9._-]+")).toList());
  version.getSelectionModel().selectFirst();
 }
 @FXML void play() {
  var window = (javafx.stage.Stage) playButton.getScene().getWindow();
  GameService.play(version.getValue(), loader.getValue(), () -> { if (GameService.prefs.getBoolean("minimize", false)) window.setIconified(true); });
 }
}
