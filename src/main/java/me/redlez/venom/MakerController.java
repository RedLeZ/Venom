package me.redlez.venom;

import javafx.fxml.*;
import javafx.scene.*;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.*;

public class MakerController {
 @FXML private StackPane steps;
 @FXML private Label stepName;
 @FXML private ProgressBar progress;
 @FXML private ComboBox<String> version, loader;
 private final String[] names = {"Basics", "Mods", "Extras", "Check", "Export"};
 private int step;
 @FXML void initialize() {
  version.getItems().setAll("1.21.1", "1.20.1", "1.12.2"); version.getSelectionModel().selectFirst();
  loader.getItems().setAll("Fabric", "Forge", "NeoForge", "Quilt"); loader.getSelectionModel().selectFirst();
  update();
 }
 @FXML void next() { step = Math.min(step + 1, names.length - 1); update(); }
 @FXML void previous() { step = Math.max(step - 1, 0); update(); }
 private void update() {
  for (int i = 0; i < names.length; i++) steps.getChildren().get(i).setVisible(i == step);
  stepName.setText("Step " + (step + 1) + " of 5: " + names[step]);
  progress.setProgress((step + 1) / 5.0);
 }
 @FXML void searchMods() { /* TODO */ }
 @FXML void addResources() { /* TODO */ }
 @FXML void addShaders() { /* TODO */ }
 @FXML void addConfigs() { /* TODO */ }
 @FXML void check() { /* TODO */ }
 @FXML void updateAll() { /* TODO */ }
 @FXML void export() { /* TODO */ }
 @FXML void importPack() { /* TODO */ }
}
