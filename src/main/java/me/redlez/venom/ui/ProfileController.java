package me.redlez.venom.ui;

import me.redlez.venom.friends.Skins;
import me.redlez.venom.game.GameService;

import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.image.Image;
import javafx.scene.layout.StackPane;
import javafx.stage.FileChooser;

public class ProfileController {
 @FXML private TextField name;
 @FXML private CheckBox slim;
 @FXML private Button saveName;
 @FXML private Label message;
 @FXML private StackPane stage;
 private final SkinViewer viewer = new SkinViewer(300, 340);

 @FXML void initialize() {
  name.setText(GameService.username);
  saveName.disableProperty().bind(GameService.busy); // not while the game is running
  slim.setSelected(Skins.slim());
  slim.setOnAction(e -> { Skins.slim(slim.isSelected()); refresh(); });
  stage.getChildren().add(viewer.view);
  refresh();
 }

 @FXML void saveName() {
  String typed = name.getText().strip();
  if (!typed.matches("[A-Za-z0-9_]{3,16}")) { message.setText("Use 3 to 16 letters, digits or _."); return; }
  ShellController.instance.rename(typed);
  message.setText("Name saved.");
 }

 @FXML void chooseSkin() {
  var chooser = new FileChooser();
  chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Skin (64x64 PNG)", "*.png"));
  var file = chooser.showOpenDialog(stage.getScene().getWindow());
  if (file == null) return;
  try {
   Skins.choose(file.toPath(), slim.isSelected());
   message.setText("Skin saved.");
   refresh();
  } catch (IllegalArgumentException e) { message.setText(e.getMessage()); }
 }

 @FXML void removeSkin() { Skins.clear(); message.setText("Skin removed."); refresh(); }

 private void refresh() {
  var file = Skins.current();
  viewer.show(file == null ? null : new Image(file.toUri().toString()), slim.isSelected());
 }
}
