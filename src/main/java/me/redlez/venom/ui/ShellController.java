package me.redlez.venom.ui;

import me.redlez.venom.integration.DiscordPresence;
import me.redlez.venom.friends.FriendService;
import me.redlez.venom.game.GameService;
import me.redlez.venom.integration.UpdateChecker;

import javafx.fxml.*;
import javafx.scene.*;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.*;

import javafx.event.ActionEvent;
import javafx.scene.input.MouseEvent;
import javafx.geometry.Rectangle2D;

public class ShellController {
 public static ShellController instance;
 @FXML private VBox sidebar, account;
 @FXML private HBox tabs, topAccount, footer;
 @FXML private Label signedInAs;
 @FXML private Button logoutButton;
 private final Button profile = new Button();
 private final java.util.List<Button> nav = new java.util.ArrayList<>();
 private boolean inside; // past the sign-in screen
 @FXML private Region spacer;
 @FXML private Button maximizeButton;
 @FXML private Button update;
 @FXML private Label status;
 @FXML private ProgressBar bar;
 @FXML private StackPane content;
 @FXML private Label user;
 private double dx, dy;
 private Rectangle2D restore;

 @FXML void initialize() { instance = this;
  profile.getStyleClass().add("link");
  profile.setTooltip(new Tooltip("Edit profile"));
  var gear = new javafx.scene.shape.SVGPath();
  gear.setContent("M13.77 6.35 L15.90 6.75 L15.90 9.25 L13.77 9.65 L13.25 10.91 L14.47 12.70 L12.70 14.47 L10.91 13.25 L9.65 13.77 L9.25 15.90 L6.75 15.90 L6.35 13.77 L5.09 13.25 L3.30 14.47 L1.53 12.70 L2.75 10.91 L2.23 9.65 L0.10 9.25 L0.10 6.75 L2.23 6.35 L2.75 5.09 L1.53 3.30 L3.30 1.53 L5.09 2.75 L6.35 2.23 L6.75 0.10 L9.25 0.10 L9.65 2.23 L10.91 2.75 L12.70 1.53 L14.47 3.30 L13.25 5.09 Z M5.4 8 a2.6 2.6 0 1 0 5.2 0 a2.6 2.6 0 1 0 -5.2 0 Z");
  gear.setFillRule(javafx.scene.shape.FillRule.EVEN_ODD);
  gear.fillProperty().bind(profile.textFillProperty()); // follows the theme's link colour
  profile.setGraphic(gear);
  profile.setMinWidth(Region.USE_PREF_SIZE);
  profile.setOnAction(e -> { nav.forEach(n -> n.getStyleClass().remove("active")); show("Profile"); });
  for (Node n : sidebar.getChildren()) if (n instanceof Button b && b.getUserData() != null) nav.add(b);
  UpdateChecker.latest.addListener((o, a, v) -> {
   update.setText("Update " + v);
   update.setVisible(true); update.setManaged(true);
  });
  if (!UpdateChecker.latest.get().isEmpty()) {
   update.setText("Update " + UpdateChecker.latest.get());
   update.setVisible(true); update.setManaged(true);
  }
  UpdateChecker.start();
  status.textProperty().bind(GameService.status);
  status.textProperty().addListener((o, a, text) -> {
   status.getStyleClass().remove("running");
   if ("Minecraft is running".equals(text)) status.getStyleClass().add("running");
  });
  bar.progressProperty().bind(GameService.progress);
  bar.visibleProperty().bind(GameService.busy);
  update.disableProperty().bind(GameService.busy);
  DiscordPresence.browsing("Signing in");
  showLogin(); }

 public void signedIn(String name) {
  user.setText(name); GameService.username = name;
  GameService.prefs.put("username", name);
  loggedIn(true);
  FriendService.start();
  resize(1100, 700, 900, 600);
  open(nav.get(0));
 }
 void rename(String name) {
  user.setText(name); GameService.username = name;
  GameService.prefs.put("username", name);
 }
 @FXML void openUpdate() { UpdateChecker.update(); }
 void openPage(String page) {
  nav.stream().filter(n -> page.equals(n.getUserData())).findFirst().ifPresent(this::open);
 }
 void goHome() { open(nav.get(0)); }

