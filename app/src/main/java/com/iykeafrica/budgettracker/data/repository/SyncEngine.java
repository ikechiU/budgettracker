package com.iykeafrica.budgettracker.data.repository;

import com.iykeafrica.budgettracker.data.local.Expense;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * One sync pass: push deletes, push new and edited expenses, then pull missing ones.
 * Any failure throws, leaving the remaining work pending for the next pass.
 */
public final class SyncEngine {

    public interface Remote {
        void upsert(Expense e) throws Exception;
        void delete(String id) throws Exception;
        List<Expense> list() throws Exception;
    }

    public interface Store {
        Set<String> pendingDeletes();
        void deleteConfirmed(String id);
        List<Expense> unsynced();
        /** Marks the row synced only if it still matches what was pushed. */
        void markSynced(Expense pushed);
        Set<String> deletedIds();
        /** Inserts rows whose id isn't already stored. */
        void insertMissing(List<Expense> expenses);
    }

    private SyncEngine() {}

    public static void run(Store store, Remote remote) throws Exception {
        for (String id : store.pendingDeletes()) {
            remote.delete(id);
            store.deleteConfirmed(id);
        }
        for (Expense e : store.unsynced()) {
            remote.upsert(e);
            store.markSynced(e);
        }
        List<Expense> remoteRows = remote.list();
        Set<String> deleted = store.deletedIds();
        List<Expense> missing = new ArrayList<>();
        for (Expense e : remoteRows) if (!deleted.contains(e.getId())) missing.add(e);
        store.insertMissing(missing);
    }
}
