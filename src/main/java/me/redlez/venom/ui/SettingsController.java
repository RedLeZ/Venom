package me.redlez.venom.ui;

import me.redlez.venom.integration.DiscordPresence;
import me.redlez.venom.game.GameService;
import me.redlez.venom.game.Memory;
import me.redlez.venom.integration.UpdateChecker;

import javafx.fxml.FXML;
import javafx.scene.canvas.Canvas;
import javafx.scene.control.*;
import javafx.scene.paint.Color;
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
 @FXML private ToggleButton blocksTheme, emberTheme;
 @FXML private CheckBox embers;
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
  blocksTheme.setGraphic(preview(false));
  emberTheme.setGraphic(preview(true));
  blocksTheme.setContentDisplay(javafx.scene.control.ContentDisplay.TOP);
  emberTheme.setContentDisplay(javafx.scene.control.ContentDisplay.TOP);
  show();
  showTheme();
 }

 private void showTheme() {
  boolean ember = Theme.ember();
  blocksTheme.setSelected(!ember); emberTheme.setSelected(ember);
  embers.setSelected(GameService.prefs.getBoolean("embers", true));
  embers.setDisable(!ember);
 }
 // Saved at once, so it doesn't wait for "Save changes" or reload the form.
 @FXML void chooseTheme(javafx.event.ActionEvent e) {
  Theme.choose(e.getSource() == emberTheme);
  showTheme();
  ShellController.instance.applyTheme();
 }
 @FXML void toggleEmbers() { GameService.prefs.putBoolean("embers", embers.isSelected()); }

 /** A thumbnail of each layout: where the navigation sits and what Play looks like. */
 private static Canvas preview(boolean ember) {
  var canvas = new Canvas(168, 104);
  var g = canvas.getGraphicsContext2D();
  double round = ember ? 10 : 0;
  g.setFill(Color.web(ember ? "#1b1a1d" : "#000000")); g.fillRect(0, 0, 168, 104);
  g.setFill(Color.web(ember ? "#141316" : "#1c0d12"));
  if (ember) {
   g.fillRect(0, 0, 168, 18);
   g.setFill(Color.web("#cf2e3b")); g.fillRect(30, 14, 20, 2);
   g.setFill(Color.web("#6d676f")); for (int x = 58; x < 130; x += 26) g.fillRect(x, 8, 18, 3);
  } else {
   g.fillRect(0, 0, 40, 104);
   g.setFill(Color.web("#d8102a")); g.fillRect(5, 14, 30, 10);
   g.setFill(Color.web("#6d575b")); for (int y = 33; y < 80; y += 12) g.fillRect(9, y, 22, 3);
  }
  double left = ember ? 10 : 48, width = ember ? 148 : 112, top = ember ? 26 : 10;
  g.setFill(Color.web(ember ? "#33202a" : "#4d0f1f")); g.fillRoundRect(left, top, width, 48, round, round);
  g.setFill(Color.web(ember ? "#cf2e3b" : "#d8102a"));
  g.fillRoundRect(ember ? 60 : 56, top + 27, 48, 14, round, round);
  g.setFill(Color.web(ember ? "#2b292f" : "#1c0d12"));
  for (int i = 0; i < 3; i++) g.fillRoundRect(left + i * (width + 6) / 3, top + 56, width / 3 - 4, 18, round / 2, round / 2);
  return canvas;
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
  try { GameService.prefs.clear(); GameService.prefs.put("username", GameService.username); show(); showTheme(); ShellController.instance.applyTheme(); DiscordPresence.refresh(); saved.setText("Settings reset"); }
  catch (BackingStoreException e) { saved.setText("Couldn't reset: " + e.getMessage()); }
 }
 @FXML void home() { ShellController.instance.goHome(); }
 @FXML void openFolder() {
  try { new ProcessBuilder("explorer", Files.createDirectories(GameService.gameDir()).toString()).start(); }
  catch (IOException e) { saved.setText("Couldn't open the folder: " + e.getMessage()); }
 }
 private int number(TextField f) { return f.getText().trim().matches("\\d{1,6}") ? Integer.parseInt(f.getText().trim()) : 0; }
}
