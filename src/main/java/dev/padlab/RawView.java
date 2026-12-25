package dev.padlab;

import javafx.geometry.VPos;
import javafx.scene.Node;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.ScrollPane;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.TextAlignment;

/**
 * Draws a device's raw inputs by number: a bar for each axis with the range it has covered,
 * a dial for each hat, and a box for each button. As tall as the device needs, and scrolls.
 */
public final class RawView {

    private static final double W = ControllerView.W, H = ControllerView.H;

    private static final Color IDLE = Color.web("#21262d");
    private static final Color EDGE = Color.web("#484f58");
    private static final Color TEXT = Color.web("#e6edf3");
    private static final Color MUTED = Color.web("#7d8590");
    private static final Color ACCENT = Color.web("#2f81f7");
    private static final Color SEEN = Color.web("#3fb950");
    private static final Color RANGE = Color.web("#3fb950", 0.30);

    private static final double MARGIN = 12, WIDTH = W - 2 * MARGIN;
    private static final double HEADING = 26, SECTION_GAP = 14;
    private static final double AXIS_ROW = 26, AXIS_GAP = 24, BAR = 10;
    private static final double HAT = 64, HAT_CELL = 84;
    private static final double BUTTON_W = 42, BUTTON_H = 26, BUTTON_GAP = 6;
    private static final int BUTTONS_PER_ROW = (int) ((WIDTH + BUTTON_GAP) / (BUTTON_W + BUTTON_GAP));
    /** With more axes than this they go in two columns. */
    private static final int ONE_COLUMN = 6;

    private static final Font BOLD = Font.font(null, FontWeight.BOLD, 13);
    private static final Font SMALL = Font.font(12);
    private static final Font MONO = Font.font("monospace", 12);

    private final Canvas canvas = new Canvas(W, H);
    private final ScrollPane scroll = new ScrollPane(canvas);

    public RawView() {
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setPrefViewportWidth(W);
        scroll.setPrefViewportHeight(H);
        scroll.setMaxWidth(W + 16);     // room for the scroll bar
        scroll.setStyle("-fx-background-color: transparent; -fx-background: transparent; -fx-padding: 0;");
    }

    public Node node() {
        return scroll;
    }

    public void drawMessage(String title, String detail) {
        canvas.setHeight(H);
        GraphicsContext g = canvas.getGraphicsContext2D();
        g.clearRect(0, 0, W, H);
        g.setTextAlign(TextAlignment.CENTER);
        g.setTextBaseline(VPos.CENTER);
        g.setFill(TEXT);
        g.setFont(Font.font(null, FontWeight.BOLD, 20));
        g.fillText(title, W / 2, H / 2 - 14);
        g.setFill(MUTED);
        g.setFont(Font.font(14));
        g.fillText(detail, W / 2, H / 2 + 16);
    }

    public void draw(JoystickState s) {
        double height = Math.max(H, height(s));
        if (canvas.getHeight() != height) canvas.setHeight(height);
        GraphicsContext g = canvas.getGraphicsContext2D();
        g.clearRect(0, 0, W, height);
        g.setTextBaseline(VPos.CENTER);
        g.setLineWidth(1);

        double y = axes(g, s, 0);
        if (s.hats().length > 0) y = hats(g, s, y + SECTION_GAP);
        buttons(g, s, y + SECTION_GAP);
    }

    static double height(JoystickState s) {
        double axes = HEADING + Math.max(1, axisRows(s.axes().length)) * AXIS_ROW;
        double hats = s.hats().length == 0 ? 0 : SECTION_GAP + HEADING + rows(s.hats().length, hatsPerRow()) * HAT_CELL;
        double buttons = SECTION_GAP + HEADING
                + Math.max(1, rows(s.buttons().length, BUTTONS_PER_ROW)) * (BUTTON_H + BUTTON_GAP);
        return axes + hats + buttons + MARGIN;
    }

    private static int axisRows(int axes) {
        return axes > ONE_COLUMN ? (axes + 1) / 2 : axes;
    }

    private static int hatsPerRow() {
        return (int) (WIDTH / HAT_CELL);
    }

    private static int rows(int items, int perRow) {
        return (items + perRow - 1) / perRow;
    }

    private static double axes(GraphicsContext g, JoystickState s, double y) {
        int n = s.axes().length;
        heading(g, y, "Axes", n == 0 ? "none" : "green is the range covered so far");
        y += HEADING;
        int rows = axisRows(n);
        double width = n > ONE_COLUMN ? (WIDTH - AXIS_GAP) / 2 : WIDTH;
        for (int i = 0; i < n; i++) {
            double x = MARGIN + (i / rows) * (width + AXIS_GAP);
            axis(g, s, i, x, y + (i % rows) * AXIS_ROW, width);
        }
        return y + Math.max(1, rows) * AXIS_ROW;
    }