 /** Swaps stylesheets and moves the navigation, without reloading the page you're on. */
 void applyTheme() {
  Theme.style(content.getScene().getStylesheets());
  arrange();
 }

 /** Blocks keeps the navigation down the side; Ember puts it in the title bar. */
 private void arrange() {
  boolean ember = Theme.ember();
  sidebar.getChildren().removeAll(nav);
  tabs.getChildren().clear();
  if (ember) tabs.getChildren().setAll(nav);
  else sidebar.getChildren().addAll(0, nav);

  topAccount.getChildren().clear();
  account.getChildren().clear();
  if (ember) topAccount.getChildren().setAll(user, profile, logoutButton);
  else account.getChildren().setAll(signedInAs, new HBox(6, user, profile), logoutButton);

  // The update button lives at the bottom of the sidebar, or the right of the status bar.
  sidebar.getChildren().remove(update);
  footer.getChildren().remove(update);
  if (ember) footer.getChildren().add(update);
  else sidebar.getChildren().add(sidebar.getChildren().indexOf(account), update);

  show(sidebar, inside && !ember);
  show(tabs, inside && ember);
  show(topAccount, inside && ember);
 }
 private static void show(Node node, boolean on) { node.setVisible(on); node.setManaged(on); }
 @FXML void logout() {
  FriendService.signOut();
  GameService.prefs.remove("username");
  showLogin();
  DiscordPresence.browsing("Signing in");
  resize(420, 460, 420, 460);
 }
 private void showLogin() { loggedIn(false); show("Login"); }
 private void loggedIn(boolean in) {
  inside = in;
  arrange();
  spacer.setVisible(!in); spacer.setManaged(!in);
  maximizeButton.setVisible(in); maximizeButton.setManaged(in);
 }
 private void resize(double width, double height, double minWidth, double minHeight) {
  if (content.getScene() == null || content.getScene().getWindow() == null) return;
  Stage s = stage();
  restore = null;
  s.setResizable(width > 500);
  s.setMinWidth(minWidth); s.setMinHeight(minHeight);
  s.setWidth(width); s.setHeight(height);
  s.centerOnScreen();
 }
 @FXML void navigate(ActionEvent e) { open((Button) e.getSource()); }
 private void open(Button b) {
  nav.forEach(n -> n.getStyleClass().remove("active"));
  b.getStyleClass().add("active");
  show((String) b.getUserData());
  DiscordPresence.browsing(switch ((String) b.getUserData()) {
   case "Home" -> "Choosing a version";
   case "Modpacks" -> "Browsing modpacks";
   case "Maker" -> "Building a modpack";
   default -> "In the menus";
  });
 }
 private void show(String page) {
  try {
   Parent view = FXMLLoader.load(getClass().getResource("/me/redlez/venom/fxml/" + page + (page.equals("Home") && Theme.ember() ? "Ember" : "") + ".fxml"));
   content.getChildren().setAll(view);
   var fade = new javafx.animation.FadeTransition(javafx.util.Duration.millis(160), view);
   fade.setFromValue(0); fade.setToValue(1); fade.play();
  } catch (java.io.IOException ex) { throw new java.io.UncheckedIOException(ex); }
 }
 private Stage stage() { return (Stage) content.getScene().getWindow(); }
 @FXML void press(MouseEvent e) { dx = e.getSceneX(); dy = e.getSceneY(); }
 @FXML void drag(MouseEvent e) { if (restore == null) { stage().setX(e.getScreenX() - dx); stage().setY(e.getScreenY() - dy); } }
 @FXML void minimize() { stage().setIconified(true); }
 @FXML void close() { stage().close(); }
 @FXML void maximize() {
  Stage s = stage();
  Rectangle2D r = restore;
  if (r == null) {
   restore = new Rectangle2D(s.getX(), s.getY(), s.getWidth(), s.getHeight());
   r = Screen.getScreensForRectangle(s.getX(), s.getY(), s.getWidth(), s.getHeight()).get(0).getVisualBounds();
  } else restore = null;
  s.setX(r.getMinX()); s.setY(r.getMinY()); s.setWidth(r.getWidth()); s.setHeight(r.getHeight());
 }
}