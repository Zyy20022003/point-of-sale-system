package com.example.androidpos.ui;

import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.ParcelFileDescriptor;
import android.print.PageRange;
import android.print.PrintAttributes;
import android.print.PrintDocumentAdapter;
import android.print.PrintManager;
import android.text.TextUtils;
import android.util.Base64;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import com.example.androidpos.data.local.Sale;
import com.example.androidpos.data.local.SaleItem;
import com.example.androidpos.domain.VietQr;
import com.google.zxing.WriterException;

import java.io.ByteArrayOutputStream;
import java.util.List;

final class ReceiptPrint {
    private ReceiptPrint() {}

    static void print(Activity activity, Sale sale, List<SaleItem> items) {
        printDocument(activity, "Hóa đơn " + sale.code, html(activity, sale, items));
    }

    static void printDocument(Activity activity, String title, String html) {
        PrintManager manager = (PrintManager) activity.getSystemService(Context.PRINT_SERVICE);
        if (manager == null) {
            Toast.makeText(activity, "Dịch vụ in Android chưa sẵn sàng.", Toast.LENGTH_LONG).show();
            return;
        }
        WebView document = new WebView(activity);
        document.getSettings().setBlockNetworkLoads(true);
        document.setWebViewClient(new WebViewClient() {
            @Override public void onPageFinished(WebView view, String url) {
                view.setWebViewClient(new WebViewClient());
                if (activity.isFinishing() || activity.isDestroyed()) {
                    view.destroy();
                    return;
                }
                PrintDocumentAdapter adapter = view.createPrintDocumentAdapter(title);
                manager.print(title, new PrintDocumentAdapter() {
                    @Override public void onStart() {
                        adapter.onStart();
                    }

                    @Override public void onLayout(PrintAttributes oldAttributes, PrintAttributes newAttributes,
                                                    CancellationSignal cancellation, LayoutResultCallback callback,
                                                    Bundle extras) {
                        adapter.onLayout(oldAttributes, newAttributes, cancellation, callback, extras);
                    }

                    @Override public void onWrite(PageRange[] pages, ParcelFileDescriptor destination,
                                                   CancellationSignal cancellation, WriteResultCallback callback) {
                        adapter.onWrite(pages, destination, cancellation, callback);
                    }

                    @Override public void onFinish() {
                        adapter.onFinish();
                        view.destroy();
                    }
                }, null);
            }
        });
        document.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null);
    }

    static String html(Context context, Sale sale, List<SaleItem> items) {
        boolean paid = "PAID".equals(sale.status);
        StringBuilder html = new StringBuilder("""
                <!doctype html><html lang="vi"><meta charset="utf-8">
                <style>
                body { font: 11pt sans-serif; color: black; }
                h1 { font-size: 16pt; margin: 0; }
                p { margin: 4pt 0; overflow-wrap: anywhere; }
                table { width: 100%; border-collapse: collapse; margin: 10pt 0; }
                th, td { text-align: right; padding: 4pt 2pt; border-bottom: 1px solid #aaa; }
                th:first-child, td:first-child { text-align: left; overflow-wrap: anywhere; }
                tr, section { break-inside: avoid; }
                thead { display: table-header-group; }
                img { width: 36mm; max-width: 100%; }
                </style><body><h1>Hóa đơn</h1>
                """);
        paragraph(html, PosFragment.tableLabel(sale.tableName) + " · " + Ui.status(sale.status));
        paragraph(html, "Mã đơn " + sale.code);
        paragraph(html, "Tạo lúc " + Ui.stamp(sale.createdAt));
        html.append("<table><thead><tr><th>Món</th><th>SL</th><th>Đơn giá</th><th>Thành tiền</th>"
                + "</tr></thead><tbody>");
        for (SaleItem item : items) {
            html.append("<tr><td>").append(TextUtils.htmlEncode(item.productName))
                    .append("</td><td>").append(item.quantity)
                    .append("</td><td>").append(Ui.money(item.unitPrice))
                    .append("</td><td>").append(Ui.money(item.lineTotal)).append("</td></tr>");
        }
        html.append("</tbody></table><section>");
        paragraph(html, "Tổng cộng " + Ui.money(sale.total));
        if (paid) {
            paragraph(html, "Thanh toán " + Ui.payment(sale.paymentMethod));
            if (sale.paidAt != null) {
                paragraph(html, "Đã thu lúc " + Ui.stamp(sale.paidAt));
            }
            if (sale.customerPaid != null && sale.change != null) {
                paragraph(html, "Khách đưa " + Ui.money(sale.customerPaid) + " · Tiền thừa " + Ui.money(sale.change));
            }
        } else if (sale.total > 0) {
            appendTransfer(html, context, sale);
        }
        return html.append("</section></body></html>").toString();
    }

    private static void appendTransfer(StringBuilder html, Context context, Sale sale) {
        try {
            VietQr.Recipient recipient = new TransferQr(context).recipient();
            if (recipient == null) {
                paragraph(html, "Chưa cấu hình tài khoản nhận VietQR.");
                return;
            }
            String payload = VietQr.payload(recipient, sale.total, sale.code);
            Bitmap qr = TransferQr.bitmap(payload);
            ByteArrayOutputStream png = new ByteArrayOutputStream();
            try {
                if (!qr.compress(Bitmap.CompressFormat.PNG, 100, png)) {
                    paragraph(html, "Không thể tạo ảnh VietQR cho đơn này.");
                    return;
                }
            } finally {
                qr.recycle();
            }
            paragraph(html, "Chuyển khoản · BIN " + recipient.bankBin() + " · TK " + recipient.account());
            paragraph(html, "Nội dung " + VietQr.reference(sale.code));
            html.append("<img alt=\"Mã VietQR\" src=\"data:image/png;base64,")
                    .append(Base64.encodeToString(png.toByteArray(), Base64.NO_WRAP)).append("\">");
        } catch (IllegalArgumentException | WriterException error) {
            paragraph(html, "Không thể tạo VietQR cho đơn này.");
        }
    }

    private static void paragraph(StringBuilder html, String text) {
        html.append("<p>").append(TextUtils.htmlEncode(text)).append("</p>");
    }
}
