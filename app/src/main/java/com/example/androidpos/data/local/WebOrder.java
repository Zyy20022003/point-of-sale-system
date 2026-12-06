package com.example.androidpos.data.local;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "web_orders")
public class WebOrder {
    @PrimaryKey @NonNull public String id = "";
    @NonNull public String tableName = "";
    @NonNull public String items = "";
    @NonNull public String note = "";
    @NonNull public String status = "PENDING";
    public long createdAt;
    public Long saleId;
}
