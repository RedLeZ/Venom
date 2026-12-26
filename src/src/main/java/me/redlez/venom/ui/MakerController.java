package me.redlez.venom.ui;

import me.redlez.venom.game.GameService;
import me.redlez.venom.pack.ModpackService;
import me.redlez.venom.pack.PackDraft;

import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import me.redlez.dragonruntime.internal.Json;
import java.nio.file.Path;
import java.util.*;

public class MakerController {
 private interface Work { Runnable run() throws Exception; }
 @FXML private VBox start, editor, results;
 @FXML private ScrollPane scroll;
 @FXML private Label pageLabel;
 @FXML private TextField name, description, query;
 @FXML private ComboBox<String> version, loader, category, sort;
 @FXML private CheckBox auto, snapshots;
 @FXML private ListView<PackDraft.Mod> chosen;
 @FXML private ListView<String> files, problems;
 private static boolean editing;
 private List<me.redlez.dragonruntime.model.VersionInfo> all = List.of();
 private int page, searchNumber;

 @FXML void initialize() {
  loader.getItems().setAll("Fabric", "Forge", "Quilt", "NeoForge");
  category.getItems().setAll("Any category", "Optimization", "Adventure", "Technology", "Magic", "Decoration", "Utility", "Worldgen", "Equipment", "Food", "Storage", "Library");
  sort.getItems().setAll("Relevance", "Downloads", "Follows", "Newest", "Updated");
  category.getSelectionModel().selectFirst(); sort.getSelectionModel().select(1);
  name.textProperty().addListener((o, a, v) -> PackDraft.name = v);
  description.textProperty().addListener((o, a, v) -> PackDraft.description = v);
  version.valueProperty().addListener((o, a, v) -> { if (v != null && !v.equals(PackDraft.mc)) { PackDraft.mc = v; searchMods(); } });
  loader.valueProperty().addListener((o, a, v) -> { if (v != null && !v.equals(PackDraft.loader)) { PackDraft.loader = v; searchMods(); } });
  if (editing) open();
  view();
  Thread t = new Thread(() -> {
   try (var runtime = me.redlez.dragonruntime.MinecraftRuntime.builder().gameDirectory(GameService.gameDir()).build()) {
    var list = runtime.versions().list();
    Platform.runLater(() -> { all = list; showVersions(); });
   } catch (Exception e) { Platform.runLater(() -> GameService.status.set("Couldn't load versions.")); }
  });
  t.setDaemon(true); t.start();
 }
 private void view() { start.setVisible(!editing); editor.setVisible(editing); }
 private void open() {
  editing = true; view();
  name.setText(PackDraft.name); description.setText(PackDraft.description);
  loader.setValue(PackDraft.loader);
  showVersions(); refresh(); searchMods();
 }
 @FXML void showVersions() {
  String current = PackDraft.mc;
  version.getItems().setAll(all.stream().filter(v -> v.type().equals("release") || snapshots.isSelected() && v.type().equals("snapshot"))
    .map(v -> v.id()).filter(id -> id.matches("[A-Za-z0-9._-]+")).toList());
  version.setValue(current);
 }
 @FXML void create() { PackDraft.reset(); problems.getItems().clear(); open(); }
 @FXML void startOver() {
  var sure = new Alert(Alert.AlertType.CONFIRMATION, "Leave this pack? Changes you haven't exported will be lost when you start another one.");
  sure.getDialogPane().getStylesheets().add(getClass().getResource("/me/redlez/venom/css/venom.css").toExternalForm());
  if (sure.showAndWait().orElse(ButtonType.CANCEL) == ButtonType.OK) { editing = false; view(); }
 }
 private void refresh() {
  chosen.getItems().setAll(PackDraft.mods.values());
  files.getItems().setAll(PackDraft.extras.keySet());
 }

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

 @FXML void searchMods() { page = 0; fetch(); }
 @FXML void previousPage() { if (page > 0) { page--; fetch(); } }
 @FXML void nextPage() { page++; fetch(); }

