package com.iykeafrica.budgettracker.ui;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.iykeafrica.budgettracker.R;
import com.iykeafrica.budgettracker.data.local.Expense;
import com.iykeafrica.budgettracker.util.CurrencyConfig;
import com.iykeafrica.budgettracker.util.ExchangeRateCache;
import com.iykeafrica.budgettracker.viewmodel.BudgetSummary;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Handles four view types:
 *   TYPE_CHART_HEADER     — donut chart summary card (by-category mode, pinned at top)
 *   TYPE_MONTH_HEADER     — month divider (by-month mode)
 *   TYPE_CATEGORY_HEADER  — category section header with progress bar (by-category mode)
 *   TYPE_EXPENSE          — individual expense row
 */
public class ExpenseAdapter extends ListAdapter<Object, RecyclerView.ViewHolder> {

    private static final int TYPE_MONTH_HEADER    = 0;
    private static final int TYPE_EXPENSE         = 1;
    private static final int TYPE_CATEGORY_HEADER = 2;
    private static final int TYPE_CHART_HEADER    = 3;

    public interface OnDeleteClickListener  { void onDeleteClick(Expense expense); }
    public interface OnEditClickListener    { void onEditClick(Expense expense); }

    public interface ConversionProvider {
        String getSymbol();         // display chip symbol (for chart)
        String getPrimarySymbol();  // primary currency symbol (for expense rows and category headers)
        String getDisplayCode();
        String getPrimaryCode();
        java.util.Map<String, Double> getRates();
    }

    private final OnDeleteClickListener deleteListener;
    private final OnEditClickListener   editListener;
    private final ConversionProvider    conversionProvider;

    private BudgetSummary budgetSummary;

    final Set<String> collapsedCategories = new HashSet<>();

    public ExpenseAdapter(OnDeleteClickListener deleteListener,
                          OnEditClickListener editListener,
                          ConversionProvider conversionProvider) {
        super(DIFF_CALLBACK);
        this.deleteListener     = deleteListener;
        this.editListener       = editListener;
        this.conversionProvider = conversionProvider;
    }

    public void setBudgetSummary(BudgetSummary summary) {
        this.budgetSummary = summary;
        notifyDataSetChanged();
    }

    // ── Color helper (public so MainActivity can build chart slices) ───────

    public static int categoryColor(String category) {
        if (category == null) return 0xFFA9A9A9;
        String lower = category.toLowerCase(Locale.getDefault());
        if (lower.contains("food"))          return 0xFFE53935;  // red
        if (lower.contains("transport"))     return 0xFF00897B;  // teal
        if (lower.contains("housing"))       return 0xFF795548;  // brown
        if (lower.contains("health"))        return 0xFF43A047;  // green
        if (lower.contains("entertainment")) return 0xFF8E24AA;  // purple
        if (lower.contains("shopping"))      return 0xFFFB8C00;  // orange
        if (lower.contains("utilities"))     return 0xFFF9A825;  // amber
        return 0xFF757575;  // gray
    }

    // ── DiffUtil ───────────────────────────────────────────────────────────

    private static final DiffUtil.ItemCallback<Object> DIFF_CALLBACK =
            new DiffUtil.ItemCallback<Object>() {
                @Override
                public boolean areItemsTheSame(@NonNull Object o, @NonNull Object n) {
                    if (o instanceof ChartData && n instanceof ChartData) return true;
                    if (o instanceof Expense && n instanceof Expense)
                        return ((Expense) o).getId().equals(((Expense) n).getId());
                    return o.equals(n);
                }
                @SuppressLint("DiffUtilEquals")
                @Override
                public boolean areContentsTheSame(@NonNull Object o, @NonNull Object n) {
                    if (o instanceof ChartData) return false; // always rebind chart data
                    return o.equals(n);
                }
            };

    // ── View type dispatch ─────────────────────────────────────────────────

    @Override
    public int getItemViewType(int position) {
        Object item = getItem(position);
        if (item instanceof ChartData)      return TYPE_CHART_HEADER;
        if (item instanceof CategoryHeader) return TYPE_CATEGORY_HEADER;
        if (item instanceof String)         return TYPE_MONTH_HEADER;
        return TYPE_EXPENSE;
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        LayoutInflater inf = LayoutInflater.from(parent.getContext());
        switch (viewType) {
            case TYPE_CHART_HEADER:
                return new ChartHeaderViewHolder(
                        inf.inflate(R.layout.item_chart_header, parent, false));
            case TYPE_CATEGORY_HEADER:
                return new CategoryHeaderViewHolder(
                        inf.inflate(R.layout.item_category_header, parent, false));
            case TYPE_MONTH_HEADER:
                return new MonthHeaderViewHolder(
                        inf.inflate(R.layout.item_month_header, parent, false));
            default:
                return new ExpenseViewHolder(
                        inf.inflate(R.layout.item_expense, parent, false));
        }
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        Object item = getItem(position);
        if (holder instanceof ChartHeaderViewHolder) {
            ((ChartHeaderViewHolder) holder).bind(
                    (ChartData) item, conversionProvider.getSymbol());
        } else if (holder instanceof CategoryHeaderViewHolder) {
            ((CategoryHeaderViewHolder) holder).bind(
                    (CategoryHeader) item, conversionProvider.getPrimarySymbol(), budgetSummary,
                    collapsedCategories, this);
        } else if (holder instanceof MonthHeaderViewHolder) {
            ((MonthHeaderViewHolder) holder).bind((String) item);
        } else if (holder instanceof ExpenseViewHolder) {
            ((ExpenseViewHolder) holder).bind(
                    (Expense) item, deleteListener, editListener, conversionProvider);
        }
    }

