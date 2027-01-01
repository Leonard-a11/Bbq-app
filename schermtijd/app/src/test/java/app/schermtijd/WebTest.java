package app.schermtijd;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

import android.view.accessibility.AccessibilityNodeInfo;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

@RunWith(RobolectricTestRunner.class)
public class WebTest {
    @Test public void adressen() {
        assertEquals("instagram.com", Web.host("https://www.instagram.com/reels/?x=1"));
        assertEquals("instagram.com", Web.host("\u200eInstagram.com"));
        assertEquals("nu.nl", Web.host(" m.nu.nl/net-binnen"));
        assertEquals("old.reddit.com", Web.host("old.reddit.com:443"));
        assertEquals("m.nl", Web.host("m.nl"));
        for (String s : new String[]{"", "Zoek of typ een URL", "instagram", "hoe werkt nu.nl", "3.14", "about:blank"}) assertNull(s, Web.host(s));
        assertNull(Web.host(null));
    }

    static AccessibilityNodeInfo knoop(String id, String klasse, String tekst, AccessibilityNodeInfo... kinderen) {
        AccessibilityNodeInfo n = AccessibilityNodeInfo.obtain();
        n.setViewIdResourceName(id);
        n.setClassName(klasse);
        n.setText(tekst);
        for (AccessibilityNodeInfo k : kinderen) shadowOf(n).addChild(k);
        return n;
    }

    /** Android geeft alleen verzegelde onderdelen door. */
    static String adres(AccessibilityNodeInfo top) {
        org.robolectric.util.ReflectionHelpers.callInstanceMethod(top, "setSealed",
                org.robolectric.util.ReflectionHelpers.ClassParameter.from(boolean.class, true));
        return WebWacht.adres(top, "x");
    }

    @Test public void vindtAdresbalkMaarLeestPaginaNiet() {
        AccessibilityNodeInfo web = knoop(null, "android.webkit.WebView", "", knoop("x:id/url", "a", "fout.nl"));
        assertEquals("nu.nl/a", adres(knoop(null, "a", null, web, knoop("x:id/addressBar", "a", "nu.nl/a"))));
        assertNull(adres(knoop(null, "a", null, web)));
        AccessibilityNodeInfo typen = knoop("x:id/addressBar", "a", "instagram.com");
        typen.setFocused(true);
        assertNull("tijdens typen niet", adres(knoop(null, "a", null, typen)));
    }
}
