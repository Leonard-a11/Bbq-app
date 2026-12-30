package app.schermtijd;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.TimePickerDialog;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.telecom.TelecomManager;
import android.text.InputType;
import android.view.Gravity;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Bloktijd maken of wijzigen. Pas bij Bewaren wordt er iets vastgelegd. */
public class BlokActivity extends Activity {
    private final Blok w = new Blok();
    private Blok bestaand;
    private EditText naam;
    private TextView van, tot, uitleg, alles;
    private LinearLayout appLijst;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Regels r = Regels.van(this);
        int nr = getIntent().getIntExtra("nr", -1);
        if (nr >= 0 && nr < r.blokken.size()) {
            bestaand = r.blokken.get(nr);
            w.naam = bestaand.naam;
            w.aan = bestaand.aan;
            w.dagen = bestaand.dagen;
            w.van = bestaand.van;
            w.tot = bestaand.tot;
            w.apps = new HashSet<>(bestaand.apps);
        } else if (getIntent().hasExtra("app")) w.apps.add(getIntent().getStringExtra("app"));
        if (b != null) {
            w.naam = b.getString("naam");
            w.dagen = b.getInt("dagen");
            w.van = b.getInt("van");
            w.tot = b.getInt("tot");
            w.apps = new HashSet<>(b.getStringArrayList("apps"));
        }

        LinearLayout l = Ui.scherm(this, bestaand == null ? "Nieuwe bloktijd" : "Bloktijd wijzigen");
        naam = new EditText(this);
        naam.setHint("Naam, bijvoorbeeld Nachtrust");
        naam.setHintTextColor(getColor(R.color.zacht));
        naam.setText(w.naam);
        naam.setSingleLine();
        naam.setTextSize(16);
        naam.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        naam.setBackground(Ui.vlak(this, R.color.kaart, 12));
        naam.setPadding(Ui.dp(this, 16), Ui.dp(this, 14), Ui.dp(this, 16), Ui.dp(this, 14));
        l.addView(naam, Ui.breed(this, 8));

