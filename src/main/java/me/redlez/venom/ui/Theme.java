package me.redlez.venom.ui;

import me.redlez.venom.game.GameService;
import javafx.collections.ObservableList;

/** The two looks. Blocks is the default; Ember is the rounded one with tabs along the top. */
public final class Theme {
 static boolean ember() { return "ember".equals(GameService.prefs.get("theme", "blocks")); }
 static void choose(boolean ember) { GameService.prefs.put("theme", ember ? "ember" : "blocks"); }

 /** Ember is layered over the base stylesheet, so it only says what differs. */
 public static void style(ObservableList<String> sheets) {
  sheets.setAll(css("venom"));
  if (ember()) sheets.add(css("ember"));
 }
 private static String css(String name) { return Theme.class.getResource("/me/redlez/venom/css/" + name + ".css").toExternalForm(); }
}
