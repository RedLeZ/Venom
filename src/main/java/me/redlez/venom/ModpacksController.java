package me.redlez.venom;

import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.image.*;
import javafx.scene.layout.*;
import me.redlez.dragonruntime.internal.Json;
import java.util.*;
import java.util.concurrent.Callable;
import java.util.function.Consumer;

public class ModpacksController {
 @FXML private TextField query;
 @FXML private ComboBox<String> version, loader, category, sort;
 @FXML private TilePane grid;
 @FXML private VBox browse, detail;
 @FXML private FlowPane shots;
 @FXML private Label packName, status;
 @FXML private Button installButton, playButton;
 @FXML private TextArea description, changelog;
 @FXML private ListView<String> mods, versions;
 private List<Object> releases = List.of();
 private String projectId;
 private int searchNumber;

 @FXML void initialize() {
  fill(version, "Any version", "1.21.8", "1.21.1", "1.20.1", "1.19.2", "1.18.2", "1.16.5", "1.12.2");
  fill(loader, "Any loader", "Fabric", "Forge", "Quilt", "NeoForge");
  fill(category, "Any category", "Adventure", "Technology", "Magic", "Optimization");
  fill(sort, "Downloads", "Updated", "Newest");
  status.textProperty().bind(GameService.status);
  installButton.disableProperty().bind(GameService.busy);
  GameService.busy.addListener(new javafx.beans.value.WeakChangeListener<>(busyListener));
  versions.getSelectionModel().selectedIndexProperty().addListener((o, a, i) -> {
   if (i.intValue() >= 0) changelog.setText(Json.string(Json.get(releases.get(i.intValue()), "changelog"), ""));
  });
  search();
 }
 private final javafx.beans.value.ChangeListener<Boolean> busyListener = (o, a, b) -> refresh();
 private void fill(ComboBox<String> box, String... items) { box.getItems().setAll(items); box.getSelectionModel().selectFirst(); }

 private <T> void load(Callable<T> work, Consumer<T> done) {
  Thread t = new Thread(() -> {
   try { T result = work.call(); Platform.runLater(() -> done.accept(result)); }
   catch (Exception e) { Platform.runLater(() -> GameService.status.set("Couldn't reach Modrinth: " + e.getMessage())); }
  });
  t.setDaemon(true); t.start();
 }

 @FXML void search() {
  if (sort.getValue() == null) return;
  var facets = new StringBuilder("[[\"project_type:modpack\"]");
  if (version.getSelectionModel().getSelectedIndex() > 0) facets.append(",[\"versions:" + version.getValue() + "\"]");
  for (var box : List.of(loader, category))
   if (box.getSelectionModel().getSelectedIndex() > 0) facets.append(",[\"categories:" + box.getValue().toLowerCase(Locale.ROOT) + "\"]");
  String path = "search?limit=24&index=" + sort.getValue().toLowerCase(Locale.ROOT)
    + "&query=" + ModpackService.enc(query.getText()) + "&facets=" + ModpackService.enc(facets + "]");
  int number = ++searchNumber;
  load(() -> Json.array(Json.get(ModpackService.get(path), "hits")), hits -> {
   if (number != searchNumber) return;
   grid.getChildren().clear();
   for (Object hit : hits) {
    String title = Json.string(Json.get(hit, "title"), ""), icon = Json.string(Json.get(hit, "icon_url"), "");
    Button card = new Button(title + "\nby " + Json.string(Json.get(hit, "author"), ""));
    card.getStyleClass().add("pack");
    card.setContentDisplay(ContentDisplay.TOP);
    if (!icon.isBlank()) card.setGraphic(new ImageView(new Image(icon, 64, 64, true, true, true)));
    card.setOnAction(e -> open(Json.string(Json.get(hit, "project_id"), ""), title));
    grid.getChildren().add(card);
   }
  });
 }

 private void open(String id, String title) {
  projectId = id; releases = List.of();
  packName.setText(title); description.clear(); changelog.clear(); shots.getChildren().clear(); versions.getItems().clear();
  detail.setVisible(true); browse.setVisible(false);
  refresh();
  load(() -> ModpackService.get("project/" + id), project -> {
   if (!id.equals(projectId)) return;
   description.setText(Json.string(Json.get(project, "body"), ""));
   for (Object shot : Json.array(Json.get(project, "gallery")))
    shots.getChildren().add(new ImageView(new Image(Json.string(Json.get(shot, "url"), ""), 320, 0, true, true, true)));
  });
  load(() -> Json.array(ModpackService.get("project/" + id + "/version")), list -> {
   if (!id.equals(projectId)) return;
   releases = list;
   for (Object r : list) versions.getItems().add(Json.string(Json.get(r, "name"), "") + "  |  "
     + Json.array(Json.get(r, "game_versions")) + " " + Json.array(Json.get(r, "loaders")));
   versions.getSelectionModel().selectFirst();
  });
 }

 private void refresh() {
  if (projectId == null) return;
  Properties info = ModpackService.installed(projectId);
  playButton.setDisable(info == null || GameService.busy.get());
  mods.getItems().setAll(info == null ? new String[0] : info.getProperty("files", "").split("\n"));
 }
 @FXML void back() { detail.setVisible(false); browse.setVisible(true); }
 @FXML void install() {
  int i = versions.getSelectionModel().getSelectedIndex();
  if (i >= 0) ModpackService.install(projectId, releases.get(i));
 }
 @FXML void play() {
  Properties info = ModpackService.installed(projectId);
  if (info != null) GameService.play(info.getProperty("mc"), info.getProperty("loader"), info.getProperty("loaderVersion"),
    ModpackService.instance(projectId), () -> {});
 }
}
