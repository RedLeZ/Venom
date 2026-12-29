package me.redlez.venom.ui;

import javafx.scene.*;
import javafx.scene.image.*;
import javafx.scene.paint.*;
import javafx.scene.shape.*;
import javafx.scene.transform.Rotate;

/** A 3D player wearing a 64x64 skin. Drag to turn it. */
final class SkinViewer {
 private final Group model = new Group();
 private final Rotate turn = new Rotate(25, Rotate.Y_AXIS), tilt = new Rotate(-10, Rotate.X_AXIS);
 final SubScene view;
 private double x, y;

 SkinViewer(double width, double height) {
  model.getTransforms().addAll(tilt, turn);
  var camera = new PerspectiveCamera(true);
  camera.setTranslateZ(-80);
  view = new SubScene(new Group(model, new AmbientLight(Color.WHITE)), width, height, true, SceneAntialiasing.BALANCED);
  view.setCamera(camera);
  view.setOnMousePressed(e -> { x = e.getSceneX(); y = e.getSceneY(); });
  view.setOnMouseDragged(e -> {
   turn.setAngle(turn.getAngle() - (e.getSceneX() - x) * 0.6);
   tilt.setAngle(Math.max(-40, Math.min(40, tilt.getAngle() + (e.getSceneY() - y) * 0.3)));
   x = e.getSceneX(); y = e.getSceneY();
  });
 }

 /** A null image shows a plain grey figure. */
 void show(Image skin, boolean slim) {
  var material = new PhongMaterial(Color.WHITE);
  material.setDiffuseMap(skin == null ? grey() : sharpen(skin));
  model.getChildren().clear();
  int arm = slim ? 3 : 4;
  double side = 4 + arm / 2.0;
  // The base layer first, then the hat, jacket, sleeves and trousers over it.
  add(material, 0, -16, 8, 8, 8, 0, 0, 0);
  add(material, 0, -8, 8, 12, 4, 16, 16, 0);
  add(material, -side, -8, arm, 12, 4, 40, 16, 0);
  add(material, side, -8, arm, 12, 4, 32, 48, 0);
  add(material, -2, 4, 4, 12, 4, 0, 16, 0);
  add(material, 2, 4, 4, 12, 4, 16, 48, 0);
  if (skin == null) return;
  add(material, 0, -16, 8, 8, 8, 32, 0, 0.5);
  add(material, 0, -8, 8, 12, 4, 16, 32, 0.25);
  add(material, -side, -8, arm, 12, 4, 40, 32, 0.25);
  add(material, side, -8, arm, 12, 4, 48, 48, 0.25);
  add(material, -2, 4, 4, 12, 4, 0, 32, 0.25);
  add(material, 2, 4, 4, 12, 4, 0, 48, 0.25);
 }

 /** One box. Its faces are cut from the skin starting at u,v; grow makes an outer layer. */
 private void add(PhongMaterial material, double cx, double top, int w, int h, int d, int u, int v, double grow) {
  float x0 = (float) (cx - w / 2.0 - grow), x1 = (float) (cx + w / 2.0 + grow);
  float y0 = (float) (top - grow), y1 = (float) (top + h + grow);
  float z0 = (float) (-d / 2.0 - grow), z1 = (float) (d / 2.0 + grow);
  face(material, u + d, v + d, w, h, x0,y0,z0, x1,y0,z0, x1,y1,z0, x0,y1,z0);             // front
  face(material, u + 2 * d + w, v + d, w, h, x1,y0,z1, x0,y0,z1, x0,y1,z1, x1,y1,z1);     // back
  face(material, u, v + d, d, h, x0,y0,z1, x0,y0,z0, x0,y1,z0, x0,y1,z1);                 // right
  face(material, u + d + w, v + d, d, h, x1,y0,z0, x1,y0,z1, x1,y1,z1, x1,y1,z0);         // left
  face(material, u + d, v, w, d, x0,y0,z1, x1,y0,z1, x1,y0,z0, x0,y0,z0);                 // top
  face(material, u + d + w, v, w, d, x0,y1,z0, x1,y1,z0, x1,y1,z1, x0,y1,z1);             // bottom
 }

 private void face(PhongMaterial material, int u, int v, int w, int h, float... corners) {
  var mesh = new TriangleMesh();
  mesh.getPoints().addAll(corners);
  float a = u / 64f, b = v / 64f, c = (u + w) / 64f, e = (v + h) / 64f;
  mesh.getTexCoords().addAll(a, b, c, b, c, e, a, e);
  mesh.getFaces().addAll(0, 0, 1, 1, 2, 2, 0, 0, 2, 2, 3, 3);
  var view = new MeshView(mesh);
  view.setMaterial(material);
  view.setCullFace(CullFace.NONE);
  model.getChildren().add(view);
 }

 /** Scales up pixel by pixel, so the texture doesn't blur. */
 private static Image sharpen(Image skin) {
  var out = new WritableImage(512, 512);
  var read = skin.getPixelReader();
  var write = out.getPixelWriter();
  for (int y = 0; y < 512; y++)
   for (int x = 0; x < 512; x++) write.setArgb(x, y, read.getArgb(x / 8, y / 8));
  return out;
 }

 private static Image grey() {
  var out = new WritableImage(1, 1);
  out.getPixelWriter().setColor(0, 0, Color.GRAY);
  return out;
 }
}