        LinearLayout k = Ui.kaart(this);
        LinearLayout tijden = Ui.rij(this);
        van = Ui.knop(this, "", false, v -> kiesTijd(true));
        tot = Ui.knop(this, "", false, v -> kiesTijd(false));
        van.setTextSize(22);
        tot.setTextSize(22);
        tijden.addView(van, Ui.rest());
        tijden.addView(Ui.tekst(this, "  tot  ", 16, R.color.zacht, false));
        tijden.addView(tot, Ui.rest());
        k.addView(tijden);
        uitleg = Ui.tekst(this, "", 14, R.color.zacht, false);
        k.addView(uitleg, Ui.breed(this, 8));
        LinearLayout dagen = Ui.rij(this);
        for (int i = 0; i < 7; i++) {
            int bit = 1 << i;
            TextView d = Ui.tekst(this, Blok.DAG[i], 15, R.color.tekst, true);
            d.setGravity(Gravity.CENTER);
            d.setAccessibilityDelegate(Ui.alsKnop());
            stijlDag(d, bit);
            d.setOnClickListener(v -> { w.dagen ^= bit; stijlDag(d, bit); toonTijd(); });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, Ui.dp(this, 48), 1);
            p.setMargins(Ui.dp(this, 2), 0, Ui.dp(this, 2), 0);
            dagen.addView(d, p);
        }
        k.addView(dagen, Ui.breed(this, 12));
        l.addView(k, Ui.breed(this, 8));
        toonTijd();

        l.addView(Ui.knop(this, "Bewaren", true, v -> bewaar()), Ui.breed(this, 12));
        if (bestaand != null) l.addView(Ui.knop(this, "Verwijderen", false, v -> new AlertDialog.Builder(this)
                .setMessage("Bloktijd " + bestaand.naam + " verwijderen?")
                .setPositiveButton("Verwijderen", (d, x) -> { r.blokken.remove(bestaand); r.bewaar(); finish(); })
                .setNegativeButton("Annuleren", null).show()), Ui.breed(this, 8));

        LinearLayout kop = Ui.rij(this);
        kop.addView(Ui.tekst(this, "Apps die dicht gaan", 16, R.color.tekst, true), Ui.rest());
        alles = Ui.knop(this, "Alles", false, v -> kiesAlles());
        kop.addView(alles);
        l.addView(kop, Ui.breed(this, 20));
        appLijst = Ui.kaart(this);
        l.addView(appLijst, Ui.breed(this, 8));
        if (Apps.lijst.isEmpty()) Apps.laad(this, this::toonApps);
        else toonApps();
    }

    @Override
    protected void onSaveInstanceState(Bundle b) {
        super.onSaveInstanceState(b);
        b.putString("naam", naam.getText().toString());
        b.putInt("dagen", w.dagen);
        b.putInt("van", w.van);
        b.putInt("tot", w.tot);
        b.putStringArrayList("apps", new java.util.ArrayList<>(w.apps));
    }

    private void stijlDag(TextView d, int bit) {
        boolean aan = (w.dagen & bit) != 0;
        d.setBackground(Ui.vlak(this, aan ? R.color.accent : R.color.lijn, 10));
        d.setTextColor(getColor(aan ? R.color.op_accent : R.color.zacht));
        d.setSelected(aan);
    }

    private void toonTijd() {
        van.setText(Blok.klok(w.van));
        tot.setText(Blok.klok(w.tot));
        uitleg.setText(w.dagen == 0 ? "Kies minstens één dag." : "Begint " + w.dagTekst()
                + (w.tot == w.van ? " en duurt een heel etmaal." : w.tot < w.van ? " en loopt door tot de volgende dag." : "."));
    }

    private void kiesTijd(boolean begin) {
        int t = begin ? w.van : w.tot;
        new TimePickerDialog(this, (v, u, m) -> {
            if (begin) w.van = u * 60 + m; else w.tot = u * 60 + m;
            toonTijd();
        }, t / 60, t % 60, true).show();
    }

    private void toonApps() {
        appLijst.removeAllViews();
        for (Apps.App a : Apps.lijst) {
            CheckBox c = new CheckBox(this);
            c.setText(a.naam);
            c.setTextSize(16);
            c.setTextColor(getColor(R.color.tekst));
            c.setMinHeight(Ui.dp(this, 52));
            Drawable.ConstantState cs = a.icoon.getConstantState();
            Drawable i = cs == null ? a.icoon : cs.newDrawable(getResources()).mutate();
            i.setBounds(0, 0, Ui.dp(this, 28), Ui.dp(this, 28));
            c.setCompoundDrawablesRelative(null, null, i, null);
            c.setChecked(w.apps.contains(a.id));
            c.setOnCheckedChangeListener((v, aan) -> { if (aan) w.apps.add(a.id); else w.apps.remove(a.id); });
            appLijst.addView(c, Ui.breed(this, 0));
        }
    }

    /** Alles aan (behalve bellen en instellingen, die wil je kunnen blijven gebruiken) of alles uit. */
    private void kiesAlles() {
        Set<String> doel = new HashSet<>();
        String bellen = getSystemService(TelecomManager.class).getDefaultDialerPackage();
        List<Apps.App> l = Apps.lijst;
        for (Apps.App a : l) if (!a.id.equals(bellen) && !a.id.equals("com.android.settings")) doel.add(a.id);
        if (w.apps.containsAll(doel)) w.apps.clear();
        else w.apps.addAll(doel);
        toonApps();
    }

    private void bewaar() {
        String mis = w.dagen == 0 ? "Kies minstens één dag" : w.apps.isEmpty() ? "Kies minstens één app" : null;
        if (mis != null) {
            Toast.makeText(this, mis, Toast.LENGTH_SHORT).show();
            return;
        }
        w.naam = naam.getText().toString().trim();
        if (w.naam.isEmpty()) w.naam = "Bloktijd";
        Regels r = Regels.van(this);
        int i = r.blokken.indexOf(bestaand);
        if (i >= 0) r.blokken.set(i, w);
        else r.blokken.add(w);
        r.bewaar();
        finish();
    }
}
