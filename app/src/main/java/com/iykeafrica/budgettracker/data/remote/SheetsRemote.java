package com.iykeafrica.budgettracker.data.remote;

import com.iykeafrica.budgettracker.data.local.Expense;
import com.iykeafrica.budgettracker.data.repository.SyncEngine;
import com.iykeafrica.budgettracker.util.Dates;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import retrofit2.Response;

/** Talks to the user's own Apps Script. The access key goes in the body, never the URL. */
public class SheetsRemote implements SyncEngine.Remote {

    /** The script answered, but refused the request. The message can be shown to the user. */
    public static class ScriptException extends IOException {
        ScriptException(String m) { super(m); }
    }

    private final String url, key, userId;

    public SheetsRemote(String url, String key, String userId) {
        this.url = url; this.key = key; this.userId = userId;
    }

    @Override public void upsert(Expense e) throws IOException {
        Map<String, Object> b = body("upsert");
        b.put("id", e.getId());
        b.put("title", e.getTitle());
        b.put("amount", e.getAmount());
        b.put("date", e.getDate());
        b.put("category", e.getCategory());
        b.put("notes", e.getNotes());
        b.put("baseCurrencyCode", e.getBaseCurrencyCode());
        b.put("entryRate", e.getEntryRate());
        b.put("originalAmount", e.getOriginalAmount());
        send(b);
    }

    @Override public void delete(String id) throws IOException {
        Map<String, Object> b = body("delete");
        b.put("id", id);
        send(b);
    }

    @Override public List<Expense> list() throws IOException {
        List<Expense> out = new ArrayList<>();
        FetchResponse r = send(body("list"));
        if (r.getExpenses() == null) throw new ScriptException(UPDATE);
        for (SheetExpense s : r.getExpenses()) {
            if (s.getId() == null || s.getId().isEmpty() || !userId.equals(s.getUserId())) continue;
            Expense e = new Expense(s.getId(), userId, s.getTitle(), s.getAmount(),
                    Dates.normalize(s.getDate()), s.getCategory(), s.getNotes(), true);
            e.setBaseCurrencyCode(s.getBaseCurrencyCode());
            e.setOriginalAmount(s.getOriginalAmount());
            e.setEntryRate(s.getEntryRate());
            out.add(e);
        }
        return out;
    }

    private static final String UPDATE =
            "Your Google Sheet uses an older script. Copy the new one from Settings, then deploy it again.";

    private Map<String, Object> body(String action) {
        Map<String, Object> b = new HashMap<>();
        b.put("action", action);
        b.put("key", key);
        b.put("userId", userId);
        return b;
    }

    private FetchResponse send(Map<String, Object> body) throws IOException {
        Response<FetchResponse> r = SheetsApiClient.getService().call(url, body).execute();
        if (!r.isSuccessful() || r.body() == null)
            throw new IOException("HTTP " + r.code());
        FetchResponse f = r.body();
        if ("ok".equals(f.getStatus())) return f;
        String m = f.getMessage() == null ? "" : f.getMessage();
        if (m.equals("Unknown action")) throw new ScriptException(UPDATE);
        if (m.equals("Wrong access key"))
            throw new ScriptException("The access key doesn't match. Copy the script from Settings again, then redeploy it.");
        throw new ScriptException("Your Google Sheet reported a problem: " + m);
    }
}
