package me.redlez.venom.ui;

import javafx.fxml.*;
import javafx.scene.*;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.*;

import javafx.scene.input.MouseEvent;

public final class WindowResizer {
 private static boolean left, right, top, bottom;
 public static void attach(Stage s) {
  Scene sc = s.getScene();
  sc.addEventFilter(MouseEvent.MOUSE_MOVED, e -> {
   if (!s.isResizable()) { left = right = top = bottom = false; sc.setCursor(Cursor.DEFAULT); return; }
   left = e.getSceneX() < 6; right = e.getSceneX() > sc.getWidth() - 6;
   top = e.getSceneY() < 6; bottom = e.getSceneY() > sc.getHeight() - 6;
   String dir = (top ? "N" : bottom ? "S" : "") + (left ? "W" : right ? "E" : "");
   sc.setCursor(dir.isEmpty() ? Cursor.DEFAULT : Cursor.cursor(dir + "_RESIZE"));
  });
  sc.addEventFilter(MouseEvent.MOUSE_DRAGGED, e -> {
   if (!(left || right || top || bottom)) return;
   if (right) s.setWidth(Math.max(s.getMinWidth(), e.getScreenX() - s.getX()));
   if (bottom) s.setHeight(Math.max(s.getMinHeight(), e.getScreenY() - s.getY()));
   if (left) { double w = s.getX() + s.getWidth() - e.getScreenX(); if (w >= s.getMinWidth()) { s.setX(e.getScreenX()); s.setWidth(w); } }
   if (top) { double h = s.getY() + s.getHeight() - e.getScreenY(); if (h >= s.getMinHeight()) { s.setY(e.getScreenY()); s.setHeight(h); } }
   e.consume();
  });
 }
}
