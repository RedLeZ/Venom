package me.redlez.venom.ui;

import me.redlez.venom.integration.DiscordPresence;
import me.redlez.venom.game.GameService;
import me.redlez.venom.game.Memory;
import me.redlez.venom.integration.UpdateChecker;

import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.util.StringConverter;
import java.io.IOException;
import java.nio.file.Files;
import java.util.prefs.BackingStoreException;

public class SettingsController {
 @FXML private TextField gameDir, width, height, ramField;
 @FXML private CheckBox separate, fullscreen, snapshots, beta, alpha, oldReleases, autoRam, minimize, discord;
 @FXML private ComboBox<String> javaMode;
 @FXML private Label javaPath, ramInfo, saved, versionLabel;
 @FXML private Slider ram;
 @FXML private TextArea jvm, log;
 private String java = "";

 @FXML void initialize() {
  int total = Memory.total();
  ram.setMin(1024); ram.setMax(Math.max(2048, total));
  ram.setMajorTickUnit(Math.max(1024, total / 4.0)); ram.setMinorTickCount(3);
  ram.setLabelFormatter(new StringConverter<>() {
   @Override public String toString(Double mb) { return Math.round(mb / 1024) + " GiB"; }
   @Override public Double fromString(String s) { return 0.0; }
  });
  ramInfo.setText(String.format("Detected %.1f GiB of RAM. Suggested: %d MiB.", total / 1024.0, Memory.suggested()));
  ram.valueProperty().addListener((o, a, v) -> {
   ramField.setText("" + Math.round(v.doubleValue() / 256) * 256);
   if (v.doubleValue() > total * 0.75) ramInfo.setText("That leaves little memory for Windows. Suggested: " + Memory.suggested() + " MiB.");
  });
  ramField.setOnAction(e -> ram.setValue(number(ramField)));
  ram.disableProperty().bind(autoRam.selectedProperty());
  ramField.disableProperty().bind(autoRam.selectedProperty());
  autoRam.selectedProperty().addListener((o, a, on) -> { if (on) ram.setValue(Memory.suggested()); });
  javaMode.getItems().setAll("Recommended", "Custom");
  javaMode.valueProperty().addListener((o, a, v) -> javaPath.setText("Custom".equals(v) ? (java.isBlank() ? "Press Configure to pick java.exe" : java) : "Picked automatically for each version"));
  versionLabel.setText("Version " + UpdateChecker.VERSION);
  log.textProperty().bind(GameService.log);
  if (!DiscordPresence.configured()) { discord.setText("Show Discord status (needs a Discord application ID)"); discord.setDisable(true); }
  show();
 }

 private void show() {
  var p = GameService.prefs;
  gameDir.setText(p.get("gameDir", "")); jvm.setText(p.get("jvm", ""));
  int w = p.getInt("width", 0), h = p.getInt("height", 0);
  width.setText(w > 0 ? "" + w : ""); height.setText(h > 0 ? "" + h : "");
  separate.setSelected(p.getBoolean("separate", false)); fullscreen.setSelected(p.getBoolean("fullscreen", false));
  snapshots.setSelected(p.getBoolean("snapshots", false)); beta.setSelected(p.getBoolean("beta", false));
  alpha.setSelected(p.getBoolean("alpha", false)); oldReleases.setSelected(p.getBoolean("oldReleases", true));
  minimize.setSelected(p.getBoolean("minimize", false)); discord.setSelected(p.getBoolean("discord", false));
  java = p.get("java", "");
  javaMode.setValue(null); javaMode.setValue(java.isBlank() ? "Recommended" : "Custom");
  autoRam.setSelected(p.getBoolean("autoRam", true));
  ram.setValue(Memory.chosen());
  ramField.setText("" + Memory.chosen());
 }

 @FXML void useSuggested() { autoRam.setSelected(false); ram.setValue(Memory.suggested()); }
 @FXML void browseJava() {
  var file = new javafx.stage.FileChooser().showOpenDialog(jvm.getScene().getWindow());
  if (file == null) return;
  java = file.getPath();
  javaMode.setValue(null); javaMode.setValue("Custom");
 }
 @FXML void browseGame() {
  var dir = new javafx.stage.DirectoryChooser().showDialog(jvm.getScene().getWindow());
  if (dir != null) gameDir.setText(dir.getPath());
 }
 @FXML void save() {
  var p = GameService.prefs;
  p.put("gameDir", gameDir.getText().trim()); p.put("jvm", jvm.getText());
  p.put("java", "Custom".equals(javaMode.getValue()) ? java : "");
  p.putInt("width", number(width)); p.putInt("height", number(height));
  p.putInt("ramMb", Math.max(1024, Math.min(number(ramField), Memory.total())));
  for (var box : new CheckBox[]{separate, fullscreen, snapshots, beta, alpha, oldReleases, autoRam, minimize, discord})
   p.putBoolean(box.getId(), box.isSelected());
  DiscordPresence.refresh();
  saved.setText("Settings saved");
 }
 @FXML void reset() {
  try { GameService.prefs.clear(); GameService.prefs.put("username", GameService.username); show(); DiscordPresence.refresh(); saved.setText("Settings reset"); }
  catch (BackingStoreException e) { saved.setText("Couldn't reset: " + e.getMessage()); }
 }
 @FXML void home() { ShellController.instance.goHome(); }
 @FXML void openFolder() {
  try { new ProcessBuilder("explorer", Files.createDirectories(GameService.gameDir()).toString()).start(); }
  catch (IOException e) { saved.setText("Couldn't open the folder: " + e.getMessage()); }
 }
 private int number(TextField f) { return f.getText().trim().matches("\\d{1,6}") ? Integer.parseInt(f.getText().trim()) : 0; }
}
