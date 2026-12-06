package com.example.androidpos.web;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;

import com.example.androidpos.data.local.PosDatabase;
import com.example.androidpos.data.repository.PosRepository;

import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.SQLiteMode;

import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
public final class TableOrderingServerTest {
    @Test public void guestMenuAndOrderAreScopedToTheTableAndApprovalIsAtomic() throws Exception {
        Context context = ApplicationProvider.getApplicationContext();
        PosDatabase database = Room.inMemoryDatabaseBuilder(context, PosDatabase.class)
                .allowMainThreadQueries().build();
        PosRepository repository = new PosRepository(database);
        TableOrderingServer server = new TableOrderingServer(context, repository, "127.0.0.1", 0);
        try {
            repository.saveCategory(0, "Đồ uống");
            long category = repository.publicMenu().categories().get(0).id;
            repository.saveProduct(0, category, "Cà phê", 20_000, null);
            long coffee = repository.publicMenu().products().get(0).id;
            repository.saveProduct(0, category, "Món ẩn", 10_000, null);
            long hidden = repository.publicMenu().products().get(1).id;
            repository.setActive(hidden, false);

            server.start(5000, true);
            String link = server.linkForTable("Bàn 7");
            assertEquals(link, server.linkForTable(" bàn  7 "));
            Reply page = request("GET", link, null);
            assertEquals(200, page.status());
            assertTrue(page.body().contains("Ghi chú cho nhân viên"));
            JSONObject menu = new JSONObject(request("GET", link + "/menu", null).body());
            assertEquals("BÀN 7", menu.getString("table"));
            assertEquals(1, menu.getJSONArray("items").length());
            assertFalse(menu.toString().contains("Món ẩn"));
            assertEquals(405, request("PUT", link + "/menu", "{}").status());

            String id = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa";
            String order = new JSONObject().put("id", id).put("table", "BÀN 9")
                    .put("note", "Ít đá")
                    .put("items", new org.json.JSONArray().put(new JSONObject()
                            .put("id", Long.toString(coffee)).put("quantity", 2).put("price", "20000")))
                    .toString();
            Reply alteredPrice = request("POST", link + "/orders", order.replace("20000", "1"));
            assertEquals(alteredPrice.body(), 409, alteredPrice.status());
            assertEquals(202, request("POST", link + "/orders", order).status());
            assertEquals(202, request("POST", link + "/orders", order).status());
            assertEquals(1, database.posDao().pendingWebOrderCount("BÀN 7"));
            assertNull(repository.snapshot("BÀN 7").cart().sale());
            assertNull(repository.snapshot("BÀN 9").cart().sale());
            assertEquals("Ít đá", database.posDao().webOrder(id).note);

            repository.resolveWebOrder(id, true);
            assertThrows(IllegalStateException.class, () -> repository.resolveWebOrder(id, true));
            var cart = repository.snapshot("BÀN 7").cart();
            assertEquals(2, cart.items().get(0).quantity);
            assertEquals(40_000, cart.sale().total);
            assertEquals("Ít đá", repository.acceptedWebOrders(cart.sale().id).get(0).note);
        } finally {
            server.stop();
            database.close();
        }
    }

    private record Reply(int status, String body) {}

    private static Reply request(String method, String url, String body) throws Exception {
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection(java.net.Proxy.NO_PROXY);
        try {
            connection.setConnectTimeout(5000);
            connection.setReadTimeout(5000);
            connection.setRequestMethod(method);
            if (body != null) {
                byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
                connection.setDoOutput(true);
                connection.setFixedLengthStreamingMode(bytes.length);
                connection.setRequestProperty("Content-Type", "application/json");
                try (var output = connection.getOutputStream()) {
                    output.write(bytes);
                }
            }
            int status = connection.getResponseCode();
            try (var input = status >= 400 ? connection.getErrorStream() : connection.getInputStream()) {
                return new Reply(status, new String(input.readAllBytes(), StandardCharsets.UTF_8));
            }
        } finally {
            connection.disconnect();
        }
    }
}
