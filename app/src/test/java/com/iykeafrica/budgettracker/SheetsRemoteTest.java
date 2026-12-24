package com.iykeafrica.budgettracker;

import static org.junit.Assert.*;

import com.iykeafrica.budgettracker.data.local.Expense;
import com.iykeafrica.budgettracker.data.remote.SheetsRemote;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.List;

/** Real HTTP against a local server that, like Apps Script, answers a POST with a redirect. */
public class SheetsRemoteTest {

    private ServerSocket server;
    private volatile String reply, requestLine, requestBody;

    @Before public void start() throws IOException {
        server = new ServerSocket(0, 10, InetAddress.getByName("127.0.0.1"));
        Thread t = new Thread(() -> {
            while (!server.isClosed()) try (Socket s = server.accept()) { serve(s); } catch (IOException ignored) { }
        });
        t.setDaemon(true);
        t.start();
    }

    @After public void stop() throws IOException { server.close(); }

    private void serve(Socket s) throws IOException {
        BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
        String first = in.readLine();
        int length = 0;
        for (String h; (h = in.readLine()) != null && !h.isEmpty(); )
            if (h.toLowerCase().startsWith("content-length:")) length = Integer.parseInt(h.substring(15).trim());
        String out;
        if (first.startsWith("POST")) {
            char[] body = new char[length];
            for (int n = 0; n < length; ) n += in.read(body, n, length - n);
            requestLine = first; requestBody = new String(body);
            out = "HTTP/1.1 302 Found\r\nLocation: /result\r\nContent-Length: 0\r\nConnection: close\r\n\r\n";
        } else {
            byte[] b = reply.getBytes(StandardCharsets.UTF_8);
            out = "HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: " + b.length
                    + "\r\nConnection: close\r\n\r\n" + reply;
        }
        s.getOutputStream().write(out.getBytes(StandardCharsets.UTF_8));
        s.getOutputStream().flush();
    }

    private SheetsRemote remote() {
        return new SheetsRemote("http://127.0.0.1:" + server.getLocalPort() + "/exec", "secret", "u");
    }

    @Test public void keyTravelsInTheBodyNotTheAddress() throws Exception {
        reply = "{\"status\":\"ok\"}";
        remote().upsert(new Expense("1", "u", "Lunch", 5, "2026-12-01", "c", "note", false));
        assertFalse(requestLine.contains("secret"));
        assertTrue(requestBody.contains("\"key\":\"secret\""));
        assertTrue(requestBody.contains("\"notes\":\"note\""));
    }

    @Test public void readsEveryField() throws Exception {
        reply = "{\"status\":\"ok\",\"expenses\":[{\"userId\":\"u\",\"id\":\"1\",\"title\":\"Hotel\",\"amount\":14,"
                + "\"date\":\"2026-12-01\",\"category\":\"c\",\"notes\":\"n\",\"baseCurrencyCode\":\"USD\","
                + "\"entryRate\":1,\"originalAmount\":10},{\"userId\":\"other\",\"id\":\"2\"}]}";
        List<Expense> l = remote().list();
        assertEquals(1, l.size());
        assertEquals("n", l.get(0).getNotes());
        assertEquals("USD", l.get(0).getBaseCurrencyCode());
        assertEquals(10, l.get(0).getOriginalAmount(), 0);
        assertTrue(l.get(0).isSynced());
    }

    @Test public void refusalsAreErrorsNotSuccess() {
        reply = "{\"status\":\"error\",\"message\":\"Unknown action\"}";
        String m = assertThrows(SheetsRemote.ScriptException.class, () -> remote().list()).getMessage();
        assertTrue(m.contains("older script"));
        reply = "<html>Sign in</html>";
        assertThrows(Exception.class, () -> remote().list());
    }
}
