package dev.padlab;

import javafx.geometry.VPos;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;
import javafx.scene.text.TextAlignment;

import static dev.padlab.GamepadState.*;

/**
 * Scrolling graph of both sticks and the triggers over the last few seconds, the same size
 * as {@link ControllerView}. Each pixel column is drawn from the lowest to the highest value
 * in its slice of time, so short spikes and noise stay visible however long the window is.
 */
public final class GraphView {

    public static final double W = ControllerView.W, H = ControllerView.H;

    private static final Color TEXT = Color.web("#e6edf3");
    private static final Color MUTED = Color.web("#7d8590");
    private static final Color GRID = Color.web("#21262d");
    private static final Color AXIS = Color.web("#30363d");
    private static final Color FIRST = Color.web("#2f81f7");
    private static final Color SECOND = Color.web("#3fb950");
    private static final Color DEADZONE = Color.web("#2f81f7", 0.10);

    private static final double LEFT = 46, RIGHT = W - 10;
    private static final double HEADER = 20, PLOT = 100, GAP = 12, TOP = 4, INSET = 5;
    private static final int COLUMNS = (int) (RIGHT - LEFT);

    private final Canvas canvas = new Canvas(W, H);

    public Canvas node() {
        return canvas;
    }

    public void drawMessage(String title, String detail) {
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

    /**
     * @param now      end of the window, in the history's clock (nanoseconds)
     * @param seconds  length of the window
     * @param zoom     show a tenth of the range (±0.1 for sticks, 0..0.1 for triggers), for noise near rest
     * @param deadzone fraction of the stick's travel treated as centred, shaded around 0
     */
    public void draw(GamepadState s, AxisHistory h, long now, double seconds, boolean zoom, double deadzone,
                     boolean paused) {
        GraphicsContext g = canvas.getGraphicsContext2D();
        g.clearRect(0, 0, W, H);
        long from = now - (long) (seconds * 1e9);
        double range = zoom ? 0.1 : 1;

        double y = TOP;
        panel(g, h, from, now, y, "Left stick", LEFT_X, "x", LEFT_Y, "y", -range, range, deadzone, seconds);
        y += HEADER + PLOT + GAP;
        panel(g, h, from, now, y, "Right stick", RIGHT_X, "x", RIGHT_Y, "y", -range, range, deadzone, seconds);
        y += HEADER + PLOT + GAP;
        panel(g, h, from, now, y, "Triggers", LEFT_TRIGGER, s.triggerName(0), RIGHT_TRIGGER, s.triggerName(1),
                0, range, 0, seconds);
        y += HEADER + PLOT;
        timeAxis(g, y + 4, seconds, paused);
    }

    private void panel(GraphicsContext g, AxisHistory h, long from, long to, double top, String title,
                       int a1, String n1, int a2, String n2, double lo, double hi, double deadzone, double seconds) {
        double plotTop = top + HEADER, plotBottom = plotTop + PLOT;
        float[][] e1 = h.envelope(a1, from, to, COLUMNS);
        float[][] e2 = h.envelope(a2, from, to, COLUMNS);

        // Header: title on the left, latest value and range over the window per axis on the right
        g.setTextBaseline(VPos.CENTER);
        g.setTextAlign(TextAlignment.LEFT);
        g.setFill(TEXT);
        g.setFont(Font.font(null, FontWeight.BOLD, 13));
        g.fillText(title, LEFT, top + HEADER / 2);
        g.setTextAlign(TextAlignment.RIGHT);
        Font mono = Font.font("monospace", 12);
        g.setFont(mono);
        String second = legend(n2, h.valueAt(a2, to), e2);
        g.setFill(SECOND);
        g.fillText(second, RIGHT, top + HEADER / 2);
        g.setFill(FIRST);
        g.fillText(legend(n1, h.valueAt(a1, to), e1), RIGHT - width(second + "    ", mono), top + HEADER / 2);

        // Background, dead zone, grid
        g.setFill(Color.web("#0d1117"));
        g.fillRect(LEFT, plotTop, RIGHT - LEFT, PLOT);
        if (deadzone > 0) {
            double dz = Math.min(deadzone, hi);
            g.setFill(DEADZONE);
            g.fillRect(LEFT, y(dz, lo, hi, plotTop), RIGHT - LEFT, y(-dz, lo, hi, plotTop) - y(dz, lo, hi, plotTop));
        }
        g.setStroke(GRID);
        g.setLineWidth(1);
        for (int sec = 1; sec < seconds; sec++) {
            double x = Math.round(RIGHT - sec / seconds * (RIGHT - LEFT)) + 0.5;
            g.strokeLine(x, plotTop, x, plotBottom);
        }
        double mid = (lo + hi) / 2;
        g.strokeLine(LEFT, Math.round(y(mid, lo, hi, plotTop)) + 0.5, RIGHT, Math.round(y(mid, lo, hi, plotTop)) + 0.5);
        if (lo < 0) {
            g.setStroke(AXIS);
            double zero = Math.round(y(0, lo, hi, plotTop)) + 0.5;
            g.strokeLine(LEFT, zero, RIGHT, zero);
        }
        g.setStroke(AXIS);
        g.strokeRect(LEFT + 0.5, plotTop + 0.5, RIGHT - LEFT - 1, PLOT - 1);

        // Scale labels
        g.setFill(MUTED);
        g.setFont(Font.font("monospace", 11));
        g.fillText(label(hi), LEFT - 6, y(hi, lo, hi, plotTop));
        g.fillText(label(mid), LEFT - 6, y(mid, lo, hi, plotTop));
        g.fillText(label(lo), LEFT - 6, y(lo, lo, hi, plotTop));

        // Data, clipped to the plot
        g.save();
        g.beginPath();
        g.rect(LEFT, plotTop, RIGHT - LEFT, PLOT);
        g.clip();
        trace(g, e2, SECOND, lo, hi, plotTop);
        trace(g, e1, FIRST, lo, hi, plotTop);
        g.restore();
    }

    /** One vertical stroke per pixel column, from the lowest to the highest value in it. */
    private static void trace(GraphicsContext g, float[][] e, Color color, double lo, double hi, double plotTop) {
        g.setFill(color);
        for (int c = 0; c < COLUMNS; c++) {
            float min = e[0][c], max = e[1][c];
            if (Float.isNaN(min)) continue;
            double top = y(Math.min(max, hi + 1), lo, hi, plotTop);
            double bottom = y(Math.max(min, lo - 1), lo, hi, plotTop);
            g.fillRect(LEFT + c, top - 1, 1.5, Math.max(2, bottom - top + 2));
        }
    }

    private void timeAxis(GraphicsContext g, double top, double seconds, boolean paused) {
        g.setFill(MUTED);
        g.setFont(Font.font(11));
        g.setTextBaseline(VPos.TOP);
        int step = seconds > 10 ? 5 : 1;
        for (int sec = 0; sec <= seconds; sec += step) {
            double x = RIGHT - sec / seconds * (RIGHT - LEFT);
            g.setTextAlign(sec == 0 ? TextAlignment.RIGHT : sec == (int) seconds ? TextAlignment.LEFT : TextAlignment.CENTER);
            g.fillText(sec == 0 ? (paused ? "paused" : "now") : "−" + sec + " s", x, top);
        }
    }

    /** "x +0.004  range 0.020": the value at the end of the window and how far it moved over the window. */
    private static String legend(String name, float last, float[][] e) {
        if (Float.isNaN(last)) return name + " no data";
        float min = Float.NaN, max = Float.NaN;
        for (int c = 0; c < e[0].length; c++) {
            if (Float.isNaN(e[0][c])) continue;
            min = Float.isNaN(min) ? e[0][c] : Math.min(min, e[0][c]);
            max = Float.isNaN(max) ? e[1][c] : Math.max(max, e[1][c]);
        }
        return String.format("%s %+.3f  range %.3f", name, last + 0.0f, max - min).replace('-', '−');
    }

    private static double width(String text, Font font) {
        Text t = new Text(text);
        t.setFont(font);
        return t.getLayoutBounds().getWidth();
    }

    private static String label(double v) {
        if (v == 0) return "0";
        return (Math.abs(v) >= 1 ? String.format("%.0f", v) : String.format("%.2f", v)).replace('-', '−');
    }

    /** Screen y of a value; the range is inset a little, so values at either end stay off the border. */
    private static double y(double v, double lo, double hi, double plotTop) {
        return plotTop + INSET + (hi - v) / (hi - lo) * (PLOT - 2 * INSET);
    }
}