    // ── Data objects ───────────────────────────────────────────────────────

    public static class ChartData {
        public final List<DonutChartView.Slice> slices;
        public final String centerAmount;
        public final String centerSub;

        public ChartData(List<DonutChartView.Slice> slices, String centerAmount, String centerSub) {
            this.slices       = slices;
            this.centerAmount = centerAmount;
            this.centerSub    = centerSub;
        }

        @Override public boolean equals(Object o) { return o instanceof ChartData; }
        @Override public int hashCode() { return ChartData.class.hashCode(); }
    }

    public static class CategoryHeader {
        public final String category;
        public CategoryHeader(String category) { this.category = category; }
        @Override public boolean equals(Object o) {
            return o instanceof CategoryHeader && ((CategoryHeader) o).category.equals(category);
        }
        @Override public int hashCode() { return category.hashCode(); }
    }

    // ── View holders ───────────────────────────────────────────────────────

    static class ChartHeaderViewHolder extends RecyclerView.ViewHolder {
        private final DonutChartView donutChart;
        private final LinearLayout   legendContainer;

        ChartHeaderViewHolder(@NonNull View v) {
            super(v);
            donutChart      = v.findViewById(R.id.donutChart);
            legendContainer = v.findViewById(R.id.legendContainer);
        }

        void bind(ChartData data, String symbol) {
            donutChart.setData(data.slices, data.centerAmount, data.centerSub);
            legendContainer.removeAllViews();

            Context ctx   = legendContainer.getContext();
            float   dp    = ctx.getResources().getDisplayMetrics().density;
            int colorSec  = ContextCompat.getColor(ctx, R.color.text_secondary);
            int colorPri  = ContextCompat.getColor(ctx, R.color.text_primary);
            int dotSize   = (int) (8 * dp);
            int dotEnd    = (int) (8 * dp);
            int rowBottom = (int) (6 * dp);

            for (DonutChartView.Slice slice : data.slices) {
                LinearLayout row = new LinearLayout(ctx);
                row.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rowLp.bottomMargin = rowBottom;
                row.setLayoutParams(rowLp);
                row.setGravity(Gravity.CENTER_VERTICAL);

                View dot = new View(ctx);
                GradientDrawable circle = new GradientDrawable();
                circle.setShape(GradientDrawable.OVAL);
                circle.setColor(slice.color);
                dot.setBackground(circle);
                LinearLayout.LayoutParams dotLp = new LinearLayout.LayoutParams(dotSize, dotSize);
                dotLp.rightMargin = dotEnd;
                dot.setLayoutParams(dotLp);

                TextView tvLabel = new TextView(ctx);
                LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                tvLabel.setLayoutParams(labelLp);
                tvLabel.setText(slice.label);
                tvLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
                tvLabel.setTextColor(colorSec);
                tvLabel.setMaxLines(1);
                tvLabel.setEllipsize(TextUtils.TruncateAt.END);

                TextView tvAmt = new TextView(ctx);
                tvAmt.setLayoutParams(new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                tvAmt.setText(symbol + String.format(Locale.getDefault(), "%,.0f", slice.amount));
                tvAmt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
                tvAmt.setTextColor(colorPri);
                tvAmt.setTypeface(Typeface.DEFAULT_BOLD);

                row.addView(dot);
                row.addView(tvLabel);
                row.addView(tvAmt);
                legendContainer.addView(row);
            }
        }
    }

    static class MonthHeaderViewHolder extends RecyclerView.ViewHolder {
        private final TextView tvMonthLabel;
        MonthHeaderViewHolder(@NonNull View v) {
            super(v);
            tvMonthLabel = v.findViewById(R.id.tvMonthLabel);
        }
        void bind(String label) { tvMonthLabel.setText(label); }
    }

    static class CategoryHeaderViewHolder extends RecyclerView.ViewHolder {
        private final TextView    tvCategoryName, tvCategorySpent;
        private final TextView    tvCategoryBudgetLabel, tvCategoryPercent;
        private final ProgressBar progressCategory;
        private final View        layoutCategoryBudget;
        private final ImageView   ivChevron;

        CategoryHeaderViewHolder(@NonNull View v) {
            super(v);
            tvCategoryName        = v.findViewById(R.id.tvCategoryName);
            tvCategorySpent       = v.findViewById(R.id.tvCategorySpent);
            tvCategoryBudgetLabel = v.findViewById(R.id.tvCategoryBudgetLabel);
            tvCategoryPercent     = v.findViewById(R.id.tvCategoryPercent);
            progressCategory      = v.findViewById(R.id.progressCategory);
            layoutCategoryBudget  = v.findViewById(R.id.layoutCategoryBudget);
            ivChevron             = v.findViewById(R.id.ivChevron);
        }

