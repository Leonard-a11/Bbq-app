package app.schermtijd;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;
import android.text.InputType;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.NumberPicker;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/** Bouwstenen voor de schermen. */
class Ui {
    static int dp(Context c, float v) { return Math.round(v * c.getResources().getDisplayMetrics().density); }

    static TextView tekst(Context c, String s, int sp, int kleur, boolean vet) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(c.getColor(kleur));
        if (vet) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return t;
    }

    static LinearLayout.LayoutParams breed(Context c, int boven) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dp(c, boven);
        return p;
    }

    /** Neemt de overgebleven breedte van een rij. */
    static LinearLayout.LayoutParams rest() { return new LinearLayout.LayoutParams(0, -2, 1); }

    static GradientDrawable vlak(Context c, int kleur, int straal) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(c.getColor(kleur));
        g.setCornerRadius(dp(c, straal));
        return g;
    }

    static Drawable tikbaar(Context c, Drawable d) {
        return new RippleDrawable(ColorStateList.valueOf(c.getColor(R.color.lijn)), d, d);
    }

    static LinearLayout rij(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    static LinearLayout kaart(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setBackground(vlak(c, R.color.kaart, 24));
        l.setPadding(dp(c, 16), dp(c, 14), dp(c, 16), dp(c, 14));
        return l;
    }

    static TextView knop(Context c, String s, boolean vol, View.OnClickListener klik) {
        TextView t = tekst(c, s, 16, vol ? R.color.op_accent : R.color.accent, true);
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(dp(c, 48));
        t.setPadding(dp(c, 16), dp(c, 8), dp(c, 16), dp(c, 8));
        t.setBackground(tikbaar(c, vlak(c, vol ? R.color.accent : R.color.vulling, 24)));
        t.setOnClickListener(klik);
        t.setAccessibilityDelegate(alsKnop());
        return t;
    }

    static View.AccessibilityDelegate alsKnop() {
        return new View.AccessibilityDelegate() {
            @Override
            public void onInitializeAccessibilityNodeInfo(View v, android.view.accessibility.AccessibilityNodeInfo i) {
                super.onInitializeAccessibilityNodeInfo(v, i);
                i.setClassName("android.widget.Button");
            }
        };
    }

    /** Houdt de inhoud vrij van statusbalk, navigatiebalk en toetsenbord. */
    static void randen(View v) {
        int l = v.getPaddingLeft(), b = v.getPaddingTop(), r = v.getPaddingRight(), o = v.getPaddingBottom();
        v.setOnApplyWindowInsetsListener((w, i) -> {
            w.setPadding(l + i.getSystemWindowInsetLeft(), b + i.getSystemWindowInsetTop(),
                    r + i.getSystemWindowInsetRight(), o + i.getSystemWindowInsetBottom());
            return i;
        });
    }

    /** Scrollend scherm met terugpijl en titel; geeft de kolom terug om te vullen. */
    static LinearLayout scherm(Activity a, String titel) {
        LinearLayout buiten = new LinearLayout(a);
        buiten.setOrientation(LinearLayout.VERTICAL);
        LinearLayout balk = rij(a);
        balk.setPadding(dp(a, 4), dp(a, 4), dp(a, 16), dp(a, 4));
        ImageView pijl = new ImageView(a);
        pijl.setImageResource(R.drawable.terug);
        pijl.setScaleType(ImageView.ScaleType.CENTER);
        pijl.setContentDescription("Terug");
        pijl.setAccessibilityDelegate(alsKnop());
        pijl.setOnClickListener(v -> {
            if (a instanceof BewerkActivity) ((BewerkActivity) a).terug();
            else a.finish();
        });
        balk.addView(pijl, new LinearLayout.LayoutParams(dp(a, 48), dp(a, 48)));
        balk.addView(new View(a), new LinearLayout.LayoutParams(0, 1, 1));
        buiten.addView(balk);
        LinearLayout kolom = new LinearLayout(a);
        kolom.setOrientation(LinearLayout.VERTICAL);
        kolom.setPadding(dp(a, 16), 0, dp(a, 16), dp(a, 24));
        ScrollView s = new ScrollView(a);
        // Grote dunne titel die met de inhoud meeschuift.
        LinearLayout inhoud = new LinearLayout(a);
        inhoud.setOrientation(LinearLayout.VERTICAL);
        TextView t = tekst(a, titel, 32, R.color.tekst, false);
        t.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        t.setPadding(dp(a, 24), dp(a, 8), dp(a, 24), dp(a, 12));
        t.setAccessibilityHeading(true);
        inhoud.addView(t);
        inhoud.addView(kolom);
        kolom.setTag(buiten);
        s.addView(inhoud);
        buiten.addView(s, new LinearLayout.LayoutParams(-1, 0, 1));
        randen(buiten);
        a.setContentView(buiten);
        return kolom;
    }

    /** Venster dat onderin verschijnt, met ronde knoppen over de hele breedte. */
    static AlertDialog.Builder dialoog(Context c) {
        return new AlertDialog.Builder(c) {
            @Override
            public AlertDialog create() {
                AlertDialog d = super.create();
                d.getWindow().setGravity(Gravity.BOTTOM);
                d.setOnShowListener(x -> knoppen(d));
                return d;
            }
        };
    }

    private static void knoppen(AlertDialog d) {
        Button ja = d.getButton(AlertDialog.BUTTON_POSITIVE);
        for (Button b : new Button[]{d.getButton(AlertDialog.BUTTON_NEUTRAL), d.getButton(AlertDialog.BUTTON_NEGATIVE), ja}) {
            if (b == null || b.getVisibility() != View.VISIBLE) continue;
            Context c = b.getContext();
            b.setAllCaps(false);
            b.setTextSize(15);
            b.setSingleLine();
            b.setTextColor(c.getColor(b == ja ? R.color.op_accent : R.color.tekst));
            b.setBackground(tikbaar(c, vlak(c, b == ja ? R.color.accent : R.color.vulling, 24)));
            b.setPadding(dp(c, 4), 0, dp(c, 4), 0);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(c, 48), 1);
            p.setMargins(dp(c, 4), 0, dp(c, 4), 0);
            b.setLayoutParams(p);
            // De lege ruimte tussen de knoppen van het standaardvenster is niet meer nodig.
            ViewGroup rij = (ViewGroup) b.getParent();
            for (int i = 0; i < rij.getChildCount(); i++)
                if (!(rij.getChildAt(i) instanceof Button)) rij.getChildAt(i).setVisibility(View.GONE);
        }
    }

    /** Wijzigt de regels en meldt het als dat pas morgenochtend ingaat. */
    static boolean wijzig(Context c, Runnable doe) { return meldUitstel(c, Regels.van(c).wijzig(doe)); }

    static boolean meldUitstel(Context c, boolean uitgesteld) {
        if (uitgesteld) android.widget.Toast.makeText(c, "Versoepelen gaat morgenochtend in", android.widget.Toast.LENGTH_LONG).show();
        return uitgesteld;
    }

    static EditText invoer(Context c, String hint, String waarde) {
        EditText e = new EditText(c);
        e.setHint(hint);
        e.setHintTextColor(c.getColor(R.color.zacht));
        e.setText(waarde);
        e.setSingleLine();
        e.setTextSize(16);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        e.setBackground(vlak(c, R.color.kaart, 24));
        e.setPadding(dp(c, 16), dp(c, 14), dp(c, 16), dp(c, 14));
        return e;
    }

    /** Vult de kaart met een vinkje per app; vinkjes komen direct in gekozen. */
    static void vinkjes(Context x, LinearLayout kaart, Set<String> gekozen) {
        kaart.removeAllViews();
        // Gekozen apps bovenaan; de rest blijft op alfabet.
        List<Apps.App> l = new ArrayList<>(Apps.lijst);
        l.sort(Comparator.comparing(a -> !gekozen.contains(a.id)));
        for (Apps.App a : l) {
            CheckBox c = new CheckBox(x);
            c.setText(a.naam);
            c.setTextSize(16);
            c.setTextColor(x.getColor(R.color.tekst));
            c.setMinHeight(dp(x, 52));
            Drawable.ConstantState cs = a.icoon.getConstantState();
            Drawable i = cs == null ? a.icoon : cs.newDrawable(x.getResources()).mutate();
            i.setBounds(0, 0, dp(x, 32), dp(x, 32));
            Drawable vink = x.getDrawable(R.drawable.vink);
            vink.setBounds(0, 0, dp(x, 24), dp(x, 24));
            c.setButtonDrawable(null);
            c.setPadding(0, 0, 0, 0);
            c.setCompoundDrawablePadding(dp(x, 14));
            c.setCompoundDrawablesRelative(i, null, vink, null);
            c.setChecked(gekozen.contains(a.id));
            c.setOnCheckedChangeListener((v, aan) -> { if (aan) gekozen.add(a.id); else gekozen.remove(a.id); });
            kaart.addView(c, breed(x, 0));
        }
    }

    interface Minuten { void kies(int m); }

    /** Vraagt uren en minuten. Met leeg != null komt er een derde knop die -1 geeft. */
    static void vraagDuur(Context c, String titel, String uitleg, int begin, String ok, String leeg, Minuten klaar) {
        LinearLayout l = rij(c);
        l.setGravity(Gravity.CENTER);
        l.setPadding(0, dp(c, 16), 0, 0);
        NumberPicker uur = new NumberPicker(c), min = new NumberPicker(c);
        uur.setMaxValue(23);
        String[] vijf = new String[12];
        for (int i = 0; i < 12; i++) vijf[i] = String.valueOf(i * 5);
        min.setMaxValue(11);
        min.setDisplayedValues(vijf);
        uur.setValue(begin / 60);
        min.setValue(begin % 60 / 5);
        l.addView(uur);
        l.addView(tekst(c, "  uur   ", 16, R.color.tekst, false));
        l.addView(min);
        l.addView(tekst(c, "  min", 16, R.color.tekst, false));
        AlertDialog.Builder b = Ui.dialoog(c).setTitle(titel).setMessage(uitleg).setView(l)
                .setPositiveButton(ok, (d, w) -> {
                    uur.clearFocus();
                    min.clearFocus();
                    klaar.kies(uur.getValue() * 60 + min.getValue() * 5);
                })
                .setNegativeButton("Annuleren", null);
        if (leeg != null) b.setNeutralButton(leeg, (d, w) -> klaar.kies(-1));
        b.show();
    }

    /** Vraagt om bevestiging als er door het stoppen een gerecht aanbrandt. */
    static void stopTimeout(Context c, Grill.Kook k, Runnable stop) {
        if (k == null || k.eind <= Tijd.nu() || k.gratisStoppen(Tijd.nu())) {
            stop.run();
            return;
        }
        Grill.Gerecht g = k.gerecht();
        dialoog(c).setTitle(g == null ? "Time-out stoppen?" : g.teken + " " + g.naam + " brandt aan")
                .setMessage("Nog " + Tijd.over(k.eind - Tijd.nu()) + " volhouden. Stop je nu, dan verlies je " + k.boete() + " kolen en je hittereeks.")
                .setPositiveButton("Volhouden", null).setNegativeButton("Stop (−" + k.boete() + ")", (d, w) -> stop.run()).show();
    }

    interface Timeout { void start(long tot, boolean streng); }

    /** Vraagt hoe lang een time-out duurt en of hij streng is. */
    static void vraagTimeout(Context c, String naam, Timeout klaar) {
        int[] min = {15, 30, 60, 120, 240, 0};
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(c, 20), dp(c, 12), dp(c, 20), dp(c, 12));
        CheckBox streng = new CheckBox(c);
        streng.setText("Streng: niet eerder te stoppen en geen extra tijd");
        streng.setTextSize(15);
        streng.setTextColor(c.getColor(R.color.tekst));
        streng.setMinHeight(dp(c, 52));
        streng.setButtonDrawable(R.drawable.vink);
        streng.setPadding(dp(c, 12), 0, 0, 0);
        AlertDialog d = Ui.dialoog(c).setTitle("Time-out voor " + naam).setView(l)
                .setNegativeButton("Annuleren", null).create();
        String[] naamPer = new String[min.length];
        for (int i = 0; i < min.length; i++) naamPer[i] = min[i] == 0 ? "Anders" : Grill.gerecht(min[i]).teken + " " + duur(min[i]);
        raster(l, naamPer, -1, i -> {
            d.dismiss();
            if (min[i] > 0) klaar.start(Tijd.nu() + min[i] * 60_000L, streng.isChecked());
            else vraagDuur(c, "Time-out voor " + naam, "Hoe lang?", 45, "Starten", null,
                    x -> { if (x > 0) klaar.start(Tijd.nu() + x * 60_000L, streng.isChecked()); });
        });
        l.addView(streng, breed(c, 12));
        d.show();
    }

    /** Start een time-out voor de hele telefoon. */
    static void vraagHardcore(Context c) {
        if (!Toegang.overlay(c) || !Toegang.gebruik(c)) {
            dialoog(c).setTitle("Eerst toestemming nodig").setMessage("Hardcore werkt alleen als Schermtijd over andere apps heen mag tekenen en je gebruik mag zien.")
                    .setPositiveButton("Toestaan", (d, w) -> { if (Toegang.gebruik(c)) Toegang.vraagOverlay(c); else Toegang.vraagGebruik(c); })
                    .setNegativeButton("Annuleren", null).show();
            return;
        }
        IntConsumer start = m -> {
            Regels.van(c).startHardcore(m);
            WaakService.start(c);
        };
        int[] min = {15, 30, 60, 120, 240, 0};
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(c, 20), dp(c, 12), dp(c, 20), dp(c, 12));
        l.addView(tekst(c, "Je hele telefoon gaat dicht, ook na ontgrendelen of opnieuw opstarten. Alleen bellen kan nog. "
                + "Je verdient 4 keer zoveel kolen, maar stoppen kost er 8 keer zoveel. De eerste minuut mag je je nog bedenken.", 15, R.color.zacht, false));
        LinearLayout knoppen = new LinearLayout(c);
        knoppen.setOrientation(LinearLayout.VERTICAL);
        l.addView(knoppen, breed(c, 16));
        AlertDialog d = dialoog(c).setTitle("🔥 Hardcore").setView(l).setNegativeButton("Annuleren", null).create();
        String[] naam = new String[min.length];
        for (int i = 0; i < min.length; i++) naam[i] = min[i] == 0 ? "Anders" : Grill.gerecht(min[i]).teken + " " + duur(min[i]);
        raster(knoppen, naam, -1, i -> {
            d.dismiss();
            if (min[i] > 0) start.accept(min[i]);
            else vraagDuur(c, "🔥 Hardcore", "Hoe lang? Hoogstens 8 uur.", 45, "Starten", null, x -> { if (x > 0) start.accept(x); });
        });
        d.show();
    }

    private static String duur(int min) { return Tijd.duur(min * 60_000L); }

    /** Regel met links een naam en rechts de waarde; tikken wijzigt. */
    static LinearLayout keuzeRij(Context c, String naam, String waarde, View.OnClickListener klik) {
        LinearLayout r = rij(c);
        r.setMinimumHeight(dp(c, 52));
        r.setBackground(tikbaar(c, vlak(c, R.color.kaart, 8)));
        r.addView(tekst(c, naam, 16, R.color.tekst, false), rest());
        TextView w = tekst(c, waarde, 16, R.color.accent, true);
        w.setPadding(dp(c, 12), 0, 0, 0);
        r.addView(w);
        r.setAccessibilityDelegate(alsKnop());
        r.setOnClickListener(klik);
        return r;
    }

    /** Knoppen in rijen van drie. */
    static void raster(LinearLayout l, String[] namen, int gekozen, IntConsumer kies) {
        Context c = l.getContext();
        LinearLayout rij = null;
        for (int i = 0; i < namen.length; i++) {
            if (i % 3 == 0) l.addView(rij = rij(c), breed(c, i == 0 ? 0 : 8));
            int nr = i;
            TextView k = knop(c, namen[i], i == gekozen, v -> kies.accept(nr));
            k.setTextSize(15);
            k.setPadding(0, 0, 0, 0);
            LinearLayout.LayoutParams p = rest();
            if (i % 3 > 0) p.setMarginStart(dp(c, 8));
            rij.addView(k, p);
        }
    }

    /** Daglimiet kiezen in één tik; -1 = geen limiet. */
    static void vraagLimiet(Context c, String titel, int nu, Minuten kies) {
        int[] min = {15, 30, 45, 60, 90, 120, -2, 0, -1};
        String[] naam = new String[min.length];
        int gekozen = 6;
        for (int i = 0; i < min.length; i++) {
            naam[i] = min[i] > 0 ? duur(min[i]) : min[i] == 0 ? "Dicht" : min[i] == -1 ? "Geen limiet" : "Anders";
            if (min[i] == nu) gekozen = i;
        }
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(c, 20), dp(c, 12), dp(c, 20), dp(c, 12));
        AlertDialog d = Ui.dialoog(c).setTitle(titel).setView(l).setNegativeButton("Annuleren", null).create();
        raster(l, naam, gekozen, i -> {
            d.dismiss();
            if (min[i] != -2) kies.kies(min[i]);
            else vraagDuur(c, titel, null, nu > 0 ? nu : 60, "Bewaren", null, kies);
        });
        d.show();
    }

    /** Vult een kaart met één limiet voor elke dag, of apart voor doordeweeks en weekend. */
    static void limietKaart(LinearLayout k, int[] l, boolean apart, Consumer<int[]> zet) {
        Context c = k.getContext();
        k.removeAllViews();
        boolean twee = apart || l[0] != l[1];
        Consumer<int[]> nieuw = n -> { zet.accept(n); limietKaart(k, n, twee, zet); };
        if (twee) {
            k.addView(limietRij(c, "Maandag t/m vrijdag", l[0], m -> nieuw.accept(new int[]{m, l[1]})));
            k.addView(limietRij(c, "Zaterdag en zondag", l[1], m -> nieuw.accept(new int[]{l[0], m})));
        } else k.addView(limietRij(c, "Elke dag", l[0], m -> nieuw.accept(new int[]{m, m})));
        Switch s = schakelaar(c, twee, aan -> {
            int[] n = aan ? l : new int[]{l[0], l[0]};
            if (!aan) zet.accept(n);
            limietKaart(k, n, aan, zet);
        });
        s.setText("Weekend anders");
        s.setTextSize(16);
        s.setTextColor(c.getColor(R.color.tekst));
        s.setMinHeight(dp(c, 52));
        k.addView(s, breed(c, 0));
    }

    private static LinearLayout limietRij(Context c, String dagen, int nu, Minuten kies) {
        return keuzeRij(c, dagen, Tijd.limiet(nu), v -> Slot.vraag(c, () -> vraagLimiet(c, "Limiet: " + dagen.toLowerCase(java.util.Locale.ROOT), nu, kies)));
    }

    /** Tekstknop rechts in de titelbalk van scherm(). */
    static void balkknop(LinearLayout kolom, String naam, View.OnClickListener klik) {
        Context c = kolom.getContext();
        TextView t = tekst(c, naam, 15, R.color.rood, true);
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(dp(c, 48));
        t.setAccessibilityDelegate(alsKnop());
        t.setOnClickListener(klik);
        ((LinearLayout) ((LinearLayout) kolom.getTag()).getChildAt(0)).addView(t);
    }

    /** Knop die onderin blijft staan, onder de scrollende kolom van scherm(). */
    static void onderknop(LinearLayout kolom, String naam, View.OnClickListener klik) {
        Context c = kolom.getContext();
        LinearLayout.LayoutParams p = breed(c, 8);
        p.setMargins(dp(c, 16), dp(c, 8), dp(c, 16), dp(c, 12));
        ((LinearLayout) kolom.getTag()).addView(knop(c, naam, true, klik), p);
    }

    /** Schakelaar die zo nodig eerst om de pincode vraagt. */
    static Switch schakelaar(Context c, boolean aan, Consumer<Boolean> zet) {
        Switch s = new Switch(c);
        GradientDrawable bol = new GradientDrawable();
        bol.setColor(0xFFFFFFFF);
        bol.setShape(GradientDrawable.OVAL);
        bol.setSize(dp(c, 20), dp(c, 20));
        StateListDrawable baan = new StateListDrawable();
        GradientDrawable baanAan = vlak(c, R.color.accent, 14), baanUit = vlak(c, R.color.lijn, 14);
        baanAan.setSize(dp(c, 50), dp(c, 28));
        baanUit.setSize(dp(c, 50), dp(c, 28));
        baan.addState(new int[]{android.R.attr.state_checked}, baanAan);
        baan.addState(new int[0], baanUit);
        s.setThumbTintList(null);
        s.setTrackTintList(null);
        // Geen InsetDrawable: Switch maakt de baan dan smaller dan de knop.
        LayerDrawable knop = new LayerDrawable(new Drawable[]{bol});
        knop.setLayerInset(0, dp(c, 4), dp(c, 4), dp(c, 4), dp(c, 4));
        s.setThumbDrawable(knop);
        s.setTrackDrawable(baan);
        s.setSwitchMinWidth(dp(c, 50));
        s.setBackground(null);
        s.setChecked(aan);
        boolean[] zelf = {false};
        s.setOnCheckedChangeListener((v, nieuw) -> {
            if (zelf[0]) return;
            if (Slot.open(c)) {
                zet.accept(nieuw);
                return;
            }
            zelf[0] = true;
            s.setChecked(!nieuw);
            zelf[0] = false;
            Slot.vraag(c, () -> {
                zelf[0] = true;
                s.setChecked(nieuw);
                zelf[0] = false;
                zet.accept(nieuw);
            });
        });
        return s;
    }

    static int kleur(Regels.Status s) {
        if (s.geblokkeerd) return R.color.rood;
        return s.over <= 10 * 60_000L ? R.color.let_op : R.color.accent;
    }

    /** Balkje dat leegloopt naarmate de tijd op raakt. */
    static class Balk extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float deel;
        private int kleur;

        Balk(Context c) { super(c); }

        void zet(float deelOver, int kleurId) {
            deel = Math.max(0, Math.min(1, deelOver));
            kleur = getContext().getColor(kleurId);
            invalidate();
        }

        @Override
        protected void onDraw(Canvas c) {
            float h = getHeight(), r = h / 2;
            p.setColor(getContext().getColor(R.color.lijn));
            c.drawRoundRect(0, 0, getWidth(), h, r, r, p);
            if (deel <= 0) return;
            p.setColor(kleur);
            c.drawRoundRect(0, 0, Math.max(h, getWidth() * deel), h, r, r, p);
        }
    }

    /** Staafjes voor de afgelopen zeven dagen. */
    static class Week extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private long[] ms = {};
        private String[] dag = {};
        private int gekozen;
        private IntConsumer kies;

        Week(Context c) {
            super(c);
            p.setTextAlign(Paint.Align.CENTER);
        }

        void zet(long[] ms, String[] dag, int gekozen, IntConsumer kies) {
            this.gekozen = gekozen;
            this.kies = kies;
            this.ms = ms;
            this.dag = dag;
            StringBuilder s = new StringBuilder("Gebruik per dag: ");
            for (int i = 0; i < ms.length; i++) s.append(dag[i]).append(' ').append(Tijd.duur(ms[i])).append(", ");
            setContentDescription(s);
            invalidate();
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            if (kies == null || ms.length == 0) return false;
            if (e.getAction() == MotionEvent.ACTION_UP) {
                gekozen = Math.max(0, Math.min(ms.length - 1, (int) (e.getX() * ms.length / getWidth())));
                performClick();
            }
            return true;
        }

        @Override
        public boolean performClick() {
            super.performClick();
            if (kies != null) kies.accept(gekozen);
            return true;
        }

        private static String kort(long ms) {
            long m = ms / 60_000;
            return m < 60 ? m + "m" : m / 60 + "u" + (m % 60 > 0 ? String.format(java.util.Locale.ROOT, "%02d", m % 60) : "");
        }

        @Override
        protected void onDraw(Canvas c) {
            if (ms.length == 0) return;
            float vak = getWidth() / (float) ms.length, regel = dp(getContext(), 20);
            float onder = getHeight() - regel, hoog = onder - regel, breed = Math.min(vak * .6f, dp(getContext(), 28));
            long max = 60_000;
            for (long m : ms) max = Math.max(max, m);
            p.setTextSize(12 * getResources().getDisplayMetrics().scaledDensity);
            for (int i = 0; i < ms.length; i++) {
                boolean vandaag = i == gekozen;
                float x = vak * (i + .5f), h = Math.max(dp(getContext(), 2), hoog * ms[i] / max), r = dp(getContext(), 4);
                p.setColor(getContext().getColor(vandaag ? R.color.accent : R.color.zacht));
                p.setAlpha(vandaag ? 255 : 110);
                c.drawRoundRect(x - breed / 2, onder - h, x + breed / 2, onder, Math.min(r, h / 2), Math.min(r, h / 2), p);
                p.setColor(getContext().getColor(vandaag ? R.color.tekst : R.color.zacht));
                c.drawText(kort(ms[i]), x, onder - h - dp(getContext(), 5), p);
                c.drawText(dag[i], x, getHeight() - dp(getContext(), 4), p);
            }
        }
    }
}
