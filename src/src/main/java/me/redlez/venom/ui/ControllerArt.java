package me.redlez.venom.ui;

import me.redlez.venom.integration.GamepadInput;

import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.*;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.text.*;

/** Draws the gamepad on a 560x320 canvas. Button numbers follow GLFW. */
final class ControllerArt {
 private static final Color ACCENT = Color.web("#ff2b45"), PRESS = Color.web("#d8102a");

 static double[] position(boolean ps, int i) {
  double[] leftTop = {145, 130}, leftLow = {214, 200};
  double[] stick = ps ? leftLow : leftTop, pad = ps ? leftTop : leftLow;
  return switch (i) {
   case 0 -> new double[]{415, 161}; case 1 -> new double[]{446, 130}; case 2 -> new double[]{384, 130}; case 3 -> new double[]{415, 99};
   case 4 -> new double[]{150, 55}; case 5 -> new double[]{410, 55};
   case 6 -> new double[]{242, 122}; case 7 -> new double[]{318, 122}; case 8 -> new double[]{280, 94};
   case 9 -> stick; case 10 -> new double[]{346, 200};
   case 11 -> new double[]{pad[0], pad[1] - 24}; case 12 -> new double[]{pad[0] + 24, pad[1]};
   case 13 -> new double[]{pad[0], pad[1] + 24}; default -> new double[]{pad[0] - 24, pad[1]};
  };
 }

 static boolean hit(boolean ps, int i, double x, double y) {
  double[] p = position(ps, i);
  if (i == 4 || i == 5) return Math.abs(x - p[0]) <= 46 && Math.abs(y - p[1]) <= 11;
  double r = i == 9 || i == 10 ? 34 : i >= 11 ? 13 : i >= 6 && i <= 8 ? 14 : 16;
  return Math.hypot(x - p[0], y - p[1]) <= r;
 }

 static void draw(GraphicsContext g, boolean ps, GamepadInput.State state, int selected, double leftZone, double rightZone) {
  g.clearRect(0, 0, 560, 320);
  g.setTextAlign(TextAlignment.CENTER);
  g.setLineCap(StrokeLineCap.ROUND);
  boolean[] down = state == null ? new boolean[15] : state.buttons();
  Color top = Color.web(ps ? "#eceef2" : "#3b3d43"), bottom = Color.web(ps ? "#a9adb8" : "#141518");

  // triggers, filled by how far they're pulled
  for (int t = 0; t < 2; t++) {
   double value = state == null ? 0 : Math.max(0, Math.min(1, (state.axes()[4 + t] + 1) / 2));
   g.save(); mirror(g, t == 1);
   trigger(g); g.setFill(shade(Color.web("#45474e"), Color.web("#17181b"))); g.fill();
   g.clip(); g.setFill(PRESS); g.fillRect(120, 50 - 44 * value, 80, 44 * value);
   g.restore();
   g.setFill(Color.web("#e8e8ec")); g.setFont(Font.font("System", FontWeight.BOLD, 11));
   g.fillText(ps ? (t == 0 ? "L2" : "R2") : (t == 0 ? "LT" : "RT"), t == 0 ? 158 : 402, 26);
  }

  // bumpers sit behind the shell's top edge
  for (int b = 0; b < 2; b++) {
   g.save(); mirror(g, b == 1);
   bumper(g); g.setFill(down[4 + b] ? PRESS : shade(Color.web("#565961"), Color.web("#1d1e22"))); g.fill();
   if (selected == 4 + b) outline(g);
   g.restore();
  }

  // shell: drop shadow, gradient, rim light, grip shading
  g.save(); g.translate(0, 5); body(g); g.setFill(Color.web("#000000", .35)); g.fill(); g.restore();
  body(g); g.setFill(shade(top, bottom)); g.fill();
  g.save(); body(g); g.clip();
  for (double x : new double[]{95, 465}) glow(g, x, 275, 85, Color.web("#000000", ps ? .22 : .45));
  glow(g, 280, 70, 190, Color.web("#ffffff", ps ? .5 : .10));
  g.restore();
  body(g); g.setStroke(Color.web("#ffffff", ps ? .7 : .14)); g.setLineWidth(1.5); g.stroke();
  g.setStroke(PRESS); g.setLineWidth(3); g.strokeLine(252, 72, 308, 72);

  g.setFill(Color.web("#f4f4f6", ps ? 1 : .9)); g.setFont(Font.font("System", FontWeight.BOLD, 10));
  for (int b = 0; b < 2; b++) g.fillText(ps ? (b == 0 ? "L1" : "R1") : (b == 0 ? "LB" : "RB"), b == 0 ? 150 : 410, 56);

  dpad(g, position(ps, 11)[0], position(ps, 11)[1] + 24, down, selected);
  for (int i = 0; i < 4; i++) face(g, ps, i, position(ps, i), down[i], selected == i);
  for (int i = 6; i <= 8; i++) small(g, i, position(ps, i), down[i], selected == i);
  for (int s = 0; s < 2; s++)
   stick(g, position(ps, 9 + s), state, s, s == 0 ? leftZone : rightZone, down[9 + s], selected == 9 + s);
 }

