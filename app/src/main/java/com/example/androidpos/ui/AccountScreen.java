package com.example.androidpos.ui;

import android.content.Intent;
import android.text.InputType;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;

import com.example.androidpos.data.repository.Accounts;
import com.example.androidpos.ui.dashboard.MainActivity;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.Arrays;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.BiConsumer;

public final class AccountScreen {
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor();
    private static final int PASSWORD = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD;

    public static final class Session extends ViewModel {
        private final MutableLiveData<Accounts.Account> account = new MutableLiveData<>();
    }

    private final MainActivity activity;
    private final Accounts accounts;
    private final Session session;

    public AccountScreen(MainActivity activity) {
        this.activity = activity;
        accounts = new Accounts(activity);
        session = new ViewModelProvider(activity).get(Session.class);
    }

    public Accounts.Account current() {
        return session.account.getValue();
    }

    public void observeSession(Runnable changed) {
        session.account.observe(activity, account -> changed.run());
    }

    public void logout() {
        session.account.setValue(null);
    }

    public LinearLayout loginView() {
        LinearLayout root = Ui.column(activity);
        LinearLayout content = Ui.scroll(root);
        int padding = Ui.dp(activity, 24);
        content.setPadding(padding, padding, padding, padding);
        Ui.heading(content, "Thu ngân POS");
        boolean setup = accounts.needsOwner();
        LinearLayout form = Ui.card(content);
        if (setup) {
            Ui.emphasis(form, "Đăng ký chủ cửa hàng", 22);
            Ui.muted(form, "Tạo tài khoản chủ để bắt đầu. Chủ cửa hàng có thể tạo thêm tài khoản nhân viên.", 15);
        }
        fields(form, setup ? "Đăng ký" : "Đăng nhập", (username, password) -> {
            Accounts.Account account = setup ? accounts.registerOwner(username, password)
                    : accounts.login(username, password);
            session.account.postValue(account);
        });
        Ui.outlined(content, "Khách hàng gọi món", () ->
                activity.startActivity(new Intent(activity, GuestOrderActivity.class)));
        return root;
    }

    void registerEmployee() {
        Accounts.Account owner = current();
        LinearLayout form = Ui.column(activity);
        int padding = Ui.dp(activity, 20);
        form.setPadding(padding, 0, padding, padding);
        AlertDialog dialog = new MaterialAlertDialogBuilder(activity)
                .setTitle("Đăng ký tài khoản nhân viên").setView(form)
                .setNegativeButton("Đóng", null).create();
        fields(form, "Tạo tài khoản nhân viên", (username, password) -> {
            accounts.registerEmployee(owner, username, password);
            activity.runOnUiThread(() -> {
                if (!activity.isDestroyed() && !activity.isFinishing()) {
                    dialog.dismiss();
                    Toast.makeText(activity, "Đã tạo tài khoản nhân viên.", Toast.LENGTH_SHORT).show();
                }
            });
        });
        dialog.show();
    }

    private void fields(LinearLayout form, String action, BiConsumer<String, char[]> submit) {
        EditText username = Ui.field(form, "Tên đăng nhập", "",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        EditText password = Ui.field(form, "Mật khẩu", "", PASSWORD);
        TextView error = Ui.muted(form, "", 15);
        MaterialButton button = Ui.button(form, action, () -> {});
        button.setOnClickListener(view -> {
            button.setEnabled(false);
            error.setText("");
            String name = username.getText().toString();
            char[] secret = new char[password.length()];
            password.getText().getChars(0, secret.length, secret, 0);
            WORKER.execute(() -> {
                try {
                    submit.accept(name, secret);
                } catch (IllegalArgumentException | IllegalStateException failure) {
                    activity.runOnUiThread(() -> {
                        error.setText(failure.getMessage());
                        button.setEnabled(true);
                    });
                } finally {
                    Arrays.fill(secret, '\0');
                }
            });
        });
    }
}
