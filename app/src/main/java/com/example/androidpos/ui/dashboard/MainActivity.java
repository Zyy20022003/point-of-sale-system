package com.example.androidpos.ui.dashboard;

import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.view.inputmethod.InputMethodManager;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import com.example.androidpos.R;
import com.example.androidpos.ui.AccountScreen;
import com.example.androidpos.ui.PosFragment;
import com.google.android.material.navigation.NavigationBarView;

public final class MainActivity extends AppCompatActivity {
    private AccountScreen accounts;
    private View loginView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        setContentView(R.layout.activity_main);
        View root = findViewById(R.id.start_screen);
        ViewCompat.setOnApplyWindowInsetsListener(root, (view, windowInsets) -> {
            Insets safeArea = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout() | WindowInsetsCompat.Type.ime());
            view.setPadding(safeArea.left, safeArea.top, safeArea.right, safeArea.bottom);
            return WindowInsetsCompat.CONSUMED;
        });
        accounts = new AccountScreen(this);
        accounts.observeSession(this::renderSession);
        renderSession();
    }

    public AccountScreen accounts() {
        return accounts;
    }

    @Override protected void onPostResume() {
        super.onPostResume();
        boolean showingLogin = loginView != null;
        boolean signedIn = accounts.current() != null;
        if (showingLogin == signedIn) {
            renderSession();
        }
    }

    private void renderSession() {
        if (getSupportFragmentManager().isStateSaved()) {
            return;
        }
        LinearLayout root = findViewById(R.id.start_screen);
        NavigationBarView navigation = findViewById(R.id.navigation);
        View screen = findViewById(R.id.screen);
        PosFragment existing = (PosFragment) getSupportFragmentManager().findFragmentById(R.id.screen);
        if (accounts.current() == null) {
            if (existing != null) {
                navigation.setOnItemSelectedListener(null);
                navigation.setOnItemReselectedListener(null);
                getSupportFragmentManager().beginTransaction().remove(existing).commitNow();
            }
            navigation.setVisibility(View.GONE);
            screen.setVisibility(View.GONE);
            if (loginView == null) {
                loginView = accounts.loginView();
                root.addView(loginView, new LinearLayout.LayoutParams(-1, -1));
            }
            return;
        }
        if (loginView != null) {
            getSystemService(InputMethodManager.class).hideSoftInputFromWindow(loginView.getWindowToken(), 0);
            root.removeView(loginView);
            loginView = null;
        }
        screen.setVisibility(View.VISIBLE);
        navigation.setVisibility(View.VISIBLE);
        navigation.getMenu().findItem(R.id.nav_products).setVisible(accounts.current().owner());
        PosFragment page = existing == null ? new PosFragment() : existing;
        if (existing == null) {
            navigation.setOnItemSelectedListener(null);
            navigation.setOnItemReselectedListener(null);
            navigation.setSelectedItemId(R.id.nav_home);
            getSupportFragmentManager().beginTransaction().replace(R.id.screen, page).commitNow();
        }
        navigation.setOnItemSelectedListener(item -> {
            if (item.getItemId() == R.id.nav_products && !accounts.current().owner()) {
                return false;
            }
            page.show(item.getItemId());
            return true;
        });
        navigation.setOnItemReselectedListener(item -> page.show(item.getItemId()));
    }

    public void navigate(int item) {
        NavigationBarView navigation = findViewById(R.id.navigation);
        navigation.setSelectedItemId(item);
    }
}
