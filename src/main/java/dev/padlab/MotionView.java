package dev.padlab;

import javafx.geometry.VPos;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.TextAlignment;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Draws the controller as a 3D slab turned to its estimated orientation, seen from
 * behind and above, the way you hold it. The top face carries the two sticks and an
 * arrow pointing away from you, so pitch, roll and yaw are easy to tell apart.
 */
public final class MotionView {

    public static final double W = 320, H = 190;

    private static final Color BG = Color.web("#0d1117");
    private static final Color TOP = Color.web("#2f81f7");
    private static final Color SIDE = Color.web("#30363d");
    private static final Color EDGE = Color.web("#484f58");
    private static final Color MARK = Color.web("#e6edf3");
    private static final Color MUTED = Color.web("#7d8590");

    // Half sizes of the slab: wide, thin, and a little less deep than wide
    private static final double HX = 1.0, HY = 0.16, HZ = 0.62;
    private static final double VIEW_TILT = Math.toRadians(35);   // look down at it
    private static final double DISTANCE = 4.2, FOCAL = 230;

    private final Canvas canvas = new Canvas(W, H);

    public Canvas node() {
        return canvas;
    }

    public void drawMessage(String text) {
        GraphicsContext g = canvas.getGraphicsContext2D();
        g.setFill(BG);
        g.fillRoundRect(0, 0, W, H, 12, 12);
        g.setFill(MUTED);
        g.setFont(Font.font(13));
        g.setTextAlign(TextAlignment.CENTER);
        g.setTextBaseline(VPos.CENTER);
        g.fillText(text, W / 2, H / 2);
    }

    /** @param q body-to-world rotation {w, x, y, z} */
    public void draw(double[] q) {
        GraphicsContext g = canvas.getGraphicsContext2D();
        g.setFill(BG);
        g.fillRoundRect(0, 0, W, H, 12, 12);

        double[][] corners = new double[8][];
        int i = 0;
        for (int sx = -1; sx <= 1; sx += 2)
            for (int sy = -1; sy <= 1; sy += 2)
                for (int sz = -1; sz <= 1; sz += 2)
                    corners[i++] = view(rotate(q, sx * HX, sy * HY, sz * HZ));
        // Corner index = ((sx+1)/2)*4 + ((sy+1)/2)*2 + (sz+1)/2
        int[][] faces = {
                {2, 3, 7, 6},   // top    (+y)
                {0, 4, 5, 1},   // bottom (-y)
                {4, 6, 7, 5},   // right  (+x)
                {0, 1, 3, 2},   // left   (-x)
                {1, 5, 7, 3},   // back, towards the player (+z)
                {0, 2, 6, 4},   // front  (-z)
        };
        record Face(int index, double depth) {
        }
        List<Face> visible = new ArrayList<>();
        for (int f = 0; f < faces.length; f++) {
            double[] a = corners[faces[f][0]], b = corners[faces[f][1]], c = corners[faces[f][2]];
            // Corners run counter-clockwise seen from outside the face. A face that turns the
            // camera's way keeps that order on screen, where y points down: a negative cross product.
            double cross = (px(b) - px(a)) * (py(c) - py(a)) - (py(b) - py(a)) * (px(c) - px(a));
            if (cross < 0) {
                double depth = 0;
                for (int k : faces[f]) depth += corners[k][2];
                visible.add(new Face(f, depth / 4));
            }
        }
        visible.sort(Comparator.comparingDouble(Face::depth));
        for (Face face : visible) {
            int[] f = faces[face.index()];
            double[] xs = new double[4], ys = new double[4];
            for (int k = 0; k < 4; k++) {
                xs[k] = px(corners[f[k]]);
                ys[k] = py(corners[f[k]]);
            }
            g.setFill(face.index() == 0 ? TOP : face.index() == 1 ? TOP.darker().darker() : SIDE);
            g.fillPolygon(xs, ys, 4);
            g.setStroke(EDGE);
            g.setLineWidth(1.2);
            g.strokePolygon(xs, ys, 4);
            if (face.index() == 0) drawTopMarks(g, q);
        }
    }

    /** Two sticks and an arrow pointing away from the player, drawn on the top face. */
    private void drawTopMarks(GraphicsContext g, double[] q) {
        double y = HY + 0.001;
        g.setFill(MARK);
        for (double sx : new double[]{-0.55, 0.55}) {
            double[] c = view(rotate(q, sx, y, 0.15));
            double[] e = view(rotate(q, sx + 0.16, y, 0.15));
            double r = Math.max(2, Math.hypot(px(e) - px(c), py(e) - py(c)));
            g.fillOval(px(c) - r, py(c) - r, r * 2, r * 2);
        }
        double[] tip = view(rotate(q, 0, y, -0.5));
        double[] l = view(rotate(q, -0.18, y, -0.2));
        double[] r = view(rotate(q, 0.18, y, -0.2));
        g.fillPolygon(new double[]{px(tip), px(l), px(r)}, new double[]{py(tip), py(l), py(r)}, 3);
    }

    /** Rotates a body-frame point into the world frame. */
    private static double[] rotate(double[] q, double vx, double vy, double vz) {
        double w = q[0], x = q[1], y = q[2], z = q[3];
        // v' = v + 2w(u × v) + 2u × (u × v), with u = (x, y, z)
        double cx = y * vz - z * vy, cy = z * vx - x * vz, cz = x * vy - y * vx;
        double ccx = y * cz - z * cy, ccy = z * cx - x * cz, ccz = x * cy - y * cx;
        return new double[]{vx + 2 * (w * cx + ccx), vy + 2 * (w * cy + ccy), vz + 2 * (w * cz + ccz)};
    }

    /** World point into the camera frame: tilt the scene towards the viewer, who sits on +z. */
    private static double[] view(double[] p) {
        double c = Math.cos(VIEW_TILT), s = Math.sin(VIEW_TILT);
        return new double[]{p[0], p[1] * c - p[2] * s, p[1] * s + p[2] * c};
    }

    private static double px(double[] p) {
        return W / 2 + FOCAL * p[0] / (DISTANCE - p[2]);
    }

    private static double py(double[] p) {
        return H / 2 - FOCAL * p[1] / (DISTANCE - p[2]);
    }
}
