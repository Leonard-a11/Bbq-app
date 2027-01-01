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
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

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
    private TextView totaal, vergelijk;
    /** Schuivende delen; die lopen onder de zwevende balk door. */
    private final List<View> rollen = new ArrayList<>();
    private final ImageView[] navIcoon = new ImageView[5];
    private final TextView[] navTekst = new TextView[5];
    private Inzicht inzicht;
    private GrillTab grill;
    private long gemiddeld = -1, meestWeek;
    private Apps.App meest;
    private LinearLayout toegang, tip, blokken, groepen;
    private View appsDeel, groepDeel, blokDeel, inzichtDeel, grillDeel;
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

        LinearLayout top = Ui.rij(this);
        LinearLayout cijfers = new LinearLayout(this);
        cijfers.setOrientation(LinearLayout.VERTICAL);
        cijfers.addView(Ui.tekst(this, "Vandaag", 14, R.color.zacht, false));
        totaal = Ui.tekst(this, "", 36, R.color.tekst, false);
        totaal.setTypeface(android.graphics.Typeface.create("sans-serif-light", android.graphics.Typeface.NORMAL));
        cijfers.addView(totaal);
        top.addView(cijfers, Ui.rest());
        TextView pauze = Ui.knop(this, "Time-out", true, v -> kiesTimeout());
        LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(-2, -2);
        pp.setMarginEnd(Ui.dp(this, 8));
        top.addView(pauze, pp);
        ImageView instel = new ImageView(this);
        instel.setImageResource(R.drawable.nav_instel);
        instel.setColorFilter(getColor(R.color.tekst));
        instel.setScaleType(ImageView.ScaleType.CENTER);
        instel.setContentDescription("Instellingen");
        instel.setBackground(Ui.tikbaar(this, Ui.vlak(this, R.color.kaart, 24)));
        instel.setOnClickListener(v -> Slot.start(this, new Intent(this, InstellingenActivity.class)));
        top.addView(instel, new LinearLayout.LayoutParams(Ui.dp(this, 48), Ui.dp(this, 48)));
        l.addView(top);
        vergelijk = Ui.tekst(this, "", 14, R.color.zacht, false);
        l.addView(vergelijk);
        toegang = Ui.kaart(this);
        l.addView(toegang, Ui.breed(this, 12));

        LinearLayout apps = new LinearLayout(this);
        apps.setOrientation(LinearLayout.VERTICAL);
        zoek = new EditText(this);
        zoek.setHint("Zoek een app");
        zoek.setHintTextColor(getColor(R.color.zacht));
        zoek.setTextSize(16);
        zoek.setSingleLine();
        zoek.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        zoek.setBackground(Ui.vlak(this, R.color.kaart, 24));
        zoek.setPadding(Ui.dp(this, 16), Ui.dp(this, 12), Ui.dp(this, 16), Ui.dp(this, 12));
        zoek.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(Editable s) { ververs(); }
        });
        tip = Ui.kaart(this);
        tip.setVisibility(View.GONE);
        apps.addView(tip, Ui.breed(this, 12));
        LinearLayout zoekRij = Ui.rij(this);
        zoekRij.addView(zoek, Ui.rest());
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-2, -2);
        sp.setMarginStart(Ui.dp(this, 8));
        TextView site = Ui.knop(this, "+ Website", false, v -> nieuweSite());
        zoekRij.addView(site, sp);
        apps.addView(zoekRij, Ui.breed(this, 12));
        ListView lv = new ListView(this);
        lv.setAdapter(lijst);
        lv.setDivider(null);
        lv.setDividerHeight(Ui.dp(this, 8));
        lv.setVerticalScrollBarEnabled(false);
        lv.setClipToPadding(false);
        rollen.add(lv);
        lv.setSelector(android.R.color.transparent);
        lv.setOnItemClickListener((p, v, i, id) -> lijst.open(i));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, 0, 1);
        lp.topMargin = Ui.dp(this, 8);
        apps.addView(lv, lp);
        appsDeel = apps;
        l.addView(apps, new LinearLayout.LayoutParams(-1, 0, 1));

        groepen = new LinearLayout(this);
        groepDeel = deel(l, groepen);
        blokken = new LinearLayout(this);
        blokDeel = deel(l, blokken);

        LinearLayout inzichtKolom = new LinearLayout(this);
        inzichtDeel = deel(l, inzichtKolom);
        inzicht = new Inzicht(this, inzichtKolom);
        LinearLayout grillKolom = new LinearLayout(this);
        grillDeel = deel(l, grillKolom);
        grill = new GrillTab(this, grillKolom, this::kiesTimeout);

        GlasBalk.Grond grond = new GlasBalk.Grond(this);
        grond.addView(l, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout nav = new GlasBalk(this, grond);
        nav.setPadding(Ui.dp(this, 6), Ui.dp(this, 6), Ui.dp(this, 6), Ui.dp(this, 6));
        navKnop(nav, 0, "Apps", R.drawable.nav_apps);
        navKnop(nav, 1, "Categorieën", R.drawable.nav_groep);
        navKnop(nav, 2, "Bloktijden", R.drawable.nav_blok);
        navKnop(nav, 3, "Inzicht", R.drawable.nav_inzicht);
        navKnop(nav, 4, "Grill", R.drawable.nav_grill);

        FrameLayout buiten = new FrameLayout(this);
        buiten.addView(grond, new FrameLayout.LayoutParams(-1, -1));
        FrameLayout.LayoutParams np = new FrameLayout.LayoutParams(-1, -2, android.view.Gravity.BOTTOM);
        np.setMargins(Ui.dp(this, 16), 0, Ui.dp(this, 16), Ui.dp(this, 12));
        buiten.addView(nav, np);
        for (View v : rollen) v.setPadding(0, 0, 0, Ui.dp(this, 100));
        int rand = Ui.dp(this, 16), boven = Ui.dp(this, 12);
        buiten.setOnApplyWindowInsetsListener((v, i) -> {
            int links = i.getSystemWindowInsetLeft(), rechts = i.getSystemWindowInsetRight(), onder = i.getSystemWindowInsetBottom();
            // Met het toetsenbord open is er geen plek voor de navigatie.
            boolean toetsen = onder > Ui.dp(this, 150);
            l.setPadding(rand + links, boven + i.getSystemWindowInsetTop(), rand + rechts, toetsen ? onder : 0);
            nav.setVisibility(toetsen ? View.GONE : View.VISIBLE);
            np.setMargins(rand + links, 0, rand + rechts, Ui.dp(this, 12) + onder);
            nav.setLayoutParams(np);
            for (View w : rollen) w.setPadding(0, 0, 0, toetsen ? 0 : onder + Ui.dp(this, 100));
            return i;
        });
        setContentView(buiten);
        kies(b == null ? getIntent().getIntExtra("tab", 0) : b.getInt("tab"));
    }

    private void navKnop(LinearLayout nav, int nr, String naam, int icoon) {
        LinearLayout k = new LinearLayout(this);
        k.setOrientation(LinearLayout.VERTICAL);
        k.setGravity(android.view.Gravity.CENTER);
        k.setMinimumHeight(Ui.dp(this, 56));
        ImageView i = new ImageView(this);
        i.setImageResource(icoon);
        k.addView(i, new LinearLayout.LayoutParams(Ui.dp(this, 24), Ui.dp(this, 24)));
        TextView t = Ui.tekst(this, naam, 11, R.color.zacht, true);
        t.setSingleLine();
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
        p.topMargin = Ui.dp(this, 4);
        k.addView(t, p);
        k.setAccessibilityDelegate(Ui.alsKnop());
        k.setOnClickListener(v -> kies(nr));
        nav.addView(k, Ui.rest());
        navIcoon[nr] = i;
        navTekst[nr] = t;
    }

    private View deel(LinearLayout l, LinearLayout kolom) {
        kolom.setOrientation(LinearLayout.VERTICAL);
        ScrollView s = new ScrollView(this);
        s.setClipToPadding(false);
        s.setVerticalScrollBarEnabled(false);
        rollen.add(s);
        s.addView(kolom);
        l.addView(s, new LinearLayout.LayoutParams(-1, 0, 1));
        return s;
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        if (i.hasExtra("tab")) kies(i.getIntExtra("tab", 0));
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
        Apps.laad(this, () -> { ververs(); laadWeek(); });
        tik.run();
    }

    @Override
    protected void onPause() {
        super.onPause();
        klok.removeCallbacks(tik);
    }

    void kies(int nr) {
        tab = nr;
        View[] deel = {appsDeel, groepDeel, blokDeel, inzichtDeel, grillDeel};
        for (int i = 0; i < 5; i++) {
            int kleur = getColor(i == nr ? R.color.accent : R.color.zacht);
            deel[i].setVisibility(i == nr ? View.VISIBLE : View.GONE);
            navIcoon[i].setColorFilter(kleur);
            navTekst[i].setTextColor(kleur);
            View knop = (View) navTekst[i].getParent();
            knop.setSelected(i == nr);
            android.graphics.drawable.GradientDrawable vlak = Ui.vlak(this, R.color.accent, 28);
            vlak.setAlpha(i == nr ? 28 : 0);
            knop.setBackground(vlak);
        }
        if (nr == 4) ververs();
    }

    /** Eerste stap voor wie nog niets heeft ingesteld. */
    private void toonTip() {
        boolean nodig = meest != null && Regels.van(this).appsMetRegel().isEmpty() && toegang.getVisibility() == View.GONE;
        tip.setVisibility(nodig ? View.VISIBLE : View.GONE);
        tip.removeAllViews();
        if (!nodig) return;
        String id = meest.id;
        tip.addView(Ui.tekst(this, "Begin met " + meest.naam, 18, R.color.tekst, true));
        tip.addView(Ui.tekst(this, "Je gebruikte deze app de afgelopen 7 dagen het meest: " + Tijd.duur(meestWeek) + ".",
                14, R.color.zacht, false), Ui.breed(this, 2));
        tip.addView(Ui.knop(this, "Limiet instellen", true, v -> Slot.vraag(this, () -> Ui.vraagLimiet(this, "Limiet per dag voor " + Apps.naam(this, id), -1, m -> {
            Regels.van(this).zetLimiet(id, m, m);
            toonTip();
            ververs();
        }))), Ui.breed(this, 12));
    }

    private void nieuweSite() {
        if (!Toegang.web(this)) {
            Ui.dialoog(this).setTitle("Websites blokkeren").setMessage(getString(R.string.web_uitleg)
                    + "\n\nKies Schermtijd bij de geïnstalleerde of gedownloade apps en zet het aan. Daarna gaan de websites van je apps vanzelf mee dicht, "
                    + "zoals instagram.com met Instagram, en kun je zelf sites toevoegen."
                    + (Build.VERSION.SDK_INT >= 33 ? "\n\nIs het grijs? Kies dan in App-info rechtsboven \"Beperkte instellingen toestaan\"." : ""))
                    .setPositiveButton("Naar toegankelijkheid", (d, w) -> Toegang.vraagWeb(this))
                    .setNegativeButton("Annuleren", null).show();
            return;
        }
        EditText e = Ui.invoer(this, "bijvoorbeeld nu.nl", "");
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        e.setBackground(Ui.vlak(this, R.color.vulling, 24));
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(Ui.dp(this, 20), Ui.dp(this, 12), Ui.dp(this, 20), Ui.dp(this, 12));
        l.addView(e, Ui.breed(this, 0));
        Ui.dialoog(this).setTitle("Website toevoegen").setView(l).setNegativeButton("Annuleren", null)
                .setPositiveButton("Toevoegen", (d, w) -> voegSiteToe(e.getText().toString())).show();
    }

    void voegSiteToe(String tekst) {
        String h = Web.host(tekst), app = h == null ? null : Web.appVan(this, h);
        if (h == null) Toast.makeText(this, "Dat is geen webadres", Toast.LENGTH_SHORT).show();
        else if (app != null) {
            Toast.makeText(this, h + " gaat al vanzelf mee met " + Apps.naam(this, app), Toast.LENGTH_LONG).show();
            startActivity(AppActivity.voor(this, app));
        } else {
            Regels r = Regels.van(this);
            r.sites.add(h);
            r.bewaar();
            startActivity(AppActivity.voor(this, Web.VOOR + h));
        }
    }

    /** Time-out in twee tikken: waarvoor, en hoe lang. */
    private void kiesTimeout() {
        Regels r = Regels.van(this);
        List<Groep> l = new ArrayList<>();
        long nu = Tijd.nu();
        for (Groep g : r.groepen) if (!g.uit(nu)) l.add(g);
        if (!r.alles.uit(nu)) l.add(r.alles);
        String[] n = new String[l.size() + 1];
        for (int i = 0; i < l.size(); i++) n[i] = l.get(i).naam;
        n[l.size()] = "🔥 Hardcore: hele telefoon";
        Ui.dialoog(this).setTitle("Time-out voor")
                .setItems(n, (d, i) -> { if (i < l.size()) timeout(l.get(i)); else Ui.vraagHardcore(this); })
                .setNegativeButton("Annuleren", null).show();
    }

    private void timeout(Groep g) {
        Ui.vraagTimeout(this, g.naam, (tot, streng) -> {
            zet(Regels.van(this), g, tot, streng);
            Toast.makeText(this, g.naam + " dicht tot " + Tijd.klok(tot, ZoneId.systemDefault()), Toast.LENGTH_SHORT).show();
        });
    }

    private void laadWeek() {
        if (!Toegang.gebruik(this)) return;
        android.content.Context c = getApplicationContext();
        new Thread(() -> {
            Teller t = Meter.week(c);
            klok.post(() -> toonWeek(t));
        }).start();
    }

    void toonWeek(Teller t) {
        inzicht.zet(t);
        long[] ms = new long[7];
        for (int i = 0; i < 7; i++) for (Apps.App a : Apps.lijst) ms[i] += t.dagen.get(i).getOrDefault(a.id, 0L);
        gemiddeld = Inzicht.gemiddeld(ms);
        meest = null;
        long max = 0;
        for (Apps.App a : Apps.lijst) {
            long som = 0;
            for (Map<String, Long> d : t.dagen) som += d.getOrDefault(a.id, 0L);
            if (som > max) { max = som; meest = a; }
        }
        meestWeek = max;
        toonTip();
        ververs();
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
        if (tab == 4) grill.ververs(lijst.totaal, gemiddeld);
        totaal.setText(Tijd.duur(lijst.totaal));
        vergelijk.setText(Meter.ontgrendeld() + "× ontgrendeld" + (gemiddeld < 0 ? "" : " · gemiddeld " + Tijd.duur(gemiddeld)));
    }

    // --- toestemmingen ---

    private void toonToegang() {
        boolean g = Toegang.gebruik(this), o = Toegang.overlay(this), m = Toegang.meldingen(this), a = Toegang.accu(this);
        boolean w = Regels.van(this).sites.isEmpty() || Toegang.web(this);
        String stand = "" + g + o + m + a + w;
        if (stand.equals(toegangStand)) return;
        toegangStand = stand;
        toegang.removeAllViews();
        if (g && o && m && a && !w) {
            toegang.setVisibility(View.VISIBLE);
            stap("Websites worden nu niet geblokkeerd", "Zet Schermtijd weer aan bij Toegankelijkheid. Android zet het soms uit.", v -> Toegang.vraagWeb(this));
            return;
        }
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
            groepen.addView(Ui.knop(this, "Categorie Socials maken", true, v -> Slot.start(this,
                    new Intent(this, GroepActivity.class).putExtra("socials", true))), Ui.breed(this, 12));
        }
        groepen.addView(Ui.knop(this, "Categorie toevoegen", !r.groepen.isEmpty(),
                v -> Slot.start(this, new Intent(this, GroepActivity.class))), Ui.breed(this, r.groepen.isEmpty() ? 8 : 16));
    }

    private String tekst(Groep g, Map<String, Long> gebruik, long nu) {
        if (g.uitTot == Groep.TOT_AAN) return "Staat uit";
        if (g.uit(nu)) return (g.streng ? "Strenge time-out tot " : "Time-out tot ") + Tijd.klok(g.uitTot, ZoneId.systemDefault());
        if (g == Regels.van(this).alles) return "Behalve bellen en instellingen";
        long t = g.gebruikt(gebruik);
        int lim = g.limiet(Tijd.vandaag());
        if (lim >= 0) return t >= lim * 60_000L ? "Limiet van " + Tijd.duur(lim * 60_000L) + " is op"
                : "Samen nog " + Tijd.over(lim * 60_000L - t) + " van " + Tijd.duur(lim * 60_000L);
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
        boolean vast = uit && g.streng;
        if (nr >= 0 && !vast) {
            TextView w = Ui.tekst(this, "Wijzigen", 15, R.color.accent, true);
            w.setMinHeight(Ui.dp(this, 48));
            w.setGravity(android.view.Gravity.CENTER);
            w.setPadding(Ui.dp(this, 12), 0, 0, 0);
            w.setAccessibilityDelegate(Ui.alsKnop());
            w.setOnClickListener(v -> Slot.start(this, new Intent(this, GroepActivity.class).putExtra("nr", nr)));
            kop.addView(w);
        }
        k.addView(kop);
        int lim = g.limiet(Tijd.vandaag());
        if (lim > 0 && !uit) {
            float over = 1 - g.gebruikt(gebruik) / (lim * 60_000f);
            Ui.Balk balk = new Ui.Balk(this);
            balk.zet(over, over <= 0 ? R.color.rood : over < .2f ? R.color.let_op : R.color.accent);
            LinearLayout.LayoutParams p = Ui.breed(this, 10);
            p.height = Ui.dp(this, 6);
            k.addView(balk, p);
        }
        LinearLayout knoppen = Ui.rij(this);
        if (uit) {
            if (!vast) knoppen.addView(Ui.knop(this, "Weer aanzetten", true, v -> Slot.vraag(this, () -> Ui.stopTimeout(this, r.grill.lopend(g.id), () -> zet(r, g, 0, false)))), Ui.rest());
        }
        else {
            knoppen.addView(Ui.knop(this, "Time-out", false,
                    v -> timeout(g)), Ui.rest());
            if (nr >= 0) {
                LinearLayout.LayoutParams p = Ui.rest();
                p.setMarginStart(Ui.dp(this, 8));
                knoppen.addView(Ui.knop(this, "Uitzetten", false, v -> zet(r, g, Groep.TOT_AAN, false)), p);
            }
        }
        k.addView(knoppen, Ui.breed(this, 12));
        groepen.addView(k, Ui.breed(this, groepen.getChildCount() == 0 ? 12 : 8));
    }

    private void zet(Regels r, Groep g, long tot, boolean streng) {
        if (g == r.alles && tot != 0) g.apps = Apps.zonderVaste(this);
        r.zetGroep(g, tot, streng);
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
            Switch s = Ui.schakelaar(this, b.aan, aan -> { b.aan = aan; r.bewaar(); });
            s.setContentDescription(b.naam + " aan of uit");
            s.setMinHeight(Ui.dp(this, 48));
            rij.addView(s);
            k.addView(rij);
            k.setOnClickListener(v -> Slot.start(this, new Intent(this, BlokActivity.class).putExtra("nr", nr)));
            blokken.addView(k, Ui.breed(this, i == 0 ? 12 : 8));
        }
        blokken.addView(Ui.knop(this, "Bloktijd toevoegen", true,
                v -> Slot.start(this, new Intent(this, BlokActivity.class))), Ui.breed(this, 16));
    }

    // --- lijst met apps ---

    private class Lijst extends BaseAdapter {
        /** Apps, met tekst als tussenkop. */
        List<Object> rijen = new ArrayList<>();
        Map<String, Regels.Status> status = new HashMap<>();
        long totaal;

        void bereken() {
            Regels r = Regels.van(HoofdActivity.this);
            Map<String, Long> gebruik = Meter.vandaag();
            String q = zoek.getText().toString().trim().toLowerCase(Locale.ROOT);
            long nu = Tijd.nu();
            totaal = 0;
            List<Apps.App> apps = new ArrayList<>();
            status.clear();
            for (Apps.App a : Apps.lijst) {
                long g = gebruik.getOrDefault(a.id, 0L);
                totaal += g;
                if (!a.naam.toLowerCase(Locale.ROOT).contains(q)) continue;
                status.put(a.id, r.status(a.id, gebruik, nu, ZoneId.systemDefault()));
                apps.add(a);
            }
            // Eerst apps met een regel (minste tijd over bovenaan), dan de rest op gebruik.
            apps.sort((a, b) -> {
                Regels.Status x = status.get(a.id), y = status.get(b.id);
                return x.over != y.over ? Long.compare(x.over, y.over) : Long.compare(y.gebruikt, x.gebruikt);
            });
            rijen = new ArrayList<>();
            boolean met = false, zonder = false;
            for (Apps.App a : apps) {
                boolean regel = status.get(a.id).over != Regels.Status.ONBEPERKT;
                if (regel && !met) rijen.add("Ingesteld");
                if (!regel && !zonder) rijen.add(met ? "Overige apps" : "Tik op een app om een limiet in te stellen");
                met |= regel;
                zonder |= !regel;
                rijen.add(a);
            }
            notifyDataSetChanged();
        }

        @Override public int getCount() { return rijen.size(); }
        @Override public int getViewTypeCount() { return 2; }
        @Override public int getItemViewType(int i) { return rijen.get(i) instanceof String ? 1 : 0; }
        @Override public boolean areAllItemsEnabled() { return false; }
        @Override public boolean isEnabled(int i) { return getItemViewType(i) == 0; }

        void open(int i) { startActivity(AppActivity.voor(HoofdActivity.this, ((Apps.App) rijen.get(i)).id)); }

        @Override public Object getItem(int i) { return rijen.get(i); }
        @Override public long getItemId(int i) { return i; }

        @Override
        public View getView(int i, View v, ViewGroup ouder) {
            if (rijen.get(i) instanceof String) {
                TextView t = v != null ? (TextView) v : Ui.tekst(HoofdActivity.this, "", 14, R.color.zacht, true);
                t.setPadding(Ui.dp(HoofdActivity.this, 4), Ui.dp(HoofdActivity.this, 8), 0, 0);
                t.setText((String) rijen.get(i));
                return t;
            }
            Rij r = v == null ? new Rij() : (Rij) v.getTag();
            Apps.App a = (Apps.App) rijen.get(i);
            Regels.Status s = status.get(a.id);
            r.icoon.setImageDrawable(a.icoon);
            r.naam.setText(a.naam);
            boolean regel = s.over != Regels.Status.ONBEPERKT;
            r.over.setText(regel ? Tijd.stand(s, ZoneId.systemDefault()) : "›");
            r.over.setTextColor(getColor(regel ? Ui.kleur(s) : R.color.zacht));
            String sub = Tijd.gebruik(s);
            if (s.extra) sub += " · extra tijd";
            else if (regel && !s.geblokkeerd && s.limiet >= 0 && s.straks != null)
                sub += " · dicht om " + Blok.klok(s.straks.van);
            r.sub.setText(sub);
            r.balk.setVisibility(s.limiet > 0 ? View.VISIBLE : View.GONE);
            if (s.limiet > 0) r.balk.zet(s.geblokkeerd ? 0 : 1 - s.limietGebruikt / (float) s.limiet, Ui.kleur(s));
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