 private static void stick(GraphicsContext g, double[] p, GamepadInput.State state, int s, double zone, boolean down, boolean selected) {
  double x = state == null ? 0 : state.axes()[s * 2], y = state == null ? 0 : state.axes()[s * 2 + 1];
  if (Math.hypot(x, y) < zone) { x = 0; y = 0; }
  disc(g, p[0], p[1], 35, Color.web("#08090a"), Color.web("#303238"));
  double cx = p[0] + x * 10, cy = p[1] + y * 10;
  disc(g, cx, cy + 2, 27, Color.web("#000000", .6), Color.web("#000000", .6));
  disc(g, cx, cy, 27, Color.web("#4b4e56"), Color.web("#17181b"));
  g.setStroke(Color.web("#ffffff", .18)); g.setLineWidth(2);
  for (int a = 0; a < 360; a += 15) {
   double c = Math.cos(Math.toRadians(a)), n = Math.sin(Math.toRadians(a));
   g.strokeLine(cx + c * 22, cy + n * 22, cx + c * 24.5, cy + n * 24.5);
  }
  disc(g, cx, cy, 18, down ? PRESS : Color.web("#141518"), down ? Color.web("#ff5266") : Color.web("#3a3c43"));
  g.setStroke(Color.web("#ffffff", .35)); g.setLineWidth(1); g.setLineDashes(3, 3);
  g.strokeOval(p[0] - 35 * zone, p[1] - 35 * zone, 70 * zone, 70 * zone);
  g.setLineDashes();
  if (selected) ring(g, p[0], p[1], 38);
 }

 private static void face(GraphicsContext g, boolean ps, int i, double[] p, boolean down, boolean selected) {
  String[] colors = ps ? new String[]{"#7fa8ff", "#ff6b78", "#e98bd0", "#4fd6b8"} : new String[]{"#68d34f", "#ff4b55", "#3fa9ff", "#ffcb2e"};
  double x = p[0], y = p[1] + (down ? 1.5 : 0);
  disc(g, p[0], p[1] + 2, 15.5, Color.web("#000000", .45), Color.web("#000000", .45));
  disc(g, x, y, 15, Color.web(down ? "#d8102a" : "#2b2d33"), Color.web(down ? "#ff5266" : "#0d0e10"));
  Color c = down ? Color.WHITE : Color.web(colors[i]);
  g.setStroke(c); g.setLineWidth(2.2);
  if (ps) {
   if (i == 0) { g.strokeLine(x - 5, y - 5, x + 5, y + 5); g.strokeLine(x - 5, y + 5, x + 5, y - 5); }
   else if (i == 1) g.strokeOval(x - 6, y - 6, 12, 12);
   else if (i == 2) g.strokeRect(x - 5.5, y - 5.5, 11, 11);
   else g.strokePolygon(new double[]{x, x + 6.5, x - 6.5}, new double[]{y - 7, y + 4.5, y + 4.5}, 3);
  } else {
   g.setFill(c); g.setFont(Font.font("System", FontWeight.BOLD, 15));
   g.fillText(new String[]{"A", "B", "X", "Y"}[i], x, y + 5.5);
  }
  if (selected) ring(g, p[0], p[1], 19);
 }

 private static void small(GraphicsContext g, int i, double[] p, boolean down, boolean selected) {
  double x = p[0], y = p[1], r = i == 8 ? 13 : 10;
  disc(g, x, y, r, Color.web(down ? "#d8102a" : "#3a3c43"), Color.web(down ? "#ff5266" : "#121316"));
  g.setStroke(Color.web("#e8e8ec")); g.setLineWidth(1.4);
  if (i == 6) { g.strokeRect(x - 5, y - 4, 7, 6); g.strokeRect(x - 2, y - 1, 7, 6); }
  else if (i == 7) for (int k = -1; k <= 1; k++) g.strokeLine(x - 4, y + k * 3.5, x + 4, y + k * 3.5);
  else { g.setStroke(ACCENT); g.strokePolyline(new double[]{x - 6, x, x + 6}, new double[]{y - 4, y + 5, y - 4}, 3); }
  if (selected) ring(g, x, y, r + 4);
 }

