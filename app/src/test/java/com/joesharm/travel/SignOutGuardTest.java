package com.joesharm.travel;

import static org.junit.Assert.*;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/**
 * The two guards that keep a signed-out app from asking for data it cannot save:
 * the login screen never opens on the phone step, and a call that needs a session
 * sends the user to sign in instead of an "Sign in first." dialog.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "en-rUS-xxhdpi")
public class SignOutGuardTest {

    private MainActivity open() {
        MainActivity.testMode = true;
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        a.motion = false;
        a.store.logout();
        return a;
    }

    private static android.view.View findText(android.view.View v, String want) {
        if (v instanceof android.widget.TextView) {
            CharSequence c = ((android.widget.TextView) v).getText();
            if (c != null && want.contentEquals(c)) return v;
        }
        if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                android.view.View r = findText(g.getChildAt(i), want);
                if (r != null) return r;
            }
        }
        return null;
    }

    @Test
    public void signedOutLoginStartsAtTheWelcomeStep() throws Exception {
        MainActivity a = open();
        a.screen = "login";
        a.authMode = "phone";
        android.widget.LinearLayout box = new android.widget.LinearLayout(a);
        box.setOrientation(android.widget.LinearLayout.VERTICAL);
        a.loginScreen(box);
        assertEquals("welcome", a.authMode);
        assertNull("a signed-out screen must not offer the phone field",
                findText(box, a.T("phone_save")));
    }

    @Test
    public void signInFirstGoesToTheLoginScreen() throws Exception {
        MainActivity a = open();
        a.screen = "home";
        a.authMode = "phone";
        a.showError(new IllegalStateException("Sign in first."));
        assertEquals("login", a.screen);
        assertEquals("signin", a.authMode);
    }

    /**
     * A write belongs to the session that exists at that moment, never to the profile object a
     * screen was built with: sign in as A, sign out, sign in as B, and the write goes to B.
     */
    @Test
    public void writesFollowTheLiveSession() {
        assertEquals("uid-B", CloudStore.writeUidOf("uid-B", "uid-A"));
        assertEquals("", CloudStore.writeUidOf(null, "uid-A"));
        assertEquals("uid-B", CloudStore.writeUidOf(" uid-B ", "uid-A"));
    }
}
