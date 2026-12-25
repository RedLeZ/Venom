package me.redlez.venom.ui;

import me.redlez.venom.game.GameService;
import me.redlez.venom.integration.GamepadInput;
import me.redlez.venom.pack.ModpackService;
import me.redlez.venom.pack.PackDraft;

import javafx.animation.AnimationTimer;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.canvas.*;
import javafx.scene.control.*;
import javafx.scene.input.MouseEvent;
import javafx.scene.paint.Color;
import javafx.scene.text.TextAlignment;
import me.redlez.dragonruntime.internal.Json;
import java.util.*;

public class ControllersController {
 @FXML private Label info, selectedLabel, leftZoneValue, rightZoneValue, sensitivityValue;
 @FXML private ComboBox<String> layout, action, mod;
 @FXML private Canvas canvas;
 @FXML private Slider leftZone, rightZone, sensitivity;
 @FXML private CheckBox invertY;
 private static final String[] XBOX = {"A", "B", "X", "Y", "LB", "RB", "View", "Menu", "Guide", "LS", "RS", "Up", "Right", "Down", "Left"};
 private static final String[] PS = {"\u2715", "\u25CB", "\u25A1", "\u25B3", "L1", "R1", "Share", "Opt", "PS", "L3", "R3", "Up", "Right", "Down", "Left"};
 private static final String[] DEFAULTS = {"Jump", "Sneak", "Swap hands", "Inventory", "Previous slot", "Next slot", "Player list", "Pause", "None", "Sprint", "Perspective", "Chat", "Next perspective", "Drop item", "Pick block"};
 private final String[] mapping = new String[15];
 private int selected = -1;
 private String lastName = "";

 @FXML void initialize() {
  layout.getItems().setAll("Xbox", "PlayStation 4 / 5"); layout.getSelectionModel().selectFirst();
  var actions = new LinkedHashSet<>(List.of("None", "Attack", "Use item"));
  actions.addAll(List.of(DEFAULTS));
  action.getItems().setAll(actions); action.setDisable(true);
  mod.getItems().setAll("Controlify", "MidnightControls"); mod.getSelectionModel().selectFirst();
  show(leftZone, leftZoneValue); show(rightZone, rightZoneValue); show(sensitivity, sensitivityValue);
  load();
  GamepadInput.start();
  new AnimationTimer() {
   private boolean attached;
   @Override public void handle(long now) {
    if (canvas.getScene() != null) attached = true;
    else if (attached) { stop(); return; }
    draw();
   }
  }.start();
 }
 private void show(Slider slider, Label value) {
  slider.valueProperty().addListener((o, a, v) -> value.setText(String.format("%.2f", v.doubleValue())));
 }
 private void load() {
  var p = GameService.prefs;
  leftZone.setValue(p.getDouble("padLeftZone", 0.15)); rightZone.setValue(p.getDouble("padRightZone", 0.15));
  sensitivity.setValue(p.getDouble("padSensitivity", 1)); invertY.setSelected(p.getBoolean("padInvertY", false));
  for (int i = 0; i < 15; i++) mapping[i] = p.get("padButton" + i, DEFAULTS[i]);
 }
 @FXML void save() {
  var p = GameService.prefs;
  p.putDouble("padLeftZone", leftZone.getValue()); p.putDouble("padRightZone", rightZone.getValue());
  p.putDouble("padSensitivity", sensitivity.getValue()); p.putBoolean("padInvertY", invertY.isSelected());
  for (int i = 0; i < 15; i++) p.put("padButton" + i, mapping[i]);
  GameService.status.set("Controller config saved");
  info.setText("Saved. It isn't applied to the game yet.");
 }
 @FXML void reset() {
  for (int i = 0; i < 15; i++) GameService.prefs.remove("padButton" + i);
  for (String key : new String[]{"padLeftZone", "padRightZone", "padSensitivity", "padInvertY"}) GameService.prefs.remove(key);
  load(); selected = -1; action.setDisable(true);
 }

 private double[] position(int i) {
  boolean ps = layout.getSelectionModel().getSelectedIndex() == 1;
  double[] leftTop = {145, 130}, leftLow = {210, 212};
  double[] stick = ps ? leftLow : leftTop, pad = ps ? leftTop : leftLow;
  return switch (i) {
   case 0 -> new double[]{415, 162}; case 1 -> new double[]{447, 130}; case 2 -> new double[]{383, 130}; case 3 -> new double[]{415, 98};
   case 4 -> new double[]{145, 58}; case 5 -> new double[]{415, 58};
   case 6 -> new double[]{238, 122}; case 7 -> new double[]{322, 122}; case 8 -> new double[]{280, 92};
   case 9 -> stick; case 10 -> new double[]{350, 212};
   case 11 -> new double[]{pad[0], pad[1] - 26}; case 12 -> new double[]{pad[0] + 26, pad[1]};
   case 13 -> new double[]{pad[0], pad[1] + 26}; default -> new double[]{pad[0] - 26, pad[1]};
  };
 }

