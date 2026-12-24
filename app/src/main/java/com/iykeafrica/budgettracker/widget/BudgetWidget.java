package com.iykeafrica.budgettracker.widget;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.util.SizeF;
import android.util.TypedValue;
import android.view.View;
import android.widget.RemoteViews;

import com.iykeafrica.budgettracker.R;
import com.iykeafrica.budgettracker.data.repository.ExpenseRepository;
import com.iykeafrica.budgettracker.ui.Categories;
import com.iykeafrica.budgettracker.ui.ExpenseEditorActivity;
import com.iykeafrica.budgettracker.ui.MainActivity;
import com.iykeafrica.budgettracker.util.Dates;
import com.iykeafrica.budgettracker.util.Money;

import java.util.Calendar;
import java.util.HashMap;
import java.util.Map;

/**
 * Home screen widget: what's left to spend, and quick ways to add an expense.
 * Listed twice in the widget picker, small and {@link Wide}. Either can be resized into the other.
 */
public class BudgetWidget extends AppWidgetProvider {

    /** The same widget, offered at the wide size. */
    public static class Wide extends BudgetWidget { }

    /** Smallest sizes in dp for the wide layout, and for the full version of each layout. */
    static final int WIDE_FROM = 250, FULL_WIDTH = 150, FULL_HEIGHT = 140;
    private static final int[] TILES = {R.id.tile1, R.id.tile2, R.id.tile3};
    private static final int[] TILE_BACKS = {R.id.tileBack1, R.id.tileBack2, R.id.tileBack3};
    private static final int[] TILE_ICONS = {R.id.tileIcon1, R.id.tileIcon2, R.id.tileIcon3};
    private static final int[] TILE_LABELS = {R.id.tileLabel1, R.id.tileLabel2, R.id.tileLabel3};

    @Override public void onReceive(Context context, Intent intent) {
        super.onReceive(context, intent);
        String action = intent.getAction();
        // Also reached for a new date, time zone or language, and by the new-month alarm.
        if (AppWidgetManager.ACTION_APPWIDGET_DELETED.equals(action)
                || AppWidgetManager.ACTION_APPWIDGET_DISABLED.equals(action)
                || AppWidgetManager.ACTION_APPWIDGET_ENABLED.equals(action)) return;
        PendingResult wait = goAsync();
        refresh(context, () -> { if (wait != null) wait.finish(); });
    }

    /** Redraws every widget on the home screen, if there are any. */
    public static void refresh(Context context) { refresh(context, () -> { }); }

    private static void refresh(Context context, Runnable done) {
        Context app = context.getApplicationContext();
        AppWidgetManager manager = AppWidgetManager.getInstance(app);
        if (manager == null || count(app, manager) == 0) { done.run(); return; }
        ExpenseRepository.get(app).loadWidget(state -> {
            try {
                for (Class<?> type : new Class<?>[]{BudgetWidget.class, Wide.class})
                    for (int id : manager.getAppWidgetIds(new ComponentName(app, type)))
                        manager.updateAppWidget(id, sized(app, state, manager.getAppWidgetOptions(id)));
                wakeNextMonth(app);
            } finally { done.run(); }
        });
    }

    private static int count(Context app, AppWidgetManager manager) {
        return manager.getAppWidgetIds(new ComponentName(app, BudgetWidget.class)).length
                + manager.getAppWidgetIds(new ComponentName(app, Wide.class)).length;
    }

    /** Asks for an update when the month changes. Inexact, so it needs no permission. */
    private static void wakeNextMonth(Context app) {
        AlarmManager alarms = (AlarmManager) app.getSystemService(Context.ALARM_SERVICE);
        if (alarms == null) return;
        Calendar next = Calendar.getInstance();
        next.set(Calendar.DAY_OF_MONTH, 1);
        next.add(Calendar.MONTH, 1);
        next.set(Calendar.HOUR_OF_DAY, 0);
        next.set(Calendar.MINUTE, 0);
        next.set(Calendar.SECOND, 1);
        alarms.set(AlarmManager.RTC, next.getTimeInMillis(), PendingIntent.getBroadcast(app, 0,
                new Intent(app, BudgetWidget.class).setAction("new_month"),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
    }

    // ── Drawing ────────────────────────────────────────────────────────────

    private static RemoteViews sized(Context c, WidgetState s, Bundle options) {
        if (Build.VERSION.SDK_INT >= 31) {   // the launcher picks, also while resizing
            Map<SizeF, RemoteViews> sizes = new HashMap<>();
            for (int w : new int[]{110, FULL_WIDTH, WIDE_FROM})
                for (int h : new int[]{110, FULL_HEIGHT}) sizes.put(new SizeF(w, h), draw(c, s, w, h));
            return new RemoteViews(sizes);
        }
        // Before Android 12, use the size when the phone is upright.
        return draw(c, s, options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, FULL_WIDTH),
                options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, FULL_HEIGHT));
    }