 // Separate from run() so browsing never gets blocked while something else is busy.
 private void fetch() {
  if (!editing || sort.getValue() == null) return;
  String facets = "[[\"project_type:mod\"],[\"versions:" + PackDraft.mc + "\"],[\"categories:" + PackDraft.loader.toLowerCase(Locale.ROOT) + "\"]"
    + (category.getSelectionModel().getSelectedIndex() > 0 ? ",[\"categories:" + category.getValue().toLowerCase(Locale.ROOT) + "\"]" : "") + "]";
  String path = "search?limit=20&offset=" + page * 20 + "&index=" + sort.getValue().toLowerCase(Locale.ROOT)
    + "&query=" + ModpackService.enc(query.getText()) + "&facets=" + ModpackService.enc(facets);
  int number = ++searchNumber;
  pageLabel.setText("Loading...");
  Thread t = new Thread(() -> {
   try {
    Object found = ModpackService.get(path);
    Platform.runLater(() -> {
     if (number != searchNumber) return;
     long pages = Math.max(1, (Json.longValue(Json.get(found, "total_hits"), 0) + 19) / 20);
     pageLabel.setText("Page " + (page + 1) + " of " + pages);
     results.getChildren().setAll(Json.array(Json.get(found, "hits")).stream().map(this::row).toList());
     scroll.setVvalue(0);
    });
   } catch (Exception e) { Platform.runLater(() -> pageLabel.setText("Couldn't reach Modrinth")); }
  });
  t.setDaemon(true); t.start();
 }

 private javafx.scene.Node row(Object hit) {
  String id = Json.string(Json.get(hit, "project_id"), ""), title = Json.string(Json.get(hit, "title"), "");
  String icon = Json.string(Json.get(hit, "icon_url"), "");
  var picture = new javafx.scene.image.ImageView();
  picture.setFitWidth(48); picture.setFitHeight(48);
  picture.setPreserveRatio(true);
  Images.load(icon, 96, picture::setImage);
  Label heading = new Label(title + "   " + String.format("%,d", Json.longValue(Json.get(hit, "downloads"), 0)) + " downloads");
  Label about = new Label(Json.string(Json.get(hit, "description"), ""));
  about.setWrapText(true);
  VBox text = new VBox(4, heading, about);
  text.setMinWidth(0);
  javafx.scene.layout.HBox.setHgrow(text, javafx.scene.layout.Priority.ALWAYS);
  Button add = new Button(PackDraft.mods.containsKey(id) ? "Added" : "Add");
  add.getStyleClass().add("primary");
  add.setMinWidth(70);
  add.setDisable(PackDraft.mods.containsKey(id));
  add.setOnAction(e -> {
   boolean dependencies = auto.isSelected();
   var copy = new LinkedHashMap<>(PackDraft.mods);
   run("Adding " + title, () -> {
    PackDraft.resolve(id, dependencies, copy);
    return () -> { PackDraft.mods.putAll(copy); add.setText("Added"); add.setDisable(true); refresh(); };
   });
  });
  var line = new javafx.scene.layout.HBox(12, picture, text, add);
  line.getStyleClass().add("mod-row");
  line.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
  return line;
 }

 @FXML void remove() {
  var mod = chosen.getSelectionModel().getSelectedItem();
  if (mod != null) { PackDraft.mods.remove(mod.project()); refresh(); fetch(); }
 }
 @FXML void updateAll() {
  var ids = List.copyOf(PackDraft.mods.keySet());
  run("Updating mods", () -> {
   var fresh = new LinkedHashMap<String, PackDraft.Mod>();
   for (String id : ids) {
    if (id.startsWith("http")) fresh.put(id, PackDraft.mods.get(id));
    else PackDraft.resolve(id, true, fresh);
   }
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
  var picked = new FileChooser().showOpenMultipleDialog(editor.getScene().getWindow());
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
  var file = packChooser().showSaveDialog(editor.getScene().getWindow());
  if (file == null) return;
  run("Exporting", () -> { PackDraft.export(file.toPath()); return () -> GameService.status.set("Pack exported"); });
 }
 @FXML void importPack() {
  var chooser = new FileChooser();
  chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Modpacks", "*.venompack", "*.mrpack"));
  var file = chooser.showOpenDialog(start.getScene().getWindow());
  if (file == null) return;
  run("Importing", () -> {
   if (file.getName().toLowerCase(Locale.ROOT).endsWith(".mrpack")) PackDraft.loadMrpack(file.toPath());
   else PackDraft.load(file.toPath());
   return () -> { problems.getItems().clear(); open(); };
  });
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
