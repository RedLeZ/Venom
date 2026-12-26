package me.redlez.venom.ui;

import me.redlez.venom.friends.Friend;
import me.redlez.venom.friends.FriendService;

import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.image.*;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;

/** One row: face, name, what they're doing and a green or red dot. */
final class FriendCell extends ListCell<Friend> {
 private static final Image FACE = new Image(FriendCell.class.getResource("/me/redlez/venom/img/steve.png").toExternalForm());
 private final Label name = new Label(), detail = new Label();
 private final ImageView face = new ImageView(FACE);
 private final Circle dot = new Circle(6);
 private final HBox row;

 FriendCell() {
  getStyleClass().add("friend-cell");
  face.setFitWidth(40); face.setFitHeight(40);
  name.setStyle("-fx-font-size: 15px; -fx-font-weight: bold;");
  detail.getStyleClass().add("muted");
  var space = new Region();
  HBox.setHgrow(space, Priority.ALWAYS);
  row = new HBox(12, face, new VBox(2, name, detail), space, dot);
  row.setAlignment(Pos.CENTER_LEFT);
  row.getStyleClass().add("friend-box");
 }

 @Override protected void updateItem(Friend friend, boolean empty) {
  super.updateItem(friend, empty);
  setText(null);
  if (empty || friend == null) { setGraphic(null); return; }
  String code = friend.code().substring(5, 11);
  String shown = friend.name().isBlank() ? "Unknown player" : friend.name();
  name.setText(shown);
  boolean accepted = friend.state() == Friend.State.FRIEND;
  String status = accepted ? FriendService.presence.getOrDefault(friend.key(), "offline")
    : friend.state() == Friend.State.INCOMING ? "wants to be your friend" : "request sent";
  detail.setText(status + "  \u00b7  " + code);
  dot.setVisible(accepted);
  dot.setFill(Color.web(status.equals("offline") ? "#e5484d" : "#3fb950"));
  setGraphic(row);
 }
}