        void bind(CategoryHeader header, String symbol, BudgetSummary summary,
                  Set<String> collapsed, ExpenseAdapter adapter) {
            tvCategoryName.setText(header.category);

            double spent = summary != null && summary.spentByCategory.containsKey(header.category)
                    ? summary.spentByCategory.get(header.category) : 0;
            tvCategorySpent.setText(symbol + String.format(Locale.getDefault(), "%,.2f", spent));

            double catBudget = summary != null && summary.budgetByCategory.containsKey(header.category)
                    ? summary.budgetByCategory.get(header.category) : 0;

            if (catBudget > 0) {
                layoutCategoryBudget.setVisibility(View.VISIBLE);
                int pct = (int) Math.min(Math.round((spent / catBudget) * 100), 100);
                tvCategoryBudgetLabel.setText(
                        "Budget: " + symbol + String.format(Locale.getDefault(), "%,.0f", catBudget));
                tvCategoryPercent.setText(pct + "%");
                progressCategory.setProgress(pct);

                int tint = pct >= 100 ? 0xFFBA1A1A : pct >= 75 ? 0xFFE65100 : 0xFF1B6CA8;
                progressCategory.setProgressTintList(ColorStateList.valueOf(tint));
            } else {
                layoutCategoryBudget.setVisibility(View.GONE);
            }

            boolean isCollapsed = collapsed.contains(header.category);
            ivChevron.setRotation(isCollapsed ? -90f : 0f);

            itemView.setOnClickListener(v -> {
                if (isCollapsed) collapsed.remove(header.category);
                else             collapsed.add(header.category);
                adapter.notifyDataSetChanged();
            });
        }
    }

    static class ExpenseViewHolder extends RecyclerView.ViewHolder {
        private final TextView    tvTitle, tvDate, tvAmount, tvCategory, tvNotes, tvConversionTag;
        private final ImageButton btnDelete;
        private final View        viewSyncDot;

        ExpenseViewHolder(@NonNull View v) {
            super(v);
            tvTitle         = v.findViewById(R.id.tvTitle);
            tvDate          = v.findViewById(R.id.tvDate);
            tvAmount        = v.findViewById(R.id.tvAmount);
            tvCategory      = v.findViewById(R.id.tvCategory);
            tvNotes         = v.findViewById(R.id.tvNotes);
            tvConversionTag = v.findViewById(R.id.tvConversionTag);
            btnDelete       = v.findViewById(R.id.btnDelete);
            viewSyncDot     = v.findViewById(R.id.viewSyncDot);
        }

        void bind(Expense expense, OnDeleteClickListener deleteListener,
                  OnEditClickListener editListener, ConversionProvider conv) {
            tvTitle.setText(expense.getTitle());
            tvDate.setText(expense.getDate());

            String expBase = expense.getBaseCurrencyCode();
            double origAmt = expense.getOriginalAmount();

            if (expBase != null && !expBase.isEmpty()) {
                CurrencyConfig.Currency origCurr = CurrencyConfig.findByCode(expBase);
                if (origAmt > 0) {
                    // New-style: show original amount; locked-at-entry primary equivalent as note
                    tvAmount.setText(origCurr.symbol + String.format(
                            Locale.getDefault(), "%,.2f", origAmt));
                    tvConversionTag.setText("≈ " + conv.getPrimarySymbol() + String.format(
                            Locale.getDefault(), "%,.2f", expense.getAmount()));
                    tvConversionTag.setVisibility(View.VISIBLE);
                } else {
                    // Legacy: show raw amount exactly as entered — no tag, no live-rate dependency
                    tvAmount.setText(origCurr.symbol + String.format(
                            Locale.getDefault(), "%,.2f", expense.getAmount()));
                    tvConversionTag.setVisibility(View.GONE);
                }
            } else {
                tvAmount.setText(conv.getPrimarySymbol() + String.format(
                        Locale.getDefault(), "%,.2f", expense.getAmount()));
                tvConversionTag.setVisibility(View.GONE);
            }

            viewSyncDot.setVisibility(expense.isSynced() ? View.GONE : View.VISIBLE);

            String cat = expense.getCategory();
            tvCategory.setText(cat);
            applyChipColor(tvCategory, categoryColor(cat));

            String notes = expense.getNotes();
            if (notes != null && !notes.isEmpty()) {
                tvNotes.setText(notes);
                tvNotes.setVisibility(View.VISIBLE);
            } else {
                tvNotes.setVisibility(View.GONE);
            }

            btnDelete.setOnClickListener(v -> deleteListener.onDeleteClick(expense));
            itemView.setOnLongClickListener(v -> {
                editListener.onEditClick(expense);
                return true;
            });
        }

        private static void applyChipColor(TextView chip, int color) {
            GradientDrawable bg = new GradientDrawable();
            bg.setShape(GradientDrawable.RECTANGLE);
            bg.setCornerRadius(40f);
            bg.setColor(color);
            chip.setBackground(bg);
        }
    }
}
