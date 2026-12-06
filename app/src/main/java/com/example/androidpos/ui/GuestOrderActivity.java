package com.example.androidpos.ui;

import android.os.Bundle;
import android.text.InputType;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;

import com.example.androidpos.R;
import com.example.androidpos.data.local.Product;
import com.example.androidpos.data.repository.PosRepository;
import com.example.androidpos.domain.DiningTable;
import com.google.android.material.button.MaterialButton;

import java.util.LinkedHashMap;
import java.util.Map;

public final class GuestOrderActivity extends AppCompatActivity {
    public static final class Draft extends ViewModel {
        private final Map<Long, Integer> items = new LinkedHashMap<>();
        private final ProductGrid.Filters filters = new ProductGrid.Filters();
        private final MutableLiveData<String> submission = new MutableLiveData<>();
        private String tableName = "";
        private boolean reviewing;
        private boolean sending;
        private String sentTable;
    }

    private Draft draft;
    private LinearLayout page;
    private PosViewModel model;
    private PosRepository.Snapshot catalog;
    private String loadError;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        setContentView(R.layout.fragment_pos);
        page = findViewById(R.id.page);
        int left = page.getPaddingLeft();
        int top = page.getPaddingTop();
        int right = page.getPaddingRight();
        int bottom = page.getPaddingBottom();
        ViewCompat.setOnApplyWindowInsetsListener(page, (view, insets) -> {
            Insets safe = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout() | WindowInsetsCompat.Type.ime());
            view.setPadding(left + safe.left, top + safe.top, right + safe.right, bottom + safe.bottom);
            return WindowInsetsCompat.CONSUMED;
        });

        ViewModelProvider models = new ViewModelProvider(this);
        draft = models.get(Draft.class);
        model = models.get(PosViewModel.class);
        render();
        model.state().observe(this, snapshot -> {
            catalog = snapshot;
            render();
        });
        model.errors().observe(this, message -> {
            loadError = message;
            render();
        });
        draft.submission.observe(this, message -> render());
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() {
                back();
            }
        });
    }

    private void back() {
        if (draft.sending) {
            return;
        }
        if (draft.reviewing && draft.sentTable == null) {
            draft.reviewing = false;
            render();
        } else {
            finish();
        }
    }

    private void render() {
        page.removeAllViews();
        Ui.heading(page, "Khách hàng gọi món");
        if (draft.sentTable != null) {
            Ui.emphasis(page, "Đã gửi món tới " + draft.sentTable, 20);
            Ui.button(page, "Gọi thêm món", () -> {
                draft.sentTable = null;
                draft.reviewing = false;
                draft.submission.setValue(null);
                model.refresh();
            });
            Ui.quiet(page, "Về màn hình đăng nhập", this::finish);
        } else if (catalog == null) {
            Ui.text(page, loadError == null ? "Đang tải thực đơn…" : loadError, 16);
            if (loadError != null) {
                Ui.button(page, "Thử lại", model::refresh);
            }
        } else if (draft.reviewing) {
            review();
        } else {
            menu();
        }
    }

    private void menu() {
        MaterialButton review = Ui.outlined(page, "Xem món đã chọn (" + draft.items.size() + ")", () -> {
            draft.reviewing = true;
            render();
        });
        review.setEnabled(!draft.items.isEmpty());
        ProductGrid.add(page, model, catalog, draft.filters, true,
                Math.max(1, getResources().getConfiguration().screenWidthDp / 165), product -> {
                    draft.items.merge(product.id, 1, Integer::sum);
                    review.setText("Xem món đã chọn (" + draft.items.size() + ")");
                    review.setEnabled(true);
                });
    }

    private void review() {
        LinearLayout content = Ui.scroll(page);
        Ui.heading(content, "Món đã chọn");
        EditText table = Ui.field(content, "Tên bàn (ví dụ Bàn 5)",
                draft.tableName, InputType.TYPE_CLASS_TEXT);
        table.setEnabled(!draft.sending);
        Ui.whenTextChanges(table, name -> draft.tableName = name);
        String error = draft.submission.getValue();
        if (error != null) {
            Ui.text(content, error, 16);
        }
        for (Product product : catalog.products()) {
            Integer quantity = draft.items.get(product.id);
            if (quantity != null) {
                LinearLayout item = Ui.card(content);
                TextView label = Ui.emphasis(item, product.name + " × " + quantity, 17);
                Ui.muted(item, Ui.money(product.price) + " / món", 15);
                LinearLayout controls = Ui.row(this);
                item.addView(controls);
                MaterialButton minus = Ui.outlined(controls, "−", () -> {
                    int count = draft.items.get(product.id);
                    if (count == 1) {
                        draft.items.remove(product.id);
                        render();
                    } else {
                        draft.items.put(product.id, count - 1);
                        label.setText(product.name + " × " + (count - 1));
                    }
                });
                minus.setContentDescription("Giảm số lượng " + product.name);
                minus.setEnabled(!draft.sending);
                MaterialButton plus = Ui.outlined(controls, "+", () -> {
                    int count = draft.items.merge(product.id, 1, Integer::sum);
                    label.setText(product.name + " × " + count);
                });
                plus.setContentDescription("Tăng số lượng " + product.name);
                plus.setEnabled(!draft.sending && product.active);
            }
        }
        Ui.button(content, draft.sending ? "Đang gửi món…" : "Gửi món", () -> send(table))
                .setEnabled(!draft.sending && !draft.items.isEmpty());
        Ui.quiet(content, "Quay lại thực đơn", this::back).setEnabled(!draft.sending);
    }

    private void send(EditText field) {
        String table;
        try {
            table = DiningTable.requireName(draft.tableName);
        } catch (IllegalArgumentException error) {
            field.setError(error.getMessage());
            return;
        }
        Draft pending = draft;
        Map<Long, Integer> items = new LinkedHashMap<>(pending.items);
        pending.sending = true;
        pending.submission.setValue(null);
        PosRepository repository = model.repository;
        model.query(() -> {
            repository.submitGuestOrder(table, items);
            return table;
        }, submitted -> {
            pending.items.clear();
            pending.sending = false;
            pending.sentTable = submitted;
            pending.submission.setValue(null);
        }, error -> {
            pending.sending = false;
            pending.submission.setValue(error);
            model.refresh();
        });
    }
}
