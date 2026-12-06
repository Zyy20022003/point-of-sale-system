package com.example.androidpos.domain;

import java.util.Locale;

public final class DiningTable {
    private DiningTable() {}

    public static String requireName(String input) {
        String name = input == null ? "" : input.trim().replaceAll("\\s+", " ").toUpperCase(Locale.ROOT);
        if (name.isEmpty() || name.length() > 40 || name.equals("TẠI QUẦY")) {
            throw new IllegalArgumentException("Nhập tên bàn riêng, dài từ 1 đến 40 ký tự.");
        }
        return name;
    }
}
