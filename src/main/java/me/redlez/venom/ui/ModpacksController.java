package me.redlez.venom.ui;

import me.redlez.venom.game.GameService;
import me.redlez.venom.pack.ModpackService;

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
 @FXML private ComboBox<String> version, category, sort;
 @FXML private Pane rail;
 @FXML private ScrollPane scroll;
 @FXML private Button previousButton, nextButton;
 @FXML private Label pageLabel;
 private String loaderFilter = "";
 private int page;
 static String[] pending; // {id, title} picked on the Home page
 @FXML private TilePane grid;
 @FXML private VBox browse, detail;
 @FXML private FlowPane shots;
 @FXML private Label packName;
 @FXML private Button installButton, playButton;
 @FXML private TextArea description, changelog;
 @FXML private ListView<String> mods, versions;
 private List<Object> releases = List.of();
 private String projectId;
 private int searchNumber;

 @FXML void initialize() {
  fill(version, "Any version", "1.21.8", "1.21.1", "1.20.1", "1.19.2", "1.18.2", "1.16.5", "1.12.2");
  fill(category, "Any category", "Adventure", "Technology", "Magic", "Optimization");
  fill(sort, "Downloads", "Updated", "Newest");
  installButton.disableProperty().bind(GameService.busy);
  GameService.busy.addListener(new javafx.beans.value.WeakChangeListener<>(busyListener));
  versions.getSelectionModel().selectedIndexProperty().addListener((o, a, i) -> {
   if (i.intValue() >= 0) changelog.setText(Json.string(Json.get(releases.get(i.intValue()), "changelog"), ""));
  });
  if (Theme.ember()) standRail();
  loadLoaderIcons();
  search();
  if (pending != null) { open(pending[0], pending[1]); pending = null; }
 }
 private final javafx.beans.value.ChangeListener<Boolean> busyListener = (o, a, b) -> refresh();
 /** Ember stands the loader filters in a column beside the results, icon above name. */
 private void standRail() {
  var page = (VBox) rail.getParent();
  var results = (javafx.scene.Node) page.getChildren().get(page.getChildren().indexOf(rail) + 1);
  var column = new VBox(8);
  column.getStyleClass().add("rail-column");
  column.getChildren().setAll(rail.getChildren());
  for (var node : column.getChildren()) {
   Button button = (Button) node;
   button.setContentDisplay(ContentDisplay.TOP);
   button.setMaxWidth(Double.MAX_VALUE);
   if (button.getText().startsWith("All")) button.setText("All");
  }
  var row = new HBox(14, column);
  VBox.setVgrow(row, Priority.ALWAYS);
  page.getChildren().set(page.getChildren().indexOf(rail), row);
  page.getChildren().remove(results);
  HBox.setHgrow(results, Priority.ALWAYS);
  row.getChildren().add(results);
  rail = column;
 }
 /** Uses the loader icons Modrinth publishes; the names stay if they can't be loaded. */
 private void loadLoaderIcons() {
  load(() -> Json.array(ModpackService.get("tag/loader")), tags -> {
   for (var node : rail.getChildren()) {
    Button button = (Button) node;
    for (Object tag : tags) {
     if (!Json.string(Json.get(tag, "name"), "").equals(button.getUserData())) continue;
     Image icon = Images.svg(Json.string(Json.get(tag, "icon"), ""), 48);
     if (icon == null) continue;
     ImageView view = new ImageView(icon);
     view.setFitWidth(16); view.setFitHeight(16);
     button.setGraphic(view);
    }
   }
  });
 }
 private void fill(ComboBox<String> box, String... items) { box.getItems().setAll(items); box.getSelectionModel().selectFirst(); }

 private <T> void load(Callable<T> work, Consumer<T> done) {
  Thread t = new Thread(() -> {
   try { T result = work.call(); Platform.runLater(() -> done.accept(result)); }
   catch (Exception e) { Platform.runLater(() -> GameService.status.set("Couldn't reach Modrinth: " + e.getMessage())); }
  });
  t.setDaemon(true); t.start();
 }

 @FXML void search() { page = 0; fetch(); }
 @FXML void previousPage() { page--; fetch(); }
 @FXML void nextPage() { page++; fetch(); }
 @FXML void pickLoader(javafx.event.ActionEvent e) {
  Button picked = (Button) e.getSource();
  rail.getChildren().forEach(n -> n.getStyleClass().remove("active"));
  picked.getStyleClass().add("active");
  loaderFilter = (String) picked.getUserData();
  back(); search();
 }

 private void fetch() {
  if (sort.getValue() == null) return;
  var facets = new StringBuilder("[[\"project_type:modpack\"]");
  if (version.getSelectionModel().getSelectedIndex() > 0) facets.append(",[\"versions:" + version.getValue() + "\"]");
  if (category.getSelectionModel().getSelectedIndex() > 0) facets.append(",[\"categories:" + category.getValue().toLowerCase(Locale.ROOT) + "\"]");
  if (!loaderFilter.isEmpty()) facets.append(",[\"categories:" + loaderFilter + "\"]");
  String path = "search?limit=24&offset=" + page * 24 + "&index=" + sort.getValue().toLowerCase(Locale.ROOT)
    + "&query=" + ModpackService.enc(query.getText()) + "&facets=" + ModpackService.enc(facets + "]");
  int number = ++searchNumber;
  previousButton.setDisable(true); nextButton.setDisable(true); pageLabel.setText("Loading...");
  load(() -> ModpackService.get(path), result -> {
   if (number != searchNumber) return;
   int pages = (int) Math.max(1, (Json.longValue(Json.get(result, "total_hits"), 0) + 23) / 24);
   pageLabel.setText("Page " + (page + 1) + " of " + pages);
   previousButton.setDisable(page == 0);
   nextButton.setDisable(page + 1 >= pages);
   grid.getChildren().setAll(Json.array(Json.get(result, "hits")).stream().map(this::card).toList());
   scroll.setVvalue(0);
  });
 }

 private javafx.scene.Node card(Object hit) {
  String id = Json.string(Json.get(hit, "project_id"), ""), title = Json.string(Json.get(hit, "title"), "");
  String art = Json.string(Json.get(hit, "featured_gallery"), Json.string(Json.get(hit, "icon_url"), ""));
  Region picture = new Region();
  boolean gallery = !Json.string(Json.get(hit, "featured_gallery"), "").isBlank();
  // Screenshots fill the card; icons are shown whole.
  Images.load(art, 440, image -> picture.setBackground(new Background(new BackgroundImage(image,
    BackgroundRepeat.NO_REPEAT, BackgroundRepeat.NO_REPEAT, BackgroundPosition.CENTER,
    new BackgroundSize(BackgroundSize.AUTO, BackgroundSize.AUTO, false, false, !gallery, gallery)))));
  Label name = new Label(title);
  name.getStyleClass().add("card-name");
  name.setMaxWidth(Double.MAX_VALUE);
  StackPane.setAlignment(name, javafx.geometry.Pos.BOTTOM_CENTER);

  Label about = new Label(Json.string(Json.get(hit, "description"), ""));
  about.setWrapText(true);
  VBox.setVgrow(about, Priority.ALWAYS);
  about.setMaxHeight(Double.MAX_VALUE);
  boolean ready = ModpackService.installed(id) != null;
  Button main = new Button(ready ? "Play" : "Install"), info = new Button("Info");
  main.getStyleClass().add("primary");
  main.disableProperty().bind(GameService.busy);
  info.setOnAction(e -> open(id, title));
  main.setOnAction(e -> {
   projectId = id;
   if (ready) play();
   else load(() -> Json.array(ModpackService.get("project/" + id + "/version")), list -> {
    if (!list.isEmpty() && !GameService.busy.get()) ModpackService.install(id, list.get(0));
   });
  });
  VBox hover = new VBox(6, new Label(title), about, new javafx.scene.layout.HBox(8, main, info));
  hover.getStyleClass().add("hover");
  StackPane card = new StackPane(picture, name, hover);
  card.getStyleClass().add("tile");
  card.setPrefSize(220, 140);
  hover.visibleProperty().bind(card.hoverProperty());
  return card;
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
    Images.load(Json.string(Json.get(shot, "url"), ""), 320, image -> {
     if (id.equals(projectId)) shots.getChildren().add(new ImageView(image));
    });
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
  if (!GameService.busy.get() && detail.isVisible() == false) fetch();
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
