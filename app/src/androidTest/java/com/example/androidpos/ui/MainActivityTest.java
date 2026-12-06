package com.example.androidpos.ui;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.closeSoftKeyboard;
import static androidx.test.espresso.action.ViewActions.replaceText;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withHint;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.os.SystemClock;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.example.androidpos.R;
import com.example.androidpos.data.repository.Accounts;
import com.example.androidpos.ui.dashboard.MainActivity;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.concurrent.atomic.AtomicBoolean;

@RunWith(AndroidJUnit4.class)
public final class MainActivityTest {
    @Test public void exposesMainNavigationAfterSignIn() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        boolean setup = new Accounts(context).needsOwner();
        try (ActivityScenario<MainActivity> activity = ActivityScenario.launch(MainActivity.class)) {
            onView(withHint("Tên đăng nhập")).perform(replaceText("pos-test"));
            onView(withHint("Mật khẩu")).perform(replaceText("matkhau123"), closeSoftKeyboard());
            onView(withText(setup ? "Đăng ký" : "Đăng nhập")).perform(click());
            AtomicBoolean authenticated = new AtomicBoolean();
            long deadline = SystemClock.uptimeMillis() + 10_000;
            do {
                activity.onActivity(screen -> authenticated.set(screen.accounts().current() != null));
                if (!authenticated.get()) {
                    SystemClock.sleep(50);
                }
            } while (!authenticated.get() && SystemClock.uptimeMillis() < deadline);
            assertTrue(authenticated.get());

            onView(withId(R.id.nav_products)).check(matches(isDisplayed())).perform(click());
            onView(withId(R.id.nav_order)).check(matches(isDisplayed())).perform(click());
            onView(withId(R.id.nav_history)).check(matches(isDisplayed())).perform(click());
            onView(withId(R.id.nav_statistics)).check(matches(isDisplayed())).perform(click());
            onView(withId(R.id.nav_home)).check(matches(isDisplayed())).perform(click());
            onView(withText("Thu ngân POS")).check(matches(isDisplayed()));
        }
    }
}
