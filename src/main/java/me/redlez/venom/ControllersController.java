package me.redlez.venom;

import javafx.fxml.*;
import javafx.scene.*;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.*;

public class ControllersController {
 @FXML private ComboBox<String> pad, mod;
 @FXML void initialize() {
  pad.getItems().setAll("Xbox", "PlayStation", "Nintendo Switch Pro", "Generic"); pad.getSelectionModel().selectFirst();
  mod.getItems().setAll("Controlify", "Controllable"); mod.getSelectionModel().selectFirst();
 }
 @FXML void addMod() { /* TODO: pick the file matching the pack's version and loader */ }
}
