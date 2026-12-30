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
import android.graphics.drawable.RippleDrawable;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.NumberPicker;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.Set;
import java.util.function.LongConsumer;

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
        l.setBackground(vlak(c, R.color.kaart, 16));
        l.setPadding(dp(c, 16), dp(c, 14), dp(c, 16), dp(c, 14));
        return l;
    }

    static TextView knop(Context c, String s, boolean vol, View.OnClickListener klik) {
        TextView t = tekst(c, s, 16, vol ? R.color.op_accent : R.color.accent, true);
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(dp(c, 48));
        t.setPadding(dp(c, 16), dp(c, 8), dp(c, 16), dp(c, 8));
        GradientDrawable g = vlak(c, vol ? R.color.accent : R.color.kaart, 12);
        if (!vol) g.setStroke(dp(c, 1), c.getColor(R.color.lijn));
        t.setBackground(tikbaar(c, g));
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
        TextView pijl = tekst(a, "←", 24, R.color.tekst, false);
        pijl.setGravity(Gravity.CENTER);
        pijl.setContentDescription("Terug");
        pijl.setAccessibilityDelegate(alsKnop());
        pijl.setOnClickListener(v -> a.finish());
        balk.addView(pijl, new LinearLayout.LayoutParams(dp(a, 48), dp(a, 48)));
        balk.addView(tekst(a, titel, 20, R.color.tekst, true), rest());
        buiten.addView(balk);
        LinearLayout kolom = new LinearLayout(a);
        kolom.setOrientation(LinearLayout.VERTICAL);
        kolom.setPadding(dp(a, 16), 0, dp(a, 16), dp(a, 24));
        ScrollView s = new ScrollView(a);
        s.addView(kolom);
        buiten.addView(s, new LinearLayout.LayoutParams(-1, 0, 1));
        randen(buiten);
        a.setContentView(buiten);
        return kolom;
    }

    static EditText invoer(Context c, String hint, String waarde) {
        EditText e = new EditText(c);
        e.setHint(hint);
        e.setHintTextColor(c.getColor(R.color.zacht));
        e.setText(waarde);
        e.setSingleLine();
        e.setTextSize(16);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        e.setBackground(vlak(c, R.color.kaart, 12));
        e.setPadding(dp(c, 16), dp(c, 14), dp(c, 16), dp(c, 14));
        return e;
    }

    /** Vult de kaart met een vinkje per app; vinkjes komen direct in gekozen. */
    static void vinkjes(Context x, LinearLayout kaart, Set<String> gekozen) {
        kaart.removeAllViews();
        for (Apps.App a : Apps.lijst) {
            CheckBox c = new CheckBox(x);
            c.setText(a.naam);
            c.setTextSize(16);
            c.setTextColor(x.getColor(R.color.tekst));
            c.setMinHeight(dp(x, 52));
            Drawable.ConstantState cs = a.icoon.getConstantState();
            Drawable i = cs == null ? a.icoon : cs.newDrawable(x.getResources()).mutate();
            i.setBounds(0, 0, dp(x, 28), dp(x, 28));
            c.setCompoundDrawablesRelative(null, null, i, null);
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
        AlertDialog.Builder b = new AlertDialog.Builder(c).setTitle(titel).setMessage(uitleg).setView(l)
                .setPositiveButton(ok, (d, w) -> {
                    uur.clearFocus();
                    min.clearFocus();
                    klaar.kies(uur.getValue() * 60 + min.getValue() * 5);
                })
                .setNegativeButton("Annuleren", null);
        if (leeg != null) b.setNeutralButton(leeg, (d, w) -> klaar.kies(-1));
        b.show();
    }

    /** Vraagt hoe lang een time-out duurt en geeft het eindmoment. */
    static void vraagTimeout(Context c, String naam, LongConsumer klaar) {
        int[] min = {15, 30, 60, 120, 240};
        String[] keuze = new String[min.length + 1];
        for (int i = 0; i < min.length; i++) keuze[i] = Tijd.limiet(min[i]);
        keuze[min.length] = "Zelf kiezen…";
        new AlertDialog.Builder(c).setTitle("Time-out voor " + naam)
                .setItems(keuze, (d, i) -> {
                    if (i < min.length) klaar.accept(Tijd.nu() + min[i] * 60_000L);
                    else vraagDuur(c, "Time-out voor " + naam, "Hoe lang?", 45, "Starten", null,
                            m -> { if (m > 0) klaar.accept(Tijd.nu() + m * 60_000L); });
                })
                .setNegativeButton("Annuleren", null).show();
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

        Week(Context c) {
            super(c);
            p.setTextAlign(Paint.Align.CENTER);
        }

        void zet(long[] ms, String[] dag) {
            this.ms = ms;
            this.dag = dag;
            StringBuilder s = new StringBuilder("Gebruik per dag: ");
            for (int i = 0; i < ms.length; i++) s.append(dag[i]).append(' ').append(Tijd.duur(ms[i])).append(", ");
            setContentDescription(s);
            invalidate();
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
                boolean vandaag = i == ms.length - 1;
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
