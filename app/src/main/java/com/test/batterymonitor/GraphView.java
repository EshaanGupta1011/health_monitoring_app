package com.test.batterymonitor;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.view.View;

import java.util.LinkedList;

/**
 * Lightweight scrolling line graph. Feed it values via addValue().
 * Keeps a rolling window (maxPoints) and redraws as a smooth line.
 * Optionally color-codes the line per-segment based on thresholds (used for temperature).
 */
public class GraphView extends View {

    public interface ColorFunction {
        int colorFor(float value);
    }

    private final LinkedList<Float> values = new LinkedList<>();
    private int maxPoints = 120; // e.g. 120 points at 1 reading/sec = 2 min rolling window
    private float minRange = 0f;
    private float maxRange = 100f;
    private boolean autoScale = true;
    private int lineColor = Color.parseColor("#2196F3");
    private ColorFunction colorFunction = null;
    private String unitLabel = "";

    private final Paint linePaint = new Paint();
    private final Paint fillPaint = new Paint();
    private final Paint gridPaint = new Paint();
    private final Paint textPaint = new Paint();

    public GraphView(Context context) {
        super(context);
        init();
    }

    public GraphView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        linePaint.setStyle(Paint.Style.STROKE);
        linePaint.setStrokeWidth(5f);
        linePaint.setAntiAlias(true);
        linePaint.setStrokeJoin(Paint.Join.ROUND);
        linePaint.setStrokeCap(Paint.Cap.ROUND);

        fillPaint.setStyle(Paint.Style.FILL);
        fillPaint.setAntiAlias(true);

        gridPaint.setColor(Color.parseColor("#33000000"));
        gridPaint.setStrokeWidth(2f);

        textPaint.setColor(Color.parseColor("#88000000"));
        textPaint.setTextSize(24f);
        textPaint.setAntiAlias(true);
    }

    public void setMaxPoints(int maxPoints) {
        this.maxPoints = maxPoints;
    }

    public void setFixedRange(float min, float max) {
        this.autoScale = false;
        this.minRange = min;
        this.maxRange = max;
    }

    public void setLineColor(int color) {
        this.lineColor = color;
        this.colorFunction = null;
    }

    public void setColorFunction(ColorFunction fn) {
        this.colorFunction = fn;
    }

    public void setUnitLabel(String label) {
        this.unitLabel = label;
        invalidate();
    }

    public void addValue(float value) {
        values.addLast(value);
        while (values.size() > maxPoints) {
            values.removeFirst();
        }
        invalidate();
    }

    public void clear() {
        values.clear();
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w == 0 || h == 0 || values.isEmpty()) return;

        float min, max;
        if (autoScale) {
            min = Float.MAX_VALUE;
            max = Float.MIN_VALUE;
            for (float v : values) {
                if (v < min) min = v;
                if (v > max) max = v;
            }
            if (min == max) {
                min -= 1f;
                max += 1f;
            }
            // add 10% padding
            float pad = (max - min) * 0.15f;
            min -= pad;
            max += pad;
        } else {
            min = minRange;
            max = maxRange;
        }

        // Draw horizontal grid lines (4 lines)
        for (int i = 0; i <= 4; i++) {
            float y = h * i / 4f;
            canvas.drawLine(0, y, w, y, gridPaint);
        }

        // Draw current value label top-left
        if (!values.isEmpty()) {
            float latest = values.getLast();
            String label = String.format("%.1f%s", latest, unitLabel);
            textPaint.setTextSize(36f);
            textPaint.setColor(colorFunction != null ? colorFunction.colorFor(latest) : lineColor);
            textPaint.setFakeBoldText(true);
            canvas.drawText(label, 12, 40, textPaint);
        }

        if (values.size() < 2) return;

        float stepX = (float) w / (maxPoints - 1);
        int startIndex = maxPoints - values.size();

        Path linePath = new Path();
        Path fillPath = new Path();

        boolean first = true;
        float prevX = 0, prevY = 0;
        int index = 0;

        for (float v : values) {
            float x = (startIndex + index) * stepX;
            float normalized = (v - min) / (max - min);
            float y = h - (normalized * h);

            if (first) {
                linePath.moveTo(x, y);
                fillPath.moveTo(x, h);
                fillPath.lineTo(x, y);
                first = false;
            } else {
                // smooth-ish curve using quad midpoint
                float midX = (prevX + x) / 2f;
                linePath.quadTo(prevX, prevY, midX, (prevY + y) / 2f);
                linePath.quadTo(midX, (prevY + y) / 2f, x, y);
                fillPath.lineTo(x, y);
            }
            prevX = x;
            prevY = y;
            index++;
        }

        fillPath.lineTo(prevX, h);
        fillPath.close();

        int currentColor = colorFunction != null && !values.isEmpty()
                ? colorFunction.colorFor(values.getLast())
                : lineColor;

        linePaint.setColor(currentColor);
        fillPaint.setColor((currentColor & 0x00FFFFFF) | 0x22000000); // low alpha fill
        fillPaint.setShader(null);

        canvas.drawPath(fillPath, fillPaint);
        canvas.drawPath(linePath, linePaint);
    }
}
