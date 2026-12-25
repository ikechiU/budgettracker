package com.iykeafrica.budgettracker;

import android.app.Application;

import com.iykeafrica.budgettracker.ui.AppLock;

public class App extends Application {
    @Override public void onCreate() {
        super.onCreate();
        AppLock.watch(this);
    }
}
