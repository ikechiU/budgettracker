package com.iykeafrica.budgettracker.viewmodel;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MediatorLiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.Transformations;

import com.iykeafrica.budgettracker.data.local.CategoryBudget;
import com.iykeafrica.budgettracker.data.local.Expense;
import com.iykeafrica.budgettracker.data.local.MonthlyBudget;
import com.iykeafrica.budgettracker.data.repository.ExpenseRepository;
import com.iykeafrica.budgettracker.util.Dates;
import com.iykeafrica.budgettracker.util.ExchangeRateCache;
import com.iykeafrica.budgettracker.util.Money;
import com.iykeafrica.budgettracker.util.UserPreferences;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class BudgetViewModel extends AndroidViewModel {

    public final ExpenseRepository repository;
    private final UserPreferences  prefs;

    /** "yyyy-MM", or null for all time (which has no budget). */
    private final MutableLiveData<String> month = new MutableLiveData<>(Dates.currentMonth());
    private final MutableLiveData<Boolean> insights = new MutableLiveData<>(false);
    private final MutableLiveData<Map<String, Double>> rates = new MutableLiveData<>();
    private final LiveData<List<Expense>> expenses;
    private final LiveData<List<Expense>> monthBefore;
    private final LiveData<MonthlyBudget> budget;
    private final LiveData<List<CategoryBudget>> categoryBudgets;
    private final LiveData<MonthlyBudget> previousBudget;
    private final MediatorLiveData<BudgetSummary> summary = new MediatorLiveData<>();

    public BudgetViewModel(@NonNull Application app) {
        super(app);
        repository = ExpenseRepository.get(app);
        prefs      = new UserPreferences(app);

        expenses        = Transformations.switchMap(month, repository::getExpenses);
        monthBefore     = Transformations.switchMap(month, m -> m == null
                ? new MutableLiveData<>(null) : repository.getExpenses(Dates.shiftMonth(m, -1)));
        budget          = Transformations.switchMap(month, repository::getMonthlyBudget);
        categoryBudgets = Transformations.switchMap(month, repository::getCategoryBudgets);

        previousBudget  = Transformations.switchMap(month, repository::getPreviousBudget);

        summary.addSource(expenses,        x -> recompute());
        summary.addSource(budget,          x -> recompute());
        summary.addSource(categoryBudgets, x -> recompute());
        summary.addSource(rates,           x -> recompute());

        ExchangeRateCache.fetchIfStale(app, rates::setValue);
        repository.requestSync();
    }

    public LiveData<String> getMonth()              { return month; }
    public LiveData<Boolean> getInsights()          { return insights; }
    public LiveData<List<Expense>> getExpenses()    { return expenses; }
    /** The month before the one shown, or null for all time. */
    public LiveData<List<Expense>> getMonthBefore() { return monthBefore; }
    /** An earlier budget to reuse, or null. */
    public LiveData<MonthlyBudget> getPreviousBudget() { return previousBudget; }
    public LiveData<Map<String, Double>> getLiveRates() { return rates; }
    public LiveData<BudgetSummary> getSummary()     { return summary; }

    public Map<String, Double> getRates()           { return rates.getValue(); }

    public void setMonth(String m)          { month.setValue(m); }
    public void setInsights(boolean on)     { insights.setValue(on); }

    public void shiftMonth(int delta) {
        if (month.getValue() != null) month.setValue(Dates.shiftMonth(month.getValue(), delta));
    }

    public double inMain(Expense e) {
        return Money.inMain(e, prefs.getCurrencyCode(), rates.getValue());
    }

    private void recompute() {
        List<Expense> list = expenses.getValue();
        if (list == null) return;
        double total = 0, income = 0;
        Map<String, Double> spent = new HashMap<>(), limits = new HashMap<>();
        for (Expense e : list) {
            double v = inMain(e);
            if (e.isIncome()) { income += v; continue; }
            total += v;
            Double old = spent.get(e.getCategory());
            spent.put(e.getCategory(), (old == null ? 0 : old) + v);
        }
        MonthlyBudget b = budget.getValue();
        if (categoryBudgets.getValue() != null)
            for (CategoryBudget c : categoryBudgets.getValue()) limits.put(c.getCategory(), c.getBudgetAmount());
        summary.setValue(new BudgetSummary(b == null ? 0 : b.getTotalBudget(), total, income, spent, limits));
    }
}
