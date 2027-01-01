package app.schermtijd;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;

/** Leest het adres in de adresbalk van browsers, en niets anders. Het blokkeren zelf doet WaakService. */
public class WebWacht extends AccessibilityService {
    /** Chrome en verwanten, Samsung, Firefox, Opera, DuckDuckGo. Voor de rest zoekt zoekBalk. */
    private static final String[] BALK = {"url_bar", "location_bar_edit_text", "mozac_browser_toolbar_url_view", "url_field", "omnibarTextInput"};
    /** Zoekvak op een leeg tabblad; dan is er geen adresbalk. */
    private static final String LEEG = "search_box_text";
    private static WebWacht actief;
    private Set<String> browsers = new TreeSet<>();

    @Override
    protected void onServiceConnected() {
        actief = this;
        zoekBrowsers();
    }

    @Override
    public boolean onUnbind(Intent i) {
        actief = null;
        return super.onUnbind(i);
    }

    @Override public void onInterrupt() { }

    /** Af en toe, voor een browser die er later bij is gekomen. */
    static void werkBij() { if (actief != null) actief.zoekBrowsers(); }

    static Set<String> browsers(Context c) {
        Set<String> s = new TreeSet<>();
        for (ResolveInfo r : c.getPackageManager().queryIntentActivities(new Intent(Intent.ACTION_VIEW, Uri.parse("http://"))
                .addCategory(Intent.CATEGORY_BROWSABLE), PackageManager.MATCH_ALL)) s.add(r.activityInfo.packageName);
        s.remove(c.getPackageName());
        return s;
    }

    private void zoekBrowsers() {
        Set<String> nu = browsers(this);
        if (nu.equals(browsers)) return;
        browsers = nu;
        AccessibilityServiceInfo i = getServiceInfo();
        if (i == null) return;
        // Een lege lijst zou "alle apps" betekenen.
        i.packageNames = nu.isEmpty() ? new String[]{getPackageName()} : nu.toArray(new String[0]);
        setServiceInfo(i);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent e) {
        if (e.getPackageName() == null) return;
        String app = e.getPackageName().toString();
        if (!browsers.contains(app)) return;
        AccessibilityNodeInfo top = getRootInActiveWindow();
        if (top == null || !app.contentEquals(top.getPackageName() == null ? "" : top.getPackageName())) return;
        String tekst = adres(top, app);
        // Niets gevonden: de balk is weggeschoven of je bent aan het typen. Dan geldt het vorige adres nog.
        boolean anders = tekst != null && Web.gezien(this, app, Web.host(tekst));
        if (anders || e.getEventType() == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) WaakService.kijkNu();
    }

    /** De tekst in de adresbalk, "" voor een leeg tabblad, of null als het niet te zien is. */
    static String adres(AccessibilityNodeInfo top, String app) {
        for (String b : BALK) {
            List<AccessibilityNodeInfo> l = top.findAccessibilityNodeInfosByViewId(app + ":id/" + b);
            if (l != null && !l.isEmpty()) return tekst(l.get(0));
        }
        List<AccessibilityNodeInfo> leeg = top.findAccessibilityNodeInfosByViewId(app + ":id/" + LEEG);
        if (leeg != null && !leeg.isEmpty()) return "";
        return zoekBalk(top, new int[]{300});
    }

    private static String tekst(AccessibilityNodeInfo n) {
        if (n.isFocused()) return null;
        return n.getText() == null || n.isShowingHintText() ? "" : n.getText().toString();
    }

    /** Onbekende browser: zoek een adresbalk aan de naam van het onderdeel. De pagina zelf blijft buiten beschouwing. */
    private static String zoekBalk(AccessibilityNodeInfo n, int[] over) {
        if (n == null || over[0]-- <= 0 || "android.webkit.WebView".contentEquals(n.getClassName() == null ? "" : n.getClassName())) return null;
        String naam = n.getViewIdResourceName();
        if (naam != null) {
            naam = naam.substring(naam.indexOf('/') + 1).toLowerCase(Locale.ROOT);
            if (naam.contains("url") || naam.contains("address") || naam.contains("location") || naam.contains("omni")) {
                String t = tekst(n);
                if (Web.host(t) != null) return t;
            }
        }
        for (int i = 0; i < n.getChildCount(); i++) {
            String t = zoekBalk(n.getChild(i), over);
            if (t != null) return t;
        }
        return null;
    }
}
