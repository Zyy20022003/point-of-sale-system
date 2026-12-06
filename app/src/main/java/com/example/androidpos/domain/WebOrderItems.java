package com.example.androidpos.domain;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

public final class WebOrderItems {
    private WebOrderItems() {}

    public record Line(long id, String name, int quantity, long price) {}

    public static List<Line> decode(String items) {
        try {
            JSONArray data = new JSONArray(items);
            List<Line> lines = new ArrayList<>();
            for (int i = 0; i < data.length(); i++) {
                JSONObject row = data.getJSONObject(i);
                lines.add(new Line(row.getLong("id"), row.getString("name"), row.getInt("quantity"),
                        row.getLong("price")));
            }
            return lines;
        } catch (JSONException error) {
            throw new IllegalStateException("Không đọc được các món trong yêu cầu.", error);
        }
    }

    public static String encode(List<Line> lines) {
        try {
            JSONArray data = new JSONArray();
            for (Line line : lines) {
                data.put(new JSONObject().put("id", line.id()).put("name", line.name())
                        .put("quantity", line.quantity()).put("price", line.price()));
            }
            return data.toString();
        } catch (JSONException error) {
            throw new IllegalStateException("Không lưu được các món trong yêu cầu.", error);
        }
    }
}
