package com.iykeafrica.budgettracker.ui;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Rect;
import android.text.Layout;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.EditText;
import android.widget.TextView;

import androidx.core.graphics.ColorUtils;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.textfield.TextInputLayout;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Finds text a person couldn't read. It draws the screen and compares each text colour with the
 * colour really behind it, so it also catches a button whose label matches its background.
 */
public final class TextCheck {

    /** WCAG AA: 4.5 for normal text, 3 for large text. */
    private static final double NORMAL = 4.5, LARGE = 3;

    private TextCheck() {}

    /** Problems in this window, or this part of one, one line each. Call on the main thread. */
    public static List<String> problems(View root) {
        Set<String> out = new LinkedHashSet<>();
        List<RecyclerView> lists = new ArrayList<>();
        for (TextView v : texts(root, lists)) {
            v.requestRectangleOnScreen(new Rect(0, 0, v.getWidth(), v.getHeight()), true);
            add(out, v);
        }
        for (RecyclerView list : lists) checkList(out, list);
        return new ArrayList<>(out);
    }

    /** Lists reuse their rows, so check what's showing, then scroll half a screen at a time. */
    private static void checkList(Set<String> out, RecyclerView list) {
        for (int page = 0; page < 60; page++) {
            for (TextView v : texts(list, null)) {
                Rect seen = new Rect();
                if (v.getLocalVisibleRect(seen) && seen.height() == v.getHeight()) add(out, v);
            }
            if (!list.canScrollVertically(1)) return;
            list.scrollBy(0, list.getHeight() / 2);
        }
    }

    private static void add(Set<String> out, TextView v) {
        String p = problem(v);
        if (p != null) out.add("\"" + text(v) + "\" (" + name(v) + "): " + p);
    }

    /** Visible text. With {@code lists}, puts lists there instead of looking inside them. */
    public static List<TextView> texts(View v, List<RecyclerView> lists) {
        List<TextView> out = new ArrayList<>();
        collect(v, out, lists);
        return out;
    }

    private static void collect(View v, List<TextView> out, List<RecyclerView> lists) {
        if (v.getVisibility() != View.VISIBLE) return;
        if (lists != null && v instanceof RecyclerView) { lists.add((RecyclerView) v); return; }
        if (v instanceof TextView && !text((TextView) v).isEmpty()) out.add((TextView) v);
        if (v instanceof ViewGroup)
            for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) collect(((ViewGroup) v).getChildAt(i), out, lists);
    }

    /** What the view shows: its text, or its own hint when empty. */
    public static String text(TextView v) {
        CharSequence s = v.length() > 0 ? v.getText() : v.getHint();
        return s == null ? "" : s.toString().trim();
    }

    private static String problem(TextView v) {
        View root = v.getRootView();
        int[] at = new int[2];
        v.getLocationInWindow(at);
        Rect r = new Rect(at[0], at[1], at[0] + v.getWidth(), at[1] + v.getHeight());
        if (r.isEmpty()) return "has no size";
        Rect seen = new Rect();
        if (!v.getLocalVisibleRect(seen) || !r.intersect(0, 0, root.getWidth(), root.getHeight()))
            return "can't be scrolled into view";

        Layout l = v.getLayout();
        int room = v.getHeight() - v.getCompoundPaddingTop() - v.getCompoundPaddingBottom();
        if (l != null && l.getLineCount() > 0 && !(v instanceof EditText)) {
            boolean endsInDots = v.getEllipsize() != null;
            if (l.getLineCount() > v.getMaxLines() && !endsInDots) return "loses its last line";
            int needs = l.getLineBottom(Math.min(l.getLineCount(), v.getMaxLines()) - 1);
            if (needs > room + 1) return "is cut off: needs " + needs + "px, has " + room;
        }
        if (!v.isEnabled()) return null;   // greyed out on purpose

        int behind = background(root, r);
        int colour = v.length() > 0 ? v.getCurrentTextColor() : hintColour(v);
        double contrast = ColorUtils.calculateContrast(ColorUtils.compositeColors(colour, behind), behind);
        float sp = v.getTextSize() / v.getResources().getDisplayMetrics().density;
        boolean large = sp >= 24 || sp >= 18.66f && v.getTypeface() != null && v.getTypeface().isBold();
        return contrast >= (large ? LARGE : NORMAL) ? null
                : String.format(java.util.Locale.US, "contrast is only %.1f (%s on %s)", contrast, hex(colour), hex(behind));
    }

    /** Inside a text field frame, the frame draws the hint in its own colour. */
    private static int hintColour(TextView v) {
        for (ViewParent p = v.getParent(); p instanceof View; p = p.getParent())
            if (p instanceof TextInputLayout && ((TextInputLayout) p).getDefaultHintTextColor() != null)
                return ((TextInputLayout) p).getDefaultHintTextColor().getColorForState(v.getDrawableState(),
                        ((TextInputLayout) p).getDefaultHintTextColor().getDefaultColor());
        return v.getCurrentHintTextColor();
    }

    /** The most common colour in that part of the drawn screen. */
    private static int background(View root, Rect r) {
        Bitmap b = Bitmap.createBitmap(r.width(), r.height(), Bitmap.Config.ARGB_8888);
        b.eraseColor(Color.WHITE);
        Canvas c = new Canvas(b);
        c.translate(-r.left, -r.top);
        root.draw(c);
        int[] px = new int[r.width() * r.height()];
        b.getPixels(px, 0, r.width(), 0, 0, r.width(), r.height());
        b.recycle();
        Map<Integer, Integer> count = new HashMap<>();
        int best = px[0], most = 0;
        for (int p : px) {
            int n = count.merge(p, 1, Integer::sum);
            if (n > most) { most = n; best = p; }
        }
        return best | 0xFF000000;
    }

    private static String hex(int c) { return String.format("#%08X", c); }

    private static String name(View v) {
        return v.getId() == View.NO_ID ? v.getClass().getSimpleName() : v.getResources().getResourceEntryName(v.getId());
    }
}
