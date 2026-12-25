package com.iykeafrica.budgettracker.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.iykeafrica.budgettracker.R;
import com.iykeafrica.budgettracker.data.local.Expense;
import com.iykeafrica.budgettracker.util.Comparison;
import com.iykeafrica.budgettracker.util.CurrencyConfig;
import com.iykeafrica.budgettracker.util.Dates;
import com.iykeafrica.budgettracker.util.Money;

import java.util.List;
import java.util.Objects;

/** Rows for both tabs: Home (breakdown bar, expenses) and Insights (donut, collapsible groups). */
public class ExpenseAdapter extends ListAdapter<Object, RecyclerView.ViewHolder> {

    public interface Host {
        void onOpen(Expense e);
        void onDelete(Expense e);
        void onSearch();
        void onToggleCategory(String key);
        double inMain(Expense e);
        String mainCode();
        boolean syncOn();
        /** "Monthly", or null when it doesn't repeat. */
        String repeats(Expense e);
        void onBackup();
        void onBackupLater();
    }

    /** Spending split; {@code donut} picks the Insights look. */
    public static final class Breakdown {
        final List<DonutChartView.Slice> slices; final double total; final boolean donut;
        Breakdown(List<DonutChartView.Slice> slices, double total, boolean donut) {
            this.slices = slices; this.total = total; this.donut = donut;
        }
    }

    public static final class ListHeader {
        final boolean income;   // the list has income as well
        ListHeader(boolean income) { this.income = income; }
    }

    /** Income, spending and what's left of it. */
    public static final class Flow {
        final double in, out;
        Flow(double in, double out) { this.in = in; this.out = out; }
    }

    /** This month's spending against the one before. */
    public static final class Compared {
        final Comparison c; final String before;   // "2026-11"
        Compared(Comparison c, String before) { this.c = c; this.before = before; }
    }

    /** Card asking for a backup. */
    public static final class BackupReminder {
        final String text;
        BackupReminder(String text) { this.text = text; }
    }

    public static final class CategoryHeader {
        final String key; final double spent, limit; final boolean collapsed;
        CategoryHeader(String key, double spent, double limit, boolean collapsed) {
            this.key = key; this.spent = spent; this.limit = limit; this.collapsed = collapsed;
        }
    }

    private final Host host;

    public ExpenseAdapter(Host host) { super(DIFF); this.host = host; }

    private static final DiffUtil.ItemCallback<Object> DIFF = new DiffUtil.ItemCallback<Object>() {
        @Override public boolean areItemsTheSame(@NonNull Object a, @NonNull Object b) {
            if (a.getClass() != b.getClass()) return false;
            if (a instanceof Expense) return ((Expense) a).getId().equals(((Expense) b).getId());
            if (a instanceof CategoryHeader) return Objects.equals(((CategoryHeader) a).key, ((CategoryHeader) b).key);
            if (a instanceof Breakdown) return ((Breakdown) a).donut == ((Breakdown) b).donut;
            return a instanceof ListHeader || a instanceof BackupReminder || a instanceof Flow
                    || a instanceof Compared || a.equals(b);
        }
        @Override public boolean areContentsTheSame(@NonNull Object a, @NonNull Object b) {
            if (a instanceof Expense) return ((Expense) a).sameContent((Expense) b)
                    && ((Expense) a).isSynced() == ((Expense) b).isSynced();
            if (a instanceof ListHeader) return ((ListHeader) a).income == ((ListHeader) b).income;
            return a instanceof String;
        }
    };

    @Override public int getItemViewType(int p) {
        Object o = getItem(p);
        if (o instanceof Expense)        return R.layout.item_expense;
        if (o instanceof CategoryHeader) return R.layout.item_category_header;
        if (o instanceof BackupReminder) return R.layout.item_backup_reminder;
        if (o instanceof ListHeader)     return R.layout.item_list_header;
        if (o instanceof Flow || o instanceof Compared) return R.layout.item_summary_card;
        if (o instanceof Breakdown)
            return ((Breakdown) o).donut ? R.layout.item_chart_header : R.layout.item_breakdown;
        return R.layout.item_month_header;
    }

