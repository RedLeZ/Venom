package me.redlez.venom;

import javafx.fxml.FXML;
import java.io.IOException;
import java.nio.file.Files;
import javafx.scene.control.*;

public class SettingsController {
 @FXML private Slider ram;
 @FXML private TextField java, gameDir, width, height;
 @FXML private CheckBox minimize, discord;
 @FXML private TextArea jvm, log;
 @FXML private Label saved;

 @FXML void initialize() {
  var p = GameService.prefs;
  ram.setValue(p.getInt("ram", 4));
  java.setText(p.get("java", "")); gameDir.setText(p.get("gameDir", "")); jvm.setText(p.get("jvm", ""));
  int w = p.getInt("width", 0), h = p.getInt("height", 0);
  if (w > 0) width.setText("" + w);
  if (h > 0) height.setText("" + h);
  minimize.setSelected(p.getBoolean("minimize", false));
  discord.setSelected(p.getBoolean("discord", false));
  log.textProperty().bind(GameService.log);
 }
 @FXML void browseJava() {
  var file = new javafx.stage.FileChooser().showOpenDialog(java.getScene().getWindow());
  if (file != null) java.setText(file.getPath());
 }
 @FXML void browseGame() {
  var dir = new javafx.stage.DirectoryChooser().showDialog(java.getScene().getWindow());
  if (dir != null) gameDir.setText(dir.getPath());
 }
 @FXML void save() {
  var p = GameService.prefs;
  p.putInt("ram", (int) Math.round(ram.getValue()));
  p.put("java", java.getText().trim()); p.put("gameDir", gameDir.getText().trim()); p.put("jvm", jvm.getText());
  p.putInt("width", number(width)); p.putInt("height", number(height));
  p.putBoolean("minimize", minimize.isSelected());
  p.putBoolean("discord", discord.isSelected());
  saved.setText("Settings saved");
 }
 @FXML void openFolder() {
  try {
   var dir = Files.createDirectories(GameService.gameDir());
   new ProcessBuilder("explorer", dir.toString()).start();
  } catch (IOException e) { saved.setText("Couldn't open the folder: " + e.getMessage()); }
 }
 @FXML void reset() {
  ram.setValue(4); java.clear(); gameDir.clear(); width.clear(); height.clear(); jvm.clear();
  minimize.setSelected(false); discord.setSelected(false);
  save();
 }
 private int number(TextField f) { return f.getText().trim().matches("\\d{1,5}") ? Integer.parseInt(f.getText().trim()) : 0; }
}
