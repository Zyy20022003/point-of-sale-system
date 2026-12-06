package com.example.androidpos.web;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.ConnectivityManager;
import android.net.LinkAddress;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.util.Log;

import com.example.androidpos.data.local.Category;
import com.example.androidpos.data.local.PosDatabase;
import com.example.androidpos.data.local.Product;
import com.example.androidpos.data.repository.PosRepository;
import com.example.androidpos.domain.DiningTable;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.Inet4Address;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import fi.iki.elonen.NanoHTTPD;

public final class TableOrderingServer extends NanoHTTPD {
    private static final int PORT = 8765;
    private static final int MAX_BODY = 12_288;
    private static final Pattern ROUTE = Pattern.compile("/t/([0-9a-f]{32})(/(menu|orders))?");
    private static TableOrderingServer running;

    private final Context context;
    private final PosRepository repository;
    private final SharedPreferences tables;
    private final String address;

    TableOrderingServer(Context context, PosRepository repository, String address, int port) {
        super(address, port);
        this.context = context.getApplicationContext();
        this.repository = repository;
        this.address = address;
        tables = this.context.getSharedPreferences("table_order_links", Context.MODE_PRIVATE);
    }

    public static synchronized TableOrderingServer startOnWifi(Context context) throws IOException {
        String address = wifiAddress(context);
        if (running != null && running.isAlive() && running.address.equals(address)) {
            return running;
        }
        stopServer();
        TableOrderingServer server = new TableOrderingServer(
                context, new PosRepository(PosDatabase.get(context)), address, PORT);
        server.start(5000, true);
        running = server;
        return server;
    }

    public static synchronized void stopServer() {
        if (running != null) {
            running.stop();
            running = null;
        }
    }

    private static String wifiAddress(Context context) {
        ConnectivityManager connectivity = context.getSystemService(ConnectivityManager.class);
        for (Network network : connectivity.getAllNetworks()) {
            NetworkCapabilities capabilities = connectivity.getNetworkCapabilities(network);
            LinkProperties link = connectivity.getLinkProperties(network);
            if (link != null && capabilities != null && capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
                for (LinkAddress candidate : link.getLinkAddresses()) {
                    if (candidate.getAddress() instanceof Inet4Address && candidate.getAddress().isSiteLocalAddress()) {
                        return candidate.getAddress().getHostAddress();
                    }
                }
            }
        }
        throw new IllegalStateException("Hãy kết nối POS với Wi-Fi của cửa hàng có địa chỉ IPv4 nội bộ.");
    }

    public synchronized String linkForTable(String name) {
        String table = DiningTable.requireName(name);
        String token = tables.getString("table:" + table, null);
        if (token == null) {
            token = UUID.randomUUID().toString().replace("-", "");
            if (!tables.edit().putString("table:" + table, token).putString("token:" + token, table).commit()) {
                throw new IllegalStateException("Không lưu được liên kết bàn.");
            }
        }
        return "http://" + address + ":" + getListeningPort() + "/t/" + token;
    }

    @Override public Response serve(IHTTPSession session) {
        String path = session.getUri();
        Method method = session.getMethod();
        try {
            if ("/table.css".equals(path) || "/table.js".equals(path)) {
                if (method != Method.GET) {
                    return message(Response.Status.METHOD_NOT_ALLOWED, "Phương thức không được phép.");
                }
                return asset(path.equals("/table.css") ? "table.css" : "table.js",
                        path.equals("/table.css") ? "text/css" : "text/javascript");
            }
            Matcher matched = ROUTE.matcher(path);
            if (!matched.matches()) {
                return message(Response.Status.NOT_FOUND, "Không tìm thấy trang.");
            }
            String table = tables.getString("token:" + matched.group(1), null);
            if (table == null) {
                return message(Response.Status.NOT_FOUND, "Mã gọi món của bàn không hợp lệ.");
            }
            String endpoint = matched.group(3);
            if (endpoint == null && method == Method.GET) {
                return asset("index.html", "text/html");
            }
            if ("menu".equals(endpoint) && method == Method.GET) {
                return menu(table);
            }
            if ("orders".equals(endpoint) && method == Method.POST) {
                return receive(session, table);
            }
            return message(Response.Status.METHOD_NOT_ALLOWED, "Phương thức không được phép.");
        } catch (JSONException | IllegalArgumentException error) {
            return message(Response.Status.BAD_REQUEST, "Yêu cầu gọi món không hợp lệ.");
        } catch (IllegalStateException error) {
            return message(Response.Status.CONFLICT, error.getMessage());
        } catch (IOException error) {
            return message(Response.Status.BAD_REQUEST, "Không đọc được yêu cầu.");
        } catch (RuntimeException error) {
            Log.e("TableOrdering", "Could not handle table request", error);
            return message(Response.Status.INTERNAL_ERROR, "POS chưa xử lý được yêu cầu. Vui lòng thử lại.");
        }
    }