    /** Draws the version that fits {@code width} by {@code height} dp. Cramped ones leave out the extras. */
    static RemoteViews draw(Context c, WidgetState s, int width, int height) {
        boolean wide = width >= WIDE_FROM, tall = height >= FULL_HEIGHT;
        if (!s.ready) {
            RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_message);
            v.setTextViewText(R.id.widgetMessage, c.getString(R.string.widget_start));
            v.setOnClickPendingIntent(android.R.id.background, openHome(c));
            return v;
        }
        RemoteViews v = new RemoteViews(c.getPackageName(), wide ? R.layout.widget_wide : R.layout.widget_small);
        String amount = money(s, s.hasBudget() ? Math.abs(s.budget - s.spent) : s.spent);
        v.setTextViewText(R.id.widgetLabel, c.getString(!s.hasBudget() ? R.string.total_spent
                : s.isOver() ? R.string.over_budget_by : R.string.left_to_spend));
        v.setTextColor(R.id.widgetLabel, c.getColor(s.isOver() ? R.color.accent : R.color.hero_text));
        v.setViewVisibility(R.id.widgetWarning, s.isOver() ? View.VISIBLE : View.GONE);
        v.setTextViewText(R.id.widgetAmount, amount);
        v.setContentDescription(R.id.widgetAmount, s.hidden ? c.getString(R.string.widget_hidden) : amount);
        if (Build.VERSION.SDK_INT < 26)   // no automatic text sizing: keep long amounts whole
            v.setTextViewTextSize(R.id.widgetAmount, TypedValue.COMPLEX_UNIT_DIP, Math.min(27, 200f / amount.length()));
        v.setViewVisibility(R.id.widgetBar, !tall ? View.GONE : s.hasBudget() ? View.VISIBLE : View.INVISIBLE);
        float dp = c.getResources().getDisplayMetrics().density;
        int across = Math.round(14 * dp), down = Math.round((tall ? 14 : 8) * dp);
        v.setViewPadding(android.R.id.background, across, down, across, down);
        int extras = wide || width >= FULL_WIDTH ? View.VISIBLE : View.INVISIBLE;
        v.setViewVisibility(R.id.widgetDetail, extras);
        v.setViewVisibility(R.id.widgetMonth, extras);
        v.setProgressBar(R.id.widgetBar, 100, s.percent(), false);
        v.setTextViewText(R.id.widgetMonth, Dates.monthName(s.month));
        v.setTextViewText(R.id.widgetDetail, s.hidden ? c.getString(R.string.widget_hidden)
                : !s.hasBudget() ? c.getString(R.string.widget_no_budget)
                : wide ? c.getString(R.string.widget_spent_of, money(s, s.spent), money(s, s.budget))
                : c.getString(R.string.widget_of, money(s, s.budget)));

        v.setOnClickPendingIntent(android.R.id.background, openHome(c));
        v.setOnClickPendingIntent(R.id.widgetAdd, add(c, null));
        if (wide) for (int i = 0; i < TILES.length; i++) {
            Categories category = Categories.of(s.shortcuts.get(i));
            v.setInt(TILE_BACKS[i], "setColorFilter", c.getColor(category.color));
            v.setImageViewResource(TILE_ICONS[i], category.icon);
            v.setTextViewText(TILE_LABELS[i], category.label);
            v.setContentDescription(TILES[i], c.getString(R.string.widget_add_to, category.label));
            v.setOnClickPendingIntent(TILES[i], add(c, category.key));
        }
        return v;
    }

    private static String money(WidgetState s, double amount) {
        return s.hidden ? s.symbol.trim() + " ••••" : Money.format(s.symbol, amount);
    }

    private static PendingIntent openHome(Context c) {
        return open(c, new Intent(c, MainActivity.class)
                .setAction(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER));
    }

    /** The action differs for each category, so Android keeps their intents apart. */
    private static PendingIntent add(Context c, String category) {
        return open(c, new Intent(c, ExpenseEditorActivity.class).setAction("add:" + category)
                .putExtra(ExpenseEditorActivity.EXTRA_CATEGORY, category));
    }

    private static PendingIntent open(Context c, Intent i) {
        return PendingIntent.getActivity(c, 0, i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
}