 private static void dpad(GraphicsContext g, double x, double y, boolean[] down, int selected) {
  disc(g, x, y, 40, Color.web("#000000", .30), Color.web("#000000", .12));
  g.setFill(Color.web("#000000", .5)); cross(g, x, y + 2); g.fill();
  g.setFill(shade(Color.web("#44464e"), Color.web("#15161a"))); cross(g, x, y); g.fill();
  int[][] dirs = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}};
  for (int d = 0; d < 4; d++) {
   double dx = dirs[d][0], dy = dirs[d][1], cx = x + dx * 24, cy = y + dy * 24;
   if (down[11 + d]) { g.setFill(PRESS); g.fillRoundRect(cx - 11, cy - 11, 22, 22, 6, 6); }
   g.setFill(Color.web("#e8e8ec", .8));
   g.fillPolygon(new double[]{cx + dx * 6, cx - dx * 2 - dy * 5, cx - dx * 2 + dy * 5},
     new double[]{cy + dy * 6, cy - dy * 2 + dx * 5, cy - dy * 2 - dx * 5}, 3);
   if (selected == 11 + d) ring(g, cx, cy, 14);
  }
 }

 private static void cross(GraphicsContext g, double x, double y) {
  g.beginPath();
  g.moveTo(x - 12, y - 36); g.lineTo(x + 12, y - 36); g.lineTo(x + 12, y - 12); g.lineTo(x + 36, y - 12);
  g.lineTo(x + 36, y + 12); g.lineTo(x + 12, y + 12); g.lineTo(x + 12, y + 36); g.lineTo(x - 12, y + 36);
  g.lineTo(x - 12, y + 12); g.lineTo(x - 36, y + 12); g.lineTo(x - 36, y - 12); g.lineTo(x - 12, y - 12);
  g.closePath();
 }

 private static void body(GraphicsContext g) {
  g.beginPath(); g.moveTo(280, 70);
  g.bezierCurveTo(245, 70, 225, 62, 190, 60); g.bezierCurveTo(140, 56, 104, 66, 88, 103);
  g.bezierCurveTo(66, 155, 40, 232, 50, 275); g.bezierCurveTo(60, 318, 103, 322, 128, 290);
  g.bezierCurveTo(152, 258, 170, 244, 205, 244); g.lineTo(355, 244);
  g.bezierCurveTo(390, 244, 408, 258, 432, 290); g.bezierCurveTo(457, 322, 500, 318, 510, 275);
  g.bezierCurveTo(520, 232, 494, 155, 472, 103); g.bezierCurveTo(456, 66, 420, 56, 370, 60);
  g.bezierCurveTo(335, 62, 315, 70, 280, 70); g.closePath();
 }

 private static void trigger(GraphicsContext g) {
  g.beginPath(); g.moveTo(130, 50); g.bezierCurveTo(132, 20, 143, 6, 166, 6);
  g.bezierCurveTo(182, 6, 188, 18, 188, 50); g.closePath();
 }

 private static void bumper(GraphicsContext g) {
  g.beginPath(); g.moveTo(100, 82); g.bezierCurveTo(106, 54, 132, 42, 168, 43);
  g.quadraticCurveTo(202, 44, 208, 54); g.lineTo(206, 70); g.lineTo(100, 90); g.closePath();
 }

 private static void mirror(GraphicsContext g, boolean on) { if (on) { g.translate(560, 0); g.scale(-1, 1); } }
 private static LinearGradient shade(Color a, Color b) {
  return new LinearGradient(0, 0, 0, 1, true, CycleMethod.NO_CYCLE, new Stop(0, a), new Stop(1, b));
 }
 private static void disc(GraphicsContext g, double x, double y, double r, Color a, Color b) {
  g.setFill(shade(a, b)); g.fillOval(x - r, y - r, r * 2, r * 2);
 }
 private static void glow(GraphicsContext g, double x, double y, double r, Color c) {
  g.setFill(new RadialGradient(0, 0, x, y, r, false, CycleMethod.NO_CYCLE, new Stop(0, c), new Stop(1, Color.TRANSPARENT)));
  g.fillOval(x - r, y - r, r * 2, r * 2);
 }
 private static void outline(GraphicsContext g) { g.setStroke(ACCENT); g.setLineWidth(3); g.stroke(); }
 private static void ring(GraphicsContext g, double x, double y, double r) {
  g.setStroke(ACCENT); g.setLineWidth(2.5); g.strokeOval(x - r, y - r, r * 2, r * 2);
 }
}
