package me.redlez.venom;

import javafx.fxml.*;
import javafx.scene.*;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.*;

public class HomeController {
 @FXML private ComboBox<String> type, version, loader;
 @FXML private ListView<String> servers;
 @FXML void initialize() {
  type.getItems().setAll("Release", "Snapshot", "Beta", "Alpha");
  type.valueProperty().addListener((o, a, t) -> {
   version.getItems().setAll(switch (t) {
    case "Snapshot" -> new String[]{"24w14a", "23w31a"};
    case "Beta" -> new String[]{"b1.8.1", "b1.7.3"};
    case "Alpha" -> new String[]{"a1.2.6", "a1.0.4"};
    default -> new String[]{"1.21.1", "1.20.1", "1.19.2", "1.16.5", "1.12.2", "1.8.9"};
   });
   version.getSelectionModel().selectFirst();
  });
  type.getSelectionModel().selectFirst();
  loader.getItems().setAll("Vanilla", "Fabric", "Forge", "NeoForge", "Quilt");
  loader.getSelectionModel().selectFirst();
  servers.getItems().setAll("Sample SMP  |  online  |  1.21.1", "Sample Skyblock  |  offline  |  1.20.1");
 }
 @FXML void play() { /* TODO: launch the game */ }
}
