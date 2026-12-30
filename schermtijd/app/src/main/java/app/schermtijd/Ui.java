package app.schermtijd;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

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
