package com.iykeafrica.budgettracker.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.View;

import androidx.core.content.ContextCompat;

import com.iykeafrica.budgettracker.R;

import java.util.Collections;
import java.util.List;

public class DonutChartView extends View {

    public static class Slice {
        public final String label;
        public final float  amount;
        public final int    color;
        public Slice(String label, float amount, int color) {
            this.label  = label;
            this.amount = amount;
            this.color  = color;
        }
    }

    private final Paint  arcPaint       = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint  trackPaint     = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint  centerPaint    = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint  subPaint       = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF  arcRect        = new RectF();

    private List<Slice> slices    = Collections.emptyList();
    private String      centerTop = "";
    private String      centerSub = "";

    public DonutChartView(Context ctx) { super(ctx); init(); }
    public DonutChartView(Context ctx, AttributeSet attrs) { super(ctx, attrs); init(); }
    public DonutChartView(Context ctx, AttributeSet attrs, int def) { super(ctx, attrs, def); init(); }

    private void init() {
        arcPaint.setStyle(Paint.Style.STROKE);
        arcPaint.setStrokeCap(Paint.Cap.BUTT);

        trackPaint.setStyle(Paint.Style.STROKE);
        trackPaint.setStrokeCap(Paint.Cap.BUTT);

        centerPaint.setTextAlign(Paint.Align.CENTER);
        centerPaint.setTypeface(Typeface.DEFAULT_BOLD);

        subPaint.setTextAlign(Paint.Align.CENTER);
    }

    public void setData(List<Slice> slices, String centerTop, String centerSub) {
        this.slices    = slices != null ? slices : Collections.emptyList();
        this.centerTop = centerTop != null ? centerTop : "";
        this.centerSub = centerSub != null ? centerSub : "";
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        int w = getWidth(), h = getHeight();
        if (w == 0 || h == 0) return;

        float density   = getResources().getDisplayMetrics().density;
        float stroke    = 18 * density;
        float inset     = stroke / 2 + 2 * density;
        arcRect.set(inset, inset, w - inset, h - inset);
        arcPaint.setStrokeWidth(stroke);
        trackPaint.setStrokeWidth(stroke);

        // Background track
        trackPaint.setColor(ContextCompat.getColor(getContext(), R.color.divider));
        canvas.drawArc(arcRect, -90, 360, false, trackPaint);

        if (!slices.isEmpty()) {
            float total = 0;
            for (Slice s : slices) total += s.amount;
            if (total > 0) {
                float gap        = slices.size() > 1 ? 3f : 0f;
                float usableDeg  = 360f - gap * slices.size();
                float startAngle = -90f;
                for (Slice s : slices) {
                    float sweep = (s.amount / total) * usableDeg;
                    arcPaint.setColor(s.color);
                    canvas.drawArc(arcRect, startAngle, sweep, false, arcPaint);
                    startAngle += sweep + gap;
                }
            }
        }

        // Center text — read theme-aware colors each draw so dark mode works
        float cx = w / 2f, cy = h / 2f;
        float scaledDensity = getResources().getDisplayMetrics().scaledDensity;

        centerPaint.setColor(ContextCompat.getColor(getContext(), R.color.text_primary));
        centerPaint.setTextSize(14 * scaledDensity);

        subPaint.setColor(ContextCompat.getColor(getContext(), R.color.text_secondary));
        subPaint.setTextSize(10 * scaledDensity);

        float topH = centerPaint.descent() - centerPaint.ascent();
        float subH = subPaint.descent() - subPaint.ascent();
        float gap2 = 2 * density;

        canvas.drawText(centerTop, cx, cy - gap2 / 2 - centerPaint.descent(), centerPaint);
        canvas.drawText(centerSub, cx, cy + gap2 / 2 + subH - subPaint.descent(), subPaint);
    }
}
