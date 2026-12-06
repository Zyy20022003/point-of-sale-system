package com.example.androidpos.ui;

import android.graphics.Bitmap;
import android.text.InputType;
import android.text.TextUtils;
import android.util.Base64;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.Observer;

import com.example.androidpos.data.local.WebOrder;
import com.example.androidpos.domain.DiningTable;
import com.example.androidpos.domain.WebOrderItems;
import com.example.androidpos.web.TableOrderingServer;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.zxing.WriterException;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;

final class TableOrderingScreen {
    private final PosFragment owner;

    TableOrderingScreen(PosFragment owner) {
        this.owner = owner;
    }

    void configure() {
        if (owner.accounts().current() == null || !owner.accounts().current().owner()) {
            return;
        }
        LinearLayout fields = paddedColumn();
        Ui.muted(fields, "Kết nối điện thoại của khách và POS vào cùng Wi-Fi.", 15);
        EditText name = Ui.field(fields, "Tên bàn (ví dụ Bàn 5)", "", InputType.TYPE_CLASS_TEXT);
        AlertDialog dialog = new MaterialAlertDialogBuilder(owner.requireContext())
                .setTitle("QR gọi món tại bàn").setView(fields)
                .setNegativeButton("Đóng", null)
                .setNeutralButton("Tắt trang gọi món", (view, which) -> owner.model().query(() -> {
                    TableOrderingServer.stopServer();
                    return true;
                }, result -> {
                    if (owner.isAdded()) {
                        Toast.makeText(owner.requireContext(), "Đã tắt trang gọi món.", Toast.LENGTH_SHORT).show();
                    }
                }))
                .setPositiveButton("Tạo QR", null).show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            final String table;
            try {
                table = DiningTable.requireName(name.getText().toString());
            } catch (IllegalArgumentException error) {
                name.setError(error.getMessage());
                return;
            }
            view.setEnabled(false);
            var context = owner.requireContext().getApplicationContext();
            owner.model().query(() -> {
                try {
                    return TableOrderingServer.startOnWifi(context).linkForTable(table);
                } catch (IOException error) {
                    throw new IllegalStateException("Không thể mở trang gọi món trên Wi-Fi hiện tại.", error);
                }
            }, link -> {
                if (owner.isAdded() && dialog.isShowing()) {
                    dialog.dismiss();
                    showQr(table, link);
                }
            }, error -> {
                if (dialog.isShowing()) {
                    view.setEnabled(true);
                    name.setError(error);
                }
            });
        });
    }

    private void showQr(String table, String link) {
        final Bitmap bitmap;
        try {
            bitmap = TransferQr.bitmap(link);
        } catch (WriterException error) {
            Toast.makeText(owner.requireContext(), "Không thể tạo mã QR gọi món.", Toast.LENGTH_LONG).show();
            return;
        }
        LinearLayout content = paddedColumn();
        ImageView image = new ImageView(owner.requireContext());
        image.setImageBitmap(bitmap);
        image.setContentDescription("QR gọi món dành cho " + table);
        int size = Ui.dp(owner.requireContext(), 220);
        LinearLayout.LayoutParams bounds = new LinearLayout.LayoutParams(size, size);
        bounds.gravity = Gravity.CENTER_HORIZONTAL;
        content.addView(image, bounds);
        Ui.text(content, link, 14).setTextIsSelectable(true);
        new MaterialAlertDialogBuilder(owner.requireContext()).setTitle("QR gọi món · " + table)
                .setView(content).setNegativeButton("Đóng", null)
                .setPositiveButton("In QR", (view, which) -> {
                    ByteArrayOutputStream data = new ByteArrayOutputStream();
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, data);
                    String name = TextUtils.htmlEncode(table);
                    String html = "<!doctype html><html lang='vi'><meta charset='utf-8'><body>"
                            + "<h1>Gọi món · " + name + "</h1><p>Kết nối Wi-Fi của cửa hàng rồi quét mã.</p>"
                            + "<img width='240' height='240' alt='QR gọi món' src='data:image/png;base64,"
                            + Base64.encodeToString(data.toByteArray(), Base64.NO_WRAP) + "'>"
                            + "<p>" + TextUtils.htmlEncode(link) + "</p></body></html>";
                    ReceiptPrint.printDocument(owner.requireActivity(), "QR gọi món " + table, html);
                }).show();
    }

    void pending() {
        if (owner.accounts().current() == null) {
            return;
        }
        LinearLayout list = paddedColumn();
        ScrollView scroll = new ScrollView(owner.requireContext());
        scroll.addView(list);
        AlertDialog dialog = new MaterialAlertDialogBuilder(owner.requireContext())
                .setTitle("Yêu cầu gọi món").setView(scroll).setPositiveButton("Đóng", null).show();
        LiveData<List<WebOrder>> pending = owner.model().repository.pendingWebOrders();
        Observer<List<WebOrder>> update = orders -> {
            list.removeAllViews();
            if (orders.isEmpty()) {
                Ui.muted(list, "Chưa có yêu cầu chờ xác nhận.", 15);
            }
            for (WebOrder request : orders) {
                LinearLayout card = Ui.card(list);
                Ui.emphasis(card, request.tableName, 19);
                Ui.muted(card, Ui.stamp(request.createdAt), 14);
                for (WebOrderItems.Line line : WebOrderItems.decode(request.items)) {
                    Ui.text(card, line.name() + " × " + line.quantity() + " · " + Ui.money(line.price()), 15);
                }
                if (!request.note.isEmpty()) {
                    Ui.text(card, "Ghi chú khách gửi", 15);
                    Ui.text(card, request.note, 15);
                }
                Ui.button(card, "Xác nhận món", () -> resolve(request, true));
                Ui.quiet(card, "Từ chối", () -> new MaterialAlertDialogBuilder(owner.requireContext())
                        .setTitle("Từ chối yêu cầu của " + request.tableName + "?")
                        .setNegativeButton("Quay lại", null)
                        .setPositiveButton("Từ chối", (view, which) -> resolve(request, false)).show());
            }
        };
        dialog.setOnDismissListener(view -> pending.removeObserver(update));
        pending.observe(owner.getViewLifecycleOwner(), update);
    }

    private void resolve(WebOrder request, boolean accepted) {
        if (owner.accounts().current() != null) {
            owner.model().write(() -> owner.model().repository.resolveWebOrder(request.id, accepted));
        }
    }

    private LinearLayout paddedColumn() {
        LinearLayout column = Ui.column(owner.requireContext());
        int padding = Ui.dp(owner.requireContext(), 20);
        column.setPadding(padding, 0, padding, padding);
        return column;
    }
}
