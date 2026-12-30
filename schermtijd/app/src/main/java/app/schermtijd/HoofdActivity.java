package app.schermtijd;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Startscherm: alle apps met de tijd die over is, en de bloktijden. */
public class HoofdActivity extends Activity {
    private final Handler klok = new Handler(Looper.getMainLooper());
    private final Runnable tik = new Runnable() {
        @Override public void run() { ververs(); klok.postDelayed(this, 1000); }
    };
    private final Lijst lijst = new Lijst();
    private TextView totaal, tabApps, tabGroep, tabBlok;
    private LinearLayout toegang, blokken, groepen;
    private View appsDeel, groepDeel, blokDeel;
    private EditText zoek;
    private int tab;
    private boolean hadToegang;
    private String toegangStand = "", groepStand = "";

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(Ui.dp(this, 16), Ui.dp(this, 12), Ui.dp(this, 16), 0);
        l.setFocusableInTouchMode(true);

        l.addView(Ui.tekst(this, "Vandaag", 14, R.color.zacht, false));
        totaal = Ui.tekst(this, "", 32, R.color.tekst, true);
        l.addView(totaal);
        toegang = Ui.kaart(this);
        l.addView(toegang, Ui.breed(this, 12));

        LinearLayout tabs = Ui.rij(this);
        tabs.setBackground(Ui.vlak(this, R.color.lijn, 12));
        tabs.setPadding(Ui.dp(this, 3), Ui.dp(this, 3), Ui.dp(this, 3), Ui.dp(this, 3));
        tabApps = Ui.knop(this, "Apps", false, v -> kies(0));
        tabGroep = Ui.knop(this, "Categorieën", false, v -> kies(1));
        tabBlok = Ui.knop(this, "Bloktijden", false, v -> kies(2));
        for (TextView t : new TextView[]{tabApps, tabGroep, tabBlok}) {
            t.setTextSize(15);
            t.setPadding(0, 0, 0, 0);
        }
        tabs.addView(tabApps, Ui.rest());
        tabs.addView(tabGroep, Ui.rest());
        tabs.addView(tabBlok, Ui.rest());
        l.addView(tabs, Ui.breed(this, 12));