    @NonNull @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int type) {
        View v = LayoutInflater.from(parent.getContext()).inflate(type, parent, false);
        return type == R.layout.item_expense ? new ExpenseHolder(v) : new RecyclerView.ViewHolder(v) { };
    }

    @Override public void onBindViewHolder(@NonNull RecyclerView.ViewHolder h, int p) {
        Object o = getItem(p);
        View v = h.itemView;
        if (h instanceof ExpenseHolder)       ((ExpenseHolder) h).bind((Expense) o, host);
        else if (o instanceof CategoryHeader) bindCategory(v, (CategoryHeader) o);
        else if (o instanceof BackupReminder) {
            ((TextView) v.findViewById(R.id.tvReminder)).setText(((BackupReminder) o).text);
            v.findViewById(R.id.btnBackupNow).setOnClickListener(x -> host.onBackup());
            v.findViewById(R.id.btnRemindLater).setOnClickListener(x -> host.onBackupLater());
        }
        else if (o instanceof ListHeader) {
            ((TextView) v.findViewById(R.id.tvListHeader))
                    .setText(((ListHeader) o).income ? R.string.expenses_and_income : R.string.expenses);
            v.findViewById(R.id.btnSearch).setOnClickListener(x -> host.onSearch());
        }
        else if (o instanceof Flow)           bindFlow(v, (Flow) o);
        else if (o instanceof Compared)       bindCompared(v, (Compared) o);
        else if (o instanceof Breakdown)      bindBreakdown(v, (Breakdown) o);
        else                                  ((TextView) v.findViewById(R.id.tvMonthLabel)).setText((String) o);
    }

    private String money(double amount) {
        return Money.format(CurrencyConfig.symbol(host.mainCode(), host.mainCode()), amount);
    }

    /** Clears a summary card down to its title. */
    private static LinearLayout card(View v, String title) {
        ((TextView) v.findViewById(R.id.tvCardTitle)).setText(title);
        LinearLayout rows = v.findViewById(R.id.cardRows);
        rows.removeViews(1, rows.getChildCount() - 1);
        return rows;
    }

    private static void amountRow(LinearLayout rows, View label, String amount, int color) {
        Context c = rows.getContext();
        LinearLayout row = row(c);
        row.addView(label);
        TextView t = text(c, amount);
        t.setTypeface(null, Typeface.BOLD);
        t.setTextColor(ContextCompat.getColor(c, color));
        row.addView(t);
        rows.addView(row);
    }

    private static TextView label(Context c, String s) {
        TextView t = text(c, s);
        t.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        return t;
    }

    private void bindFlow(View v, Flow f) {
        Context c = v.getContext();
        LinearLayout rows = card(v, c.getString(R.string.money_in_out));
        double kept = f.in - f.out;
        amountRow(rows, label(c, "Income"), "+" + money(f.in), R.color.ok);
        amountRow(rows, label(c, "Spent"), money(f.out), R.color.text_primary);
        amountRow(rows, label(c, kept < -0.005 ? "Spent more than you earned by" : "Income left"),
                money(Math.abs(kept)), kept < -0.005 ? R.color.warn : R.color.text_primary);
    }

    private void bindCompared(View v, Compared x) {
        Context c = v.getContext();
        String month = Dates.monthName(x.before);
        LinearLayout rows = card(v, "Compared with " + month);
        TextView head = text(c, change(x.c.now - x.c.before));
        head.setTextSize(22);
        head.setTypeface(null, Typeface.BOLD);
        head.setTextColor(ContextCompat.getColor(c, changeColor(x.c.now - x.c.before)));
        rows.addView(head);
        TextView detail = text(c, x.c.upToDay > 0
                ? "You’ve spent " + money(x.c.now) + ". By day " + x.c.upToDay + " of " + month + " it was " + money(x.c.before) + "."
                : "You spent " + money(x.c.now) + ". In " + month + " it was " + money(x.c.before) + ".");
        detail.setPadding(0, 0, 0, px(c, 6));
        rows.addView(detail);
        for (Comparison.Change d : x.c.changes) {
            DonutChartView.Slice s = new DonutChartView.Slice(Categories.labelOf(d.category), 0,
                    ContextCompat.getColor(c, Categories.of(d.category).color));
            amountRow(rows, legendItem(c, s, s.label), change(d.by), changeColor(d.by));
        }
    }

    private String change(double by) {
        return Math.abs(by) < 0.005 ? "About the same" : money(Math.abs(by)) + (by > 0 ? " more" : " less");
    }

    private static int changeColor(double by) {
        return Math.abs(by) < 0.005 ? R.color.text_primary : by > 0 ? R.color.warn : R.color.ok;
    }

    private void bindBreakdown(View v, Breakdown b) {
        LinearLayout legend = v.findViewById(b.donut ? R.id.legendContainer : R.id.legend);
        legend.removeAllViews();
        Context c = v.getContext();
        if (b.donut) {
            ((DonutChartView) v.findViewById(R.id.donutChart)).setData(b.slices, money(b.total), "total");
            for (DonutChartView.Slice s : b.slices) {
                LinearLayout row = row(c);
                row.addView(legendItem(c, s, s.label));
                TextView amount = text(c, money(s.amount));
                amount.setTextColor(ContextCompat.getColor(c, R.color.text_primary));
                row.addView(amount);
                legend.addView(row);
            }
            return;
        }
        ((StackedBarView) v.findViewById(R.id.stackedBar)).setSlices(b.slices);
        LinearLayout row = null;
        for (int i = 0; i < b.slices.size(); i++) {
            if (i % 2 == 0) { row = row(c); legend.addView(row); }
            DonutChartView.Slice s = b.slices.get(i);
            row.addView(legendItem(c, s, s.label + " " + Math.round(s.amount / b.total * 100) + "%"));
        }
        if (b.slices.size() % 2 == 1 && b.slices.size() > 1)
            row.addView(new View(c), new LinearLayout.LayoutParams(0, 1, 1));
    }

    private static LinearLayout row(Context c) {
        LinearLayout row = new LinearLayout(c);
        row.setPadding(0, px(c, 3), 0, px(c, 3));
        return row;
    }

    private static TextView text(Context c, String s) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(14);
        t.setTextColor(ContextCompat.getColor(c, R.color.text_secondary));
        return t;
    }

    private static View legendItem(Context c, DonutChartView.Slice s, String label) {
        TextView t = text(c, label);
        t.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable dot = new GradientDrawable();
        dot.setColor(s.color);
        dot.setCornerRadius(px(c, 3));
        dot.setSize(px(c, 10), px(c, 10));
        t.setCompoundDrawablesRelativeWithIntrinsicBounds(dot, null, null, null);
        t.setCompoundDrawablePadding(px(c, 7));
        t.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        return t;
    }

    static int px(Context c, float dp) {
        return Math.round(dp * c.getResources().getDisplayMetrics().density);
    }

    private void bindCategory(View v, CategoryHeader h) {
        Context c = v.getContext();
        ((TextView) v.findViewById(R.id.tvCategoryName)).setText(Categories.labelOf(h.key));
        ((TextView) v.findViewById(R.id.tvCategorySpent)).setText(money(h.spent));
        View limit = v.findViewById(R.id.layoutCategoryBudget);
        limit.setVisibility(h.limit > 0 ? View.VISIBLE : View.GONE);
        if (h.limit > 0) {
            int pct = (int) Math.round(h.spent / h.limit * 100);
            ((TextView) v.findViewById(R.id.tvCategoryBudgetLabel)).setText("Budget: " + money(h.limit));
            ((TextView) v.findViewById(R.id.tvCategoryPercent)).setText(pct + "%");
            ProgressBar bar = v.findViewById(R.id.progressCategory);
            bar.setProgress(Math.min(pct, 100));
            bar.setProgressTintList(ColorStateList.valueOf(ContextCompat.getColor(c,
                    pct >= 100 ? R.color.danger : pct >= 80 ? R.color.warn : R.color.blue_500)));
        }
        ImageView chevron = v.findViewById(R.id.ivChevron);
        chevron.setRotation(h.collapsed ? -90 : 0);
        ViewCompat.setStateDescription(v, h.collapsed ? "Collapsed" : "Expanded");
        v.setOnClickListener(x -> host.onToggleCategory(h.key));
    }

    static final class ExpenseHolder extends RecyclerView.ViewHolder {
        Expense expense;
        private final ImageView icon;
        private final TextView title, sub, amount, original;

        ExpenseHolder(View v) {
            super(v);
            icon = v.findViewById(R.id.ivCategory);
            title = v.findViewById(R.id.tvTitle);
            sub = v.findViewById(R.id.tvSub);
            amount = v.findViewById(R.id.tvAmount);
            original = v.findViewById(R.id.tvOriginal);
        }

        void bind(Expense e, Host host) {
            expense = e;
            Context c = itemView.getContext();
            Categories cat = Categories.of(e.getCategory());
            icon.setImageResource(cat.icon);
            ViewCompat.setBackgroundTintList(icon, ColorStateList.valueOf(ContextCompat.getColor(c, cat.color)));
            title.setText(e.getTitle());

            String s = Categories.labelOf(e.getCategory()) + " · " + Dates.friendly(e.getDate());
            if (host.repeats(e) != null) s += " · " + host.repeats(e);
            if (!e.getNotes().isEmpty()) s += " · " + e.getNotes().replace('\n', ' ');
            if (host.syncOn() && !e.isSynced()) s += " · Not synced yet";
            sub.setText(s);

            String main = host.mainCode(), cur = Money.enteredCurrency(e, main);
            amount.setText((e.isIncome() ? "+" : "") + Money.format(CurrencyConfig.symbol(main, main), host.inMain(e)));
            amount.setTextColor(ContextCompat.getColor(c, e.isIncome() ? R.color.ok : R.color.text_primary));
            boolean foreign = !cur.equals(main);
            original.setVisibility(foreign ? View.VISIBLE : View.GONE);
            if (foreign) original.setText(Money.format(CurrencyConfig.symbol(cur, main), Money.enteredAmount(e)));

            itemView.setOnClickListener(v -> host.onOpen(expense));
            ViewCompat.replaceAccessibilityAction(itemView,
                    new androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat(
                            R.id.action_delete_expense, c.getString(R.string.delete)), c.getString(R.string.delete),
                    (v, args) -> { host.onDelete(expense); return true; });
        }
    }
}
