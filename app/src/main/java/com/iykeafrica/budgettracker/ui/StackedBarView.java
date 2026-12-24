package com.iykeafrica.budgettracker.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;

import java.util.Collections;
import java.util.List;

/** One horizontal bar split by category. The legend beside it carries the same data as text. */
public class StackedBarView extends View {

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private List<DonutChartView.Slice> slices = Collections.emptyList();

    public StackedBarView(Context c, AttributeSet a) {
        super(c, a);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    public void setSlices(List<DonutChartView.Slice> s) { slices = s; invalidate(); }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float dp = getResources().getDisplayMetrics().density, gap = 3 * dp, total = 0, x = 0;
        for (DonutChartView.Slice s : slices) total += s.amount;
        if (total <= 0) return;
        float usable = getWidth() - gap * (slices.size() - 1);
        for (DonutChartView.Slice s : slices) {
            float w = usable * s.amount / total;
            paint.setColor(s.color);
            canvas.drawRoundRect(x, 0, x + w, getHeight(), 4 * dp, 4 * dp, paint);
            x += w + gap;
        }
    }
}
