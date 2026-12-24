package com.iykeafrica.budgettracker;

import static org.junit.Assert.*;

import com.iykeafrica.budgettracker.data.local.Expense;
import com.iykeafrica.budgettracker.data.repository.SyncEngine;

import org.junit.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class SyncEngineTest {

    private final Map<String, Expense> phone = new LinkedHashMap<>(), sheet = new LinkedHashMap<>();
    private final Set<String> pending = new HashSet<>(), deleted = new HashSet<>();
    private boolean offline;
    private Runnable duringUpload = () -> { };

    private static Expense row(String id, String title, boolean synced) {
        return new Expense(id, "u", title, 5, "2026-12-01", "c", "", synced);
    }

    private final SyncEngine.Remote remote = new SyncEngine.Remote() {
        @Override public void upsert(Expense e) throws IOException {
            check(); sheet.put(e.getId(), row(e.getId(), e.getTitle(), true)); duringUpload.run();
        }
        @Override public void delete(String id) throws IOException { check(); sheet.remove(id); }
        @Override public List<Expense> list() throws IOException { check(); return new ArrayList<>(sheet.values()); }
        private void check() throws IOException { if (offline) throw new IOException(); }
    };

    private final SyncEngine.Store store = new SyncEngine.Store() {
        @Override public Set<String> pendingDeletes() { return new HashSet<>(pending); }
        @Override public void deleteConfirmed(String id) { pending.remove(id); }
        @Override public List<Expense> unsynced() {
            List<Expense> l = new ArrayList<>();
            for (Expense e : phone.values()) if (!e.isSynced()) l.add(e);
            return l;
        }
        @Override public void markSynced(Expense p) {
            Expense now = phone.get(p.getId());
            if (now != null && now.sameContent(p)) now.setSynced(true);
        }
        @Override public Set<String> deletedIds() { return deleted; }
        @Override public void insertMissing(List<Expense> l) { for (Expense e : l) phone.putIfAbsent(e.getId(), e); }
    };

    private void sync() throws Exception { SyncEngine.run(store, remote); }

    @Test public void pushesPullsAndDeletes() throws Exception {
        phone.put("a", row("a", "A", false));
        sheet.put("b", row("b", "B", true));
        sheet.put("c", row("c", "C", true));
        pending.add("c"); deleted.add("c");
        sync();
        assertEquals(Set.of("a", "b"), phone.keySet());
        assertEquals(Set.of("a", "b"), sheet.keySet());
        assertTrue(phone.get("a").isSynced());
        assertTrue(pending.isEmpty());
    }

    @Test public void offlineFailsLoudlyAndKeepsWorkForLater() throws Exception {
        phone.put("a", row("a", "A", false));
        pending.add("c"); deleted.add("c"); sheet.put("c", row("c", "C", true));
        offline = true;
        assertThrows(IOException.class, this::sync);
        assertFalse(phone.get("a").isSynced());
        assertTrue(pending.contains("c"));
        offline = false;
        sync();
        assertFalse(sheet.containsKey("c"));
        assertTrue(sheet.containsKey("a"));
    }

    @Test public void editDuringUploadIsSentNextTime() throws Exception {
        phone.put("a", row("a", "old", false));
        duringUpload = () -> phone.put("a", row("a", "new", false));
        sync();
        assertFalse(phone.get("a").isSynced());
        assertEquals("new", phone.get("a").getTitle());
        duringUpload = () -> { };
        sync();
        assertEquals("new", sheet.get("a").getTitle());
    }

    @Test public void sheetCopyNeverOverwritesThePhone() throws Exception {
        phone.put("a", row("a", "mine", true));
        sheet.put("a", row("a", "stale", true));
        sync();
        assertEquals("mine", phone.get("a").getTitle());
    }
}