        LinearLayout apps = new LinearLayout(this);
        apps.setOrientation(LinearLayout.VERTICAL);
        zoek = new EditText(this);
        zoek.setHint("Zoek een app");
        zoek.setHintTextColor(getColor(R.color.zacht));
        zoek.setTextSize(16);
        zoek.setSingleLine();
        zoek.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        zoek.setBackground(Ui.vlak(this, R.color.kaart, 12));
        zoek.setPadding(Ui.dp(this, 16), Ui.dp(this, 12), Ui.dp(this, 16), Ui.dp(this, 12));
        zoek.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(Editable s) { ververs(); }
        });
        apps.addView(zoek, Ui.breed(this, 12));
        ListView lv = new ListView(this);
        lv.setAdapter(lijst);
        lv.setDivider(null);
        lv.setDividerHeight(Ui.dp(this, 8));
        lv.setVerticalScrollBarEnabled(false);
        lv.setClipToPadding(false);
        lv.setPadding(0, 0, 0, Ui.dp(this, 16));
        lv.setSelector(android.R.color.transparent);
        lv.setOnItemClickListener((p, v, i, id) -> startActivity(AppActivity.voor(this, lijst.apps.get(i).id)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, 0, 1);
        lp.topMargin = Ui.dp(this, 8);
        apps.addView(lv, lp);
        appsDeel = apps;
        l.addView(apps, new LinearLayout.LayoutParams(-1, 0, 1));

        groepen = new LinearLayout(this);
        groepDeel = deel(l, groepen);
        blokken = new LinearLayout(this);
        blokDeel = deel(l, blokken);

        Ui.randen(l);
        setContentView(l);
        kies(b == null ? 0 : b.getInt("tab"));
    }

    private View deel(LinearLayout l, LinearLayout kolom) {
        kolom.setOrientation(LinearLayout.VERTICAL);
        kolom.setPadding(0, 0, 0, Ui.dp(this, 16));
        ScrollView s = new ScrollView(this);
        s.addView(kolom);
        l.addView(s, new LinearLayout.LayoutParams(-1, 0, 1));
        return s;
    }

    @Override
    protected void onSaveInstanceState(Bundle b) {
        super.onSaveInstanceState(b);
        b.putInt("tab", tab);
    }

    @Override
    protected void onResume() {
        super.onResume();
        toonBlokken();
        groepStand = "";
        Apps.laad(this, this::ververs);
        tik.run();
    }

    @Override
    protected void onPause() {
        super.onPause();
        klok.removeCallbacks(tik);
    }

    void kies(int nr) {
        tab = nr;
        View[] deel = {appsDeel, groepDeel, blokDeel};
        TextView[] knop = {tabApps, tabGroep, tabBlok};
        for (int i = 0; i < 3; i++) {
            deel[i].setVisibility(i == nr ? View.VISIBLE : View.GONE);
            stijlTab(knop[i], i == nr);
        }
    }

    private void stijlTab(TextView t, boolean aan) {
        t.setBackground(aan ? Ui.vlak(this, R.color.kaart, 10) : null);
        t.setTextColor(getColor(aan ? R.color.tekst : R.color.zacht));
        t.setSelected(aan);
    }

    void ververs() {
        boolean mag = Toegang.gebruik(this);
        if (mag && !hadToegang) {
            Meter.opnieuw();
            WaakService.start(this);
        }
        hadToegang = mag;
        if (mag) Meter.bijwerken(this);
        toonToegang();
        lijst.bereken();
        toonGroepen();
        totaal.setText(Tijd.duur(lijst.totaal));
    }

    // --- toestemmingen ---

    private void toonToegang() {
        boolean g = Toegang.gebruik(this), o = Toegang.overlay(this), m = Toegang.meldingen(this), a = Toegang.accu(this);
        String stand = "" + g + o + m + a;
        if (stand.equals(toegangStand)) return;
        toegangStand = stand;
        toegang.removeAllViews();
        toegang.setVisibility(g && o && m && a ? View.GONE : View.VISIBLE);
        int nr = (g ? 1 : 0) + (o ? 1 : 0) + (m ? 1 : 0) + (a ? 1 : 0) + 1;
        toegang.addView(Ui.tekst(this, "Instellen, stap " + nr + " van 4", 14, R.color.zacht, false));
        // Eén stap tegelijk, zodat het scherm rustig blijft.
        if (!g) {
            stap("Gebruikstoegang", "Nodig om te zien hoe lang je elke app gebruikt. Kies Schermtijd en zet het aan.",
                    v -> Toegang.vraagGebruik(this));
            hulp();
        } else if (!o) {
            stap("Over andere apps tonen", "Nodig om een app te sluiten als de tijd op is.", v -> Toegang.vraagOverlay(this));
            hulp();
        } else if (!m) {
            stap("Meldingen", "Voor een seintje als je nog 5 minuten hebt, en de tijd over in je meldingenbalk.", v -> {
                if (Build.VERSION.SDK_INT >= 33 && !getPreferences(0).getBoolean("gevraagd", false)) {
                    getPreferences(0).edit().putBoolean("gevraagd", true).apply();
                    requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
                } else Toegang.vraagMeldingen(this);
            });
        } else if (!a) {
            stap("Op de achtergrond actief blijven", "Anders kan Android de bewaking stoppen om accu te sparen.",
                    v -> Toegang.vraagAccu(this));
        }
    }

    private void stap(String kop, String uitleg, View.OnClickListener klik) {
        toegang.addView(Ui.tekst(this, kop, 18, R.color.tekst, true), Ui.breed(this, 2));
        toegang.addView(Ui.tekst(this, uitleg, 14, R.color.zacht, false), Ui.breed(this, 2));
        toegang.addView(Ui.knop(this, "Toestaan", true, klik), Ui.breed(this, 12));
    }

    private void hulp() {
        if (Build.VERSION.SDK_INT < 33) return;
        toegang.addView(Ui.tekst(this, "Is de schakelaar grijs of staat er \"Beperkte instelling\"? Open App-info, tik rechtsboven "
                + "op ⋮ en kies \"Beperkte instellingen toestaan\". Probeer het daarna opnieuw.", 13, R.color.zacht, false), Ui.breed(this, 12));
        toegang.addView(Ui.knop(this, "App-info openen", false, v -> Toegang.appInfo(this)), Ui.breed(this, 8));
    }

    // --- categorieën ---

    private void toonGroepen() {
        Regels r = Regels.van(this);
        Map<String, Long> gebruik = Meter.vandaag();
        long nu = Tijd.nu();
        StringBuilder stand = new StringBuilder("s").append(Apps.lijst.size()).append(tekst(r.alles, gebruik, nu));
        for (Groep g : r.groepen) stand.append('|').append(g.naam).append(tekst(g, gebruik, nu));
        if (stand.toString().equals(groepStand)) return;
        groepStand = stand.toString();
        groepen.removeAllViews();
        groepKaart(r.alles, -1, gebruik, nu);
        for (int i = 0; i < r.groepen.size(); i++) groepKaart(r.groepen.get(i), i, gebruik, nu);
        if (r.groepen.isEmpty()) {
            groepen.addView(Ui.tekst(this, "Zet apps bij elkaar in een categorie om ze in één keer uit te zetten.",
                    15, R.color.zacht, false), Ui.breed(this, 16));
            groepen.addView(Ui.knop(this, "Categorie Socials maken", true, v -> startActivity(
                    new Intent(this, GroepActivity.class).putExtra("socials", true))), Ui.breed(this, 12));
        }
        groepen.addView(Ui.knop(this, "Categorie toevoegen", !r.groepen.isEmpty(),
                v -> startActivity(new Intent(this, GroepActivity.class))), Ui.breed(this, r.groepen.isEmpty() ? 8 : 16));
    }

    private String tekst(Groep g, Map<String, Long> gebruik, long nu) {
        if (g.uitTot == Groep.TOT_AAN) return "Staat uit";
        if (g.uit(nu)) return "Time-out tot " + Tijd.klok(g.uitTot, ZoneId.systemDefault());
        if (g == Regels.van(this).alles) return "Behalve bellen en instellingen";
        long t = 0;
        for (String a : g.apps) t += gebruik.getOrDefault(a, 0L);
        return g.apps.size() + (g.apps.size() == 1 ? " app" : " apps") + " · " + Tijd.duur(t) + " vandaag";
    }

    private void groepKaart(Groep g, int nr, Map<String, Long> gebruik, long nu) {
        Regels r = Regels.van(this);
        boolean uit = g.uit(nu);
        LinearLayout k = Ui.kaart(this);
        LinearLayout kop = Ui.rij(this);
        LinearLayout links = new LinearLayout(this);
        links.setOrientation(LinearLayout.VERTICAL);
        links.addView(Ui.tekst(this, g.naam, 18, R.color.tekst, true));
        links.addView(Ui.tekst(this, tekst(g, gebruik, nu), 14, uit ? R.color.rood : R.color.zacht, uit));
        kop.addView(links, Ui.rest());
        if (nr >= 0) {
            TextView w = Ui.tekst(this, "Wijzigen", 15, R.color.accent, true);
            w.setMinHeight(Ui.dp(this, 48));
            w.setGravity(android.view.Gravity.CENTER);
            w.setPadding(Ui.dp(this, 12), 0, 0, 0);
            w.setAccessibilityDelegate(Ui.alsKnop());
            w.setOnClickListener(v -> startActivity(new Intent(this, GroepActivity.class).putExtra("nr", nr)));
            kop.addView(w);
        }
        k.addView(kop);
        LinearLayout knoppen = Ui.rij(this);
        if (uit) knoppen.addView(Ui.knop(this, "Weer aanzetten", true, v -> zet(r, g, 0)), Ui.rest());
        else {
            knoppen.addView(Ui.knop(this, "Time-out", false,
                    v -> Ui.vraagTimeout(this, g.naam, tot -> zet(r, g, tot))), Ui.rest());
            if (nr >= 0) {
                LinearLayout.LayoutParams p = Ui.rest();
                p.setMarginStart(Ui.dp(this, 8));
                knoppen.addView(Ui.knop(this, "Uitzetten", false, v -> zet(r, g, Groep.TOT_AAN)), p);
            }
        }
        k.addView(knoppen, Ui.breed(this, 12));
        groepen.addView(k, Ui.breed(this, groepen.getChildCount() == 0 ? 12 : 8));
    }

    private void zet(Regels r, Groep g, long tot) {
        if (g == r.alles && tot != 0) g.apps = Apps.zonderVaste(this);
        r.zetGroep(g, tot);
        ververs();
    }

    // --- bloktijden ---

    private void toonBlokken() {
        blokken.removeAllViews();
        Regels r = Regels.van(this);
        if (r.blokken.isEmpty())
            blokken.addView(Ui.tekst(this, "Met een bloktijd zijn gekozen apps dicht op vaste uren, bijvoorbeeld 's nachts of onder werktijd.",
                    15, R.color.zacht, false), Ui.breed(this, 16));
        for (int i = 0; i < r.blokken.size(); i++) {
            Blok b = r.blokken.get(i);
            int nr = i;
            LinearLayout k = Ui.kaart(this);
            k.setBackground(Ui.tikbaar(this, k.getBackground()));
            LinearLayout rij = Ui.rij(this);
            LinearLayout links = new LinearLayout(this);
            links.setOrientation(LinearLayout.VERTICAL);
            links.addView(Ui.tekst(this, b.naam, 16, R.color.tekst, true));
            links.addView(Ui.tekst(this, b.tijden(), 22, R.color.tekst, true));
            links.addView(Ui.tekst(this, b.dagTekst() + " · " + b.apps.size() + (b.apps.size() == 1 ? " app" : " apps"),
                    14, R.color.zacht, false));
            rij.addView(links, Ui.rest());
            Switch s = new Switch(this);
            s.setChecked(b.aan);
            s.setContentDescription(b.naam + " aan of uit");
            s.setMinHeight(Ui.dp(this, 48));
            s.setOnCheckedChangeListener((v, aan) -> { b.aan = aan; r.bewaar(); });
            rij.addView(s);
            k.addView(rij);
            k.setOnClickListener(v -> startActivity(new Intent(this, BlokActivity.class).putExtra("nr", nr)));
            blokken.addView(k, Ui.breed(this, i == 0 ? 12 : 8));
        }
        blokken.addView(Ui.knop(this, "Bloktijd toevoegen", true,
                v -> startActivity(new Intent(this, BlokActivity.class))), Ui.breed(this, 16));
    }

    // --- lijst met apps ---

    private class Lijst extends BaseAdapter {
        List<Apps.App> apps = new ArrayList<>();
        Map<String, Regels.Status> status = new HashMap<>();
        long totaal;

        void bereken() {
            Regels r = Regels.van(HoofdActivity.this);
            Map<String, Long> gebruik = Meter.vandaag();
            String q = zoek.getText().toString().trim().toLowerCase(Locale.ROOT);
            long nu = Tijd.nu();
            totaal = 0;
            apps = new ArrayList<>();
            status.clear();
            for (Apps.App a : Apps.lijst) {
                long g = gebruik.getOrDefault(a.id, 0L);
                totaal += g;
                if (!a.naam.toLowerCase(Locale.ROOT).contains(q)) continue;
                status.put(a.id, r.status(a.id, g, nu, ZoneId.systemDefault()));
                apps.add(a);
            }
            // Eerst apps met een regel (minste tijd over bovenaan), dan de rest op gebruik.
            apps.sort((a, b) -> {
                Regels.Status x = status.get(a.id), y = status.get(b.id);
                return x.over != y.over ? Long.compare(x.over, y.over) : Long.compare(y.gebruikt, x.gebruikt);
            });
            notifyDataSetChanged();
        }

        @Override public int getCount() { return apps.size(); }
        @Override public Object getItem(int i) { return apps.get(i); }
        @Override public long getItemId(int i) { return i; }

        @Override
        public View getView(int i, View v, ViewGroup ouder) {
            Rij r = v == null ? new Rij() : (Rij) v.getTag();
            Apps.App a = apps.get(i);
            Regels.Status s = status.get(a.id);
            r.icoon.setImageDrawable(a.icoon);
            r.naam.setText(a.naam);
            boolean regel = s.over != Regels.Status.ONBEPERKT;
            r.over.setText(Tijd.stand(s, ZoneId.systemDefault()));
            r.over.setTextColor(getColor(Ui.kleur(s)));
            String sub = Tijd.duur(s.gebruikt) + (s.limiet > 0 ? " van " + Tijd.duur(s.limiet) + " gebruikt" : " vandaag");
            if (s.extra) sub += " · extra tijd";
            else if (regel && !s.geblokkeerd && s.limiet >= 0 && s.straks != null)
                sub += " · dicht om " + Blok.klok(s.straks.van);
            r.sub.setText(sub);
            r.balk.setVisibility(s.limiet > 0 ? View.VISIBLE : View.GONE);
            if (s.limiet > 0) r.balk.zet(s.geblokkeerd ? 0 : 1 - s.gebruikt / (float) s.limiet, Ui.kleur(s));
            return r.kaart;
        }
    }

    private class Rij {
        final LinearLayout kaart = Ui.kaart(HoofdActivity.this);
        final ImageView icoon = new ImageView(HoofdActivity.this);
        final TextView naam = Ui.tekst(HoofdActivity.this, "", 16, R.color.tekst, true);
        final TextView sub = Ui.tekst(HoofdActivity.this, "", 14, R.color.zacht, false);
        final TextView over = Ui.tekst(HoofdActivity.this, "", 17, R.color.accent, true);
        final Ui.Balk balk = new Ui.Balk(HoofdActivity.this);

        Rij() {
            HoofdActivity c = HoofdActivity.this;
            LinearLayout boven = Ui.rij(c);
            boven.addView(icoon, new LinearLayout.LayoutParams(Ui.dp(c, 40), Ui.dp(c, 40)));
            LinearLayout midden = new LinearLayout(c);
            midden.setOrientation(LinearLayout.VERTICAL);
            midden.setPadding(Ui.dp(c, 12), 0, Ui.dp(c, 8), 0);
            naam.setSingleLine();
            naam.setEllipsize(android.text.TextUtils.TruncateAt.END);
            midden.addView(naam);
            midden.addView(sub);
            boven.addView(midden, Ui.rest());
            boven.addView(over);
            kaart.addView(boven);
            LinearLayout.LayoutParams p = Ui.breed(c, 10);
            p.height = Ui.dp(c, 6);
            kaart.addView(balk, p);
            kaart.setTag(this);
        }
    }
}
