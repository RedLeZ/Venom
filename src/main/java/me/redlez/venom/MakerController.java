package me.redlez.venom;

import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.layout.StackPane;
import javafx.stage.FileChooser;
import me.redlez.dragonruntime.internal.Json;
import java.nio.file.Path;
import java.util.*;

public class MakerController {
 private record Hit(String id, String title) { @Override public String toString() { return title; } }
 private interface Work { Runnable run() throws Exception; }
 @FXML private StackPane steps;
 @FXML private Label stepName;
 @FXML private TextField name, description, query;
 @FXML private ComboBox<String> version, loader;
 @FXML private CheckBox auto;
 @FXML private ListView<Hit> results;
 @FXML private ListView<PackDraft.Mod> chosen;
 @FXML private ListView<String> files, problems;
 private final String[] names = {"Basics", "Mods", "Extras", "Check", "Export"};
 private static int step;

 @FXML void initialize() {
  version.getItems().setAll("1.21.8", "1.21.1", "1.20.1", "1.19.2", "1.18.2", "1.16.5", "1.12.2");
  loader.getItems().setAll("Fabric", "Forge", "Quilt", "NeoForge");
  fill();
  name.textProperty().addListener((o, a, v) -> PackDraft.name = v);
  description.textProperty().addListener((o, a, v) -> PackDraft.description = v);
  version.valueProperty().addListener((o, a, v) -> { PackDraft.mc = v; results.getItems().clear(); });
  loader.valueProperty().addListener((o, a, v) -> { PackDraft.loader = v; results.getItems().clear(); });
  show();
 }
 private void fill() {
  name.setText(PackDraft.name); description.setText(PackDraft.description);
  version.setValue(PackDraft.mc); loader.setValue(PackDraft.loader);
  refresh();
 }
 private void refresh() {
  chosen.getItems().setAll(PackDraft.mods.values());
  files.getItems().setAll(PackDraft.extras.keySet());
 }
 private void show() {
  for (int i = 0; i < names.length; i++) steps.getChildren().get(i).setVisible(i == step);
  stepName.setText("Pack maker: " + names[step] + " (" + (step + 1) + " of 5)");
 }
 @FXML void next() { step = Math.min(step + 1, 4); show(); }
 @FXML void previous() { step = Math.max(step - 1, 0); show(); }

 /** Runs slow work in the background, then applies its result on the UI thread. */
 private void run(String message, Work work) {
  if (GameService.busy.get()) return;
  GameService.progress.set(-1); GameService.busy.set(true); GameService.status.set(message);
  Thread t = new Thread(() -> {
   try {
    Runnable done = work.run();
    Platform.runLater(() -> { GameService.busy.set(false); GameService.status.set(""); done.run(); });
   } catch (Exception e) {
    Platform.runLater(() -> { GameService.busy.set(false); GameService.status.set("Failed: " + e.getMessage()); });
   }
  });
  t.setDaemon(true); t.start();
 }

 @FXML void searchMods() {
  String path = "search?limit=30&query=" + ModpackService.enc(query.getText()) + "&facets=" + ModpackService.enc(
    "[[\"project_type:mod\"],[\"versions:" + PackDraft.mc + "\"],[\"categories:" + PackDraft.loader.toLowerCase(Locale.ROOT) + "\"]]");
  run("Searching", () -> {
   var hits = Json.array(Json.get(ModpackService.get(path), "hits")).stream()
     .map(h -> new Hit(Json.string(Json.get(h, "project_id"), ""), Json.string(Json.get(h, "title"), ""))).toList();
   return () -> results.getItems().setAll(hits);
  });
 }
 @FXML void add() {
  Hit hit = results.getSelectionModel().getSelectedItem();
  if (hit == null) return;
  boolean dependencies = auto.isSelected();
  var copy = new LinkedHashMap<>(PackDraft.mods);
  copy.remove(hit.id());
  run("Adding " + hit.title(), () -> {
   PackDraft.resolve(hit.id(), dependencies, copy);
   return () -> { PackDraft.mods.putAll(copy); refresh(); };
  });
 }
 @FXML void remove() {
  var mod = chosen.getSelectionModel().getSelectedItem();
  if (mod != null) { PackDraft.mods.remove(mod.project()); refresh(); }
 }
 @FXML void updateAll() {
  var ids = List.copyOf(PackDraft.mods.keySet());
  run("Updating mods", () -> {
   var fresh = new LinkedHashMap<String, PackDraft.Mod>();
   for (String id : ids) PackDraft.resolve(id, true, fresh);
   return () -> { PackDraft.mods.clear(); PackDraft.mods.putAll(fresh); refresh(); check(); };
  });
 }
 @FXML void check() {
  var found = PackDraft.problems();
  problems.getItems().setAll(found.isEmpty() ? List.of("No declared conflicts found.") : found);
 }

 @FXML void addResources() { pick("resourcepacks"); }
 @FXML void addShaders() { pick("shaderpacks"); }
 @FXML void addConfigs() { pick("config"); }
 private void pick(String folder) {
  var picked = new FileChooser().showOpenMultipleDialog(steps.getScene().getWindow());
  if (picked != null) picked.forEach(f -> PackDraft.extras.put(folder + "/" + f.getName(), f.toPath()));
  refresh();
 }
 @FXML void removeExtra() {
  String key = files.getSelectionModel().getSelectedItem();
  if (key != null) { PackDraft.extras.remove(key); refresh(); }
 }

 private FileChooser packChooser() {
  var chooser = new FileChooser();
  chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Venom pack", "*.venompack"));
  return chooser;
 }
 @FXML void export() {
  var file = packChooser().showSaveDialog(steps.getScene().getWindow());
  if (file == null) return;
  run("Exporting", () -> { PackDraft.export(file.toPath()); return () -> GameService.status.set("Pack exported"); });
 }
 @FXML void importPack() {
  var file = packChooser().showOpenDialog(steps.getScene().getWindow());
  if (file == null) return;
  run("Importing", () -> { PackDraft.load(file.toPath()); return this::fill; });
 }
 @FXML void play() {
  if (PackDraft.name.isBlank()) { GameService.status.set("Give your pack a name first."); return; }
  String mc = PackDraft.mc, chosenLoader = PackDraft.loader;
  run("Downloading your pack", () -> {
   Path dir = PackDraft.build();
   return () -> GameService.play(mc, chosenLoader, chosenLoader.equals("Forge") ? "recommended" : null, dir, () -> {});
  });
 }
}