 @FXML void draw() {
  var state = GamepadInput.latest;
  String name = state == null ? "" : state.name();
  if (!name.equals(lastName)) {
   lastName = name;
   if (name.matches("(?i).*(PS4|PS5|DualSense|DualShock|Sony).*")) layout.getSelectionModel().select(1);
   else if (!name.isEmpty()) layout.getSelectionModel().select(0);
   info.setText(name.isEmpty() ? "" : "Connected: " + name);
  }
  if (state == null && !info.getText().startsWith("Saved"))
   info.setText(GamepadInput.error != null ? GamepadInput.error : "Connect a controller to see it move.");
  String[] labels = layout.getSelectionModel().getSelectedIndex() == 1 ? PS : XBOX;
  GraphicsContext g = canvas.getGraphicsContext2D();
  g.clearRect(0, 0, 560, 320);
  g.setFill(Color.web("#2c2d32"));
  g.fillOval(60, 110, 170, 205); g.fillOval(330, 110, 170, 205);
  g.fillRoundRect(80, 70, 400, 180, 150, 150);
  g.setTextAlign(TextAlignment.CENTER);
  for (int t = 0; t < 2; t++) {
   double x = t == 0 ? 110 : 380, value = state == null ? 0 : (state.axes()[4 + t] + 1) / 2;
   g.setFill(Color.web("#3b3c43")); g.fillRoundRect(x, 18, 70, 16, 8, 8);
   g.setFill(Color.web("#e0343f")); g.fillRoundRect(x, 18, 70 * value, 16, 8, 8);
  }
  for (int i = 0; i < 15; i++) {
   double[] p = position(i);
   double r = i == 9 || i == 10 ? 34 : 15;
   boolean down = state != null && state.buttons()[i];
   g.setFill(Color.web(down ? "#e0343f" : "#43444c"));
   g.fillOval(p[0] - r, p[1] - r, r * 2, r * 2);
   if (i == selected) { g.setStroke(Color.web("#ff6b75")); g.setLineWidth(3); g.strokeOval(p[0] - r - 3, p[1] - r - 3, r * 2 + 6, r * 2 + 6); }
   if (i != 9 && i != 10) { g.setFill(Color.WHITE); g.fillText(labels[i], p[0], p[1] + 4); }
  }
  for (int s = 0; s < 2; s++) {
   double[] p = position(9 + s);
   double x = state == null ? 0 : state.axes()[s * 2], y = state == null ? 0 : state.axes()[s * 2 + 1];
   double zone = s == 0 ? leftZone.getValue() : rightZone.getValue();
   g.setStroke(Color.web("#77787f")); g.setLineWidth(1);
   g.strokeOval(p[0] - 34 * zone, p[1] - 34 * zone, 68 * zone, 68 * zone);
   if (Math.hypot(x, y) < zone) { x = 0; y = 0; }
   g.setFill(Color.web("#eeeaea")); g.fillOval(p[0] + x * 22 - 11, p[1] + y * 22 - 11, 22, 22);
  }
 }

 @FXML void pick(MouseEvent e) {
  for (int i = 0; i < 15; i++) {
   double[] p = position(i);
   if (Math.hypot(e.getX() - p[0], e.getY() - p[1]) > (i == 9 || i == 10 ? 34 : 16)) continue;
   selected = -1; // so filling the box doesn't reassign the previous button
   action.setValue(mapping[i]);
   selected = i; action.setDisable(false);
   selectedLabel.setText((layout.getSelectionModel().getSelectedIndex() == 1 ? PS : XBOX)[i] + " does:");
   return;
  }
 }
 @FXML void assign() { if (selected >= 0) mapping[selected] = action.getValue(); }

 @FXML void addMod() {
  String slug = mod.getValue().toLowerCase(Locale.ROOT), title = mod.getValue();
  var copy = new LinkedHashMap<>(PackDraft.mods);
  info.setText("Adding " + title + "...");
  Thread t = new Thread(() -> {
   try {
    PackDraft.resolve(Json.string(Json.get(ModpackService.get("project/" + slug), "id"), slug), true, copy);
    Platform.runLater(() -> { PackDraft.mods.putAll(copy); GameService.status.set(title + " added to your pack maker draft"); });
   } catch (Exception e) {
    Platform.runLater(() -> GameService.status.set("Couldn't add " + title + ": " + e.getMessage()));
   }
  });
  t.setDaemon(true); t.start();
 }
}
