package me.redlez.venom.ui;

import me.redlez.venom.friends.Friend;
import me.redlez.venom.friends.FriendService;

import javafx.collections.MapChangeListener;
import javafx.collections.WeakMapChangeListener;
import javafx.collections.transformation.FilteredList;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.input.*;

public class FriendsController {
 @FXML private ListView<Friend> list;
 @FXML private TextField code, myCode;
 @FXML private Button accept, remove, block;
 @FXML private Label status;
 @FXML private CheckBox hidden;
 // Kept in a field so the weak listener lasts as long as this page does.
 private final MapChangeListener<String, String> presenceChanged = change -> list.refresh();

 @FXML void initialize() {
  list.setItems(new FilteredList<>(FriendService.friends,
    f -> f.state() != Friend.State.REMOVED && f.state() != Friend.State.BLOCKED));
  list.setPlaceholder(new Label("No friends yet. Share your code or add someone."));
  list.setCellFactory(view -> new FriendCell());
  FriendService.presence.addListener(new WeakMapChangeListener<>(presenceChanged));
  hidden.setSelected(FriendService.appearOffline());
  hidden.setOnAction(e -> FriendService.appearOffline(hidden.isSelected()));
  myCode.textProperty().bind(FriendService.code);
  status.textProperty().bind(FriendService.status);
  var selected = list.getSelectionModel().selectedItemProperty();
  remove.disableProperty().bind(selected.isNull());
  block.disableProperty().bind(selected.isNull());
  accept.setDisable(true);
  selected.addListener((o, a, f) -> accept.setDisable(f == null || f.state() != Friend.State.INCOMING));
  FriendService.start();
 }
 @FXML void add() {
  run(() -> FriendService.add(code.getText()).whenComplete((done, error) -> {
   if (error == null) code.clear();
   // Shown a moment later: a dialog can't open from inside the timer that reports a failed search.
   else javafx.application.Platform.runLater(() -> new Alert(Alert.AlertType.WARNING, error.getMessage()).showAndWait());
  }));
 }
 @FXML void accept() { run(() -> FriendService.accept(list.getSelectionModel().getSelectedItem())); }
 @FXML void remove() { run(() -> FriendService.remove(list.getSelectionModel().getSelectedItem())); }
 @FXML void block() { run(() -> FriendService.block(list.getSelectionModel().getSelectedItem())); }
 @FXML void copy() {
  var content = new ClipboardContent();
  content.putString(myCode.getText());
  Clipboard.getSystemClipboard().setContent(content);
 }
 @FXML void showPhrase() {
  if (FriendService.phrase() == null) return;
  var box = new TextArea(FriendService.phrase());
  box.setEditable(false); box.setWrapText(true); box.setPrefRowCount(3);
  var alert = new Alert(Alert.AlertType.INFORMATION);
  alert.setTitle("Recovery phrase");
  alert.setHeaderText("Write these words down. Anyone who has them can use your account.");
  alert.getDialogPane().setContent(box);
  alert.showAndWait();
 }
 @FXML void restore() {
  var dialog = new TextInputDialog();
  dialog.setTitle("Restore account");
  dialog.setHeaderText("This replaces the account on this PC. Back up its phrase first.");
  dialog.setContentText("12 words:");
  dialog.showAndWait().ifPresent(words -> run(() -> FriendService.restore(words)));
 }
 private void run(Runnable action) {
  try { action.run(); }
  catch (IllegalArgumentException e) {
   new Alert(Alert.AlertType.WARNING, e.getMessage()).showAndWait();
  }
 }
}
