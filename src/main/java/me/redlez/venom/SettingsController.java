package me.redlez.venom;

import javafx.fxml.FXML;
import javafx.scene.control.*;

public class SettingsController {
 @FXML private Slider ram;
 @FXML private TextField java, gameDir, width, height;
 @FXML private CheckBox minimize;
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
  saved.setText("Settings saved");
 }
 private int number(TextField f) { return f.getText().trim().matches("\\d{1,5}") ? Integer.parseInt(f.getText().trim()) : 0; }
}