    private Response menu(String table) throws JSONException {
        PosRepository.Menu menu = repository.publicMenu();
        JSONArray categories = new JSONArray();
        for (Category category : menu.categories()) {
            categories.put(new JSONObject().put("id", Long.toString(category.id)).put("name", category.name));
        }
        JSONArray items = new JSONArray();
        for (Product product : menu.products()) {
            items.put(new JSONObject().put("id", Long.toString(product.id)).put("name", product.name)
                    .put("category", Long.toString(product.categoryId)).put("price", Long.toString(product.price)));
        }
        return json(Response.Status.OK, new JSONObject().put("table", table)
                .put("categories", categories).put("items", items));
    }

    private Response receive(IHTTPSession session, String table) throws IOException, JSONException {
        Map<String, String> headers = session.getHeaders();
        String type = headers.getOrDefault("content-type", "").split(";", 2)[0].trim().toLowerCase(Locale.ROOT);
        String length = headers.get("content-length");
        if (!"application/json".equals(type) || length == null || headers.containsKey("transfer-encoding")) {
            return message(Response.Status.BAD_REQUEST, "Yêu cầu cần nội dung JSON.");
        }
        int size = Integer.parseInt(length);
        if (size < 1 || size > MAX_BODY) {
            return message(Response.Status.BAD_REQUEST, "Yêu cầu quá dài hoặc trống.");
        }
        byte[] body = new byte[size];
        new DataInputStream(session.getInputStream()).readFully(body);
        JSONObject order = new JSONObject(new String(body, StandardCharsets.UTF_8));
        String id = order.getString("id");
        if (!id.matches("[0-9a-f]{32}")) {
            throw new IllegalArgumentException();
        }
        JSONArray items = order.getJSONArray("items");
        if (items.length() > 30) {
            throw new IllegalArgumentException();
        }
        Map<Long, PosRepository.RequestedItem> requested = new LinkedHashMap<>();
        for (int i = 0; i < items.length(); i++) {
            JSONObject item = items.getJSONObject(i);
            long product = Long.parseLong(item.getString("id"));
            long price = Long.parseLong(item.getString("price"));
            Object quantity = item.get("quantity");
            if (!(quantity instanceof Number number) || number.doubleValue() != number.intValue()
                    || requested.put(product, new PosRepository.RequestedItem(number.intValue(), price)) != null) {
                throw new IllegalArgumentException();
            }
        }
        repository.receiveWebOrder(id, table, order.getString("note").trim(), requested);
        return message(Response.Status.ACCEPTED, "Đã nhận yêu cầu. Vui lòng chờ nhân viên xác nhận.");
    }

    private Response asset(String name, String type) throws IOException {
        try (InputStream input = context.getAssets().open("table/" + name)) {
            java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int count;
            while ((count = input.read(buffer)) != -1) {
                bytes.write(buffer, 0, count);
            }
            return secure(newFixedLengthResponse(Response.Status.OK, type + "; charset=utf-8",
                    new String(bytes.toByteArray(), StandardCharsets.UTF_8)));
        }
    }

    private Response message(Response.Status status, String text) {
        return secure(newFixedLengthResponse(status, "text/plain; charset=utf-8", text));
    }

    private Response json(Response.Status status, JSONObject data) {
        return secure(newFixedLengthResponse(status, "application/json; charset=utf-8", data.toString()));
    }

    private Response secure(Response response) {
        response.closeConnection(true);
        response.addHeader("Cache-Control", "no-store");
        response.addHeader("Referrer-Policy", "no-referrer");
        response.addHeader("X-Content-Type-Options", "nosniff");
        response.addHeader("Content-Security-Policy",
                "default-src 'none'; script-src 'self'; style-src 'self'; connect-src 'self'; "
                        + "base-uri 'none'; frame-ancestors 'none'; form-action 'none'");
        return response;
    }
}
