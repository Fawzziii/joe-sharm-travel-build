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

    /**
     * The phone save must carry exactly the keys the profile rules accept, and it must fill in a
     * name for an account that has none, so a missing document can be created by the same write.
     */
    @Test
    public void thePhoneWriteCarriesWhatTheProfileRulesNeed() {
        java.util.Map<String,Object> p = CloudStore.phoneProfile("", "qa1201@example.com", "+201000000000");
        assertEquals("qa1201", p.get("name"));
        assertEquals("qa1201@example.com", p.get("email"));
        assertEquals("+201000000000", p.get("phone"));
        assertEquals(3, p.size());
        // A display name wins, and a very long one is cut to the rule's 80 characters.
        assertEquals("QA One", CloudStore.phoneProfile("QA One", "x@y.com", "+2010").get("name"));
        StringBuilder longName = new StringBuilder();
        for (int i = 0; i < 120; i++) longName.append('a');
        assertEquals(80, ((String) CloudStore.phoneProfile(longName.toString(), "x@y.com", "+2010").get("name")).length());
        // No name and no email still produces something the rules accept.
        assertEquals("Traveler", CloudStore.phoneProfile(null, null, "+2010").get("name"));
    }
}
