package me.redlez.venom.ui;

import me.redlez.venom.game.GameService;
import me.redlez.venom.integration.GamepadInput;
import me.redlez.venom.pack.ModpackService;
import me.redlez.venom.pack.PackDraft;

import javafx.animation.AnimationTimer;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.canvas.Canvas;
import javafx.scene.control.*;
import javafx.scene.input.MouseEvent;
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
  ControllerArt.draw(canvas.getGraphicsContext2D(), layout.getSelectionModel().getSelectedIndex() == 1,
    state, selected, leftZone.getValue(), rightZone.getValue());
 }

 @FXML void pick(MouseEvent e) {
  for (int i = 0; i < 15; i++) {
   if (!ControllerArt.hit(layout.getSelectionModel().getSelectedIndex() == 1, i, e.getX(), e.getY())) continue;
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