    private static void axis(GraphicsContext g, JoystickState s, int i, double x, double y, double width) {
        double mid = y + AXIS_ROW / 2;
        double left = x + 26, w = width - 26 - 112, top = mid - BAR / 2;
        double v = JoystickState.scaled(s.axes()[i]);

        g.setFont(MONO);
        g.setTextAlign(TextAlignment.LEFT);
        g.setFill(s.moved(i) ? TEXT : MUTED);
        g.fillText(Integer.toString(i), x, mid);

        g.setFill(IDLE);
        g.fillRoundRect(left, top, w, BAR, 4, 4);
        if (s.moved(i)) {
            double from = at(left, w, JoystickState.scaled(s.axisMin()[i]));
            double to = at(left, w, JoystickState.scaled(s.axisMax()[i]));
            g.setFill(RANGE);
            g.fillRect(from, top, to - from, BAR);
        }
        g.setStroke(EDGE);
        g.strokeLine(left + w / 2, top - 3, left + w / 2, top + BAR + 3);
        g.setFill(ACCENT);
        g.fillRoundRect(at(left, w, v) - 2, top - 3, 4, BAR + 6, 3, 3);

        g.setTextAlign(TextAlignment.RIGHT);
        g.setFill(TEXT);
        g.fillText(String.format("%6d", s.axes()[i]), x + width - 58, mid);
        g.setFill(MUTED);
        g.fillText(String.format("%+.1f%%", v * 100), x + width, mid);
    }

    private static double at(double left, double w, double v) {
        return left + (v + 1) / 2 * w;
    }

    private static double hats(GraphicsContext g, JoystickState s, double y) {
        heading(g, y, "Hats", null);
        y += HEADING;
        int perRow = hatsPerRow();
        for (int i = 0; i < s.hats().length; i++) {
            double cx = MARGIN + (i % perRow) * HAT_CELL + HAT / 2;
            double cy = y + (i / perRow) * HAT_CELL + HAT / 2;
            int now = s.hats()[i], used = s.directions()[i];
            g.setFill(IDLE);
            g.fillOval(cx - HAT / 2, cy - HAT / 2, HAT, HAT);
            arrow(g, cx, cy, 0, -1, now, used, JoystickState.UP);
            arrow(g, cx, cy, 1, 0, now, used, JoystickState.RIGHT);
            arrow(g, cx, cy, 0, 1, now, used, JoystickState.DOWN);
            arrow(g, cx, cy, -1, 0, now, used, JoystickState.LEFT);
            g.setFont(MONO);
            g.setTextAlign(TextAlignment.CENTER);
            g.setFill(TEXT);
            g.fillText(Integer.toString(i), cx, cy);
        }
        return y + rows(s.hats().length, perRow) * HAT_CELL;
    }

    /** A triangle pointing outwards: blue while pushed, green once it has been. */
    private static void arrow(GraphicsContext g, double cx, double cy, int dx, int dy, int now, int used, int bit) {
        double x = cx + dx * 17, y = cy + dy * 17, tip = 9, half = 7;
        g.setFill((now & bit) != 0 ? ACCENT : (used & bit) != 0 ? SEEN : EDGE);
        g.fillPolygon(new double[]{x + dx * tip, x + dy * half, x - dy * half},
                new double[]{y + dy * tip, y + dx * half, y - dx * half}, 3);
    }

    private static void buttons(GraphicsContext g, JoystickState s, double y) {
        int n = s.buttons().length, used = 0;
        for (boolean p : s.pressed()) if (p) used++;
        heading(g, y, "Buttons", n == 0 ? "none" : used + " of " + n + " pressed so far");
        y += HEADING;
        g.setFont(SMALL);
        g.setTextAlign(TextAlignment.CENTER);
        for (int i = 0; i < n; i++) {
            double x = MARGIN + (i % BUTTONS_PER_ROW) * (BUTTON_W + BUTTON_GAP);
            double top = y + (i / BUTTONS_PER_ROW) * (BUTTON_H + BUTTON_GAP);
            boolean down = s.buttons()[i], seen = s.pressed()[i];
            g.setFill(down ? ACCENT : IDLE);
            g.fillRoundRect(x, top, BUTTON_W, BUTTON_H, 8, 8);
            g.setStroke(down ? ACCENT : seen ? SEEN : EDGE);
            g.strokeRoundRect(x + 0.5, top + 0.5, BUTTON_W - 1, BUTTON_H - 1, 8, 8);
            g.setFill(down ? Color.WHITE : seen ? SEEN : MUTED);
            g.fillText(Integer.toString(i), x + BUTTON_W / 2, top + BUTTON_H / 2);
        }
    }

    private static void heading(GraphicsContext g, double y, String title, String note) {
        double mid = y + 10;
        g.setTextAlign(TextAlignment.LEFT);
        g.setFont(BOLD);
        g.setFill(TEXT);
        g.fillText(title, MARGIN, mid);
        if (note == null) return;
        g.setFont(SMALL);
        g.setFill(MUTED);
        g.fillText(note, MARGIN + 70, mid);
    }
}
