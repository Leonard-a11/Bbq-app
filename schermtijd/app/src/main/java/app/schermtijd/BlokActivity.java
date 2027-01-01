package app.schermtijd;

import android.app.TimePickerDialog;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.HashSet;
import java.util.Set;

/** Bloktijd maken of wijzigen. Pas bij Bewaren wordt er iets vastgelegd. */
public class BlokActivity extends BewerkActivity {
    private final Blok w = new Blok();
    private Blok bestaand;
    private EditText naam;
    private TextView van, tot, uitleg, alles;
    private LinearLayout appLijst;
    private final TextView[] dagKnop = new TextView[7];

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Regels r = Regels.van(this);
        int nr = getIntent().getIntExtra("nr", -1);
        if (nr >= 0 && nr < r.blokken.size()) {
            bestaand = r.blokken.get(nr);
            w.id = bestaand.id;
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
        naam = Ui.invoer(this, "Naam, bijvoorbeeld Nachtrust", w.naam);
        if (bestaand == null) {
            LinearLayout vb = new LinearLayout(this);
            vb.setOrientation(LinearLayout.VERTICAL);
            Ui.raster(vb, new String[]{"Nachtrust", "Werk", "Avondeten"}, -1, i -> {
                if (i == 0) voorbeeld("Nachtrust", 22 * 60, 7 * 60, 0b1111111);
                else if (i == 1) voorbeeld("Werk", 9 * 60, 17 * 60, 0b0011111);
                else voorbeeld("Avondeten", 17 * 60 + 30, 18 * 60 + 30, 0b1111111);
            });
            l.addView(Ui.tekst(this, "Kies een voorbeeld of vul zelf in", 14, R.color.zacht, false), Ui.breed(this, 8));
            l.addView(vb, Ui.breed(this, 8));
        }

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
            dagKnop[i] = d;
            d.setOnClickListener(v -> { w.dagen ^= bit; stijlDag(d, bit); toonTijd(); });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, Ui.dp(this, 48), 1);
            p.setMargins(Ui.dp(this, 2), 0, Ui.dp(this, 2), 0);
            dagen.addView(d, p);
        }
        k.addView(dagen, Ui.breed(this, 12));
        l.addView(k, Ui.breed(this, 8));
        toonTijd();

        Ui.onderknop(l, "Bewaren", v -> bewaar());

        LinearLayout kop = Ui.rij(this);
        kop.addView(Ui.tekst(this, "Apps die dicht gaan", 16, R.color.tekst, true), Ui.rest());
        alles = Ui.knop(this, "Alles", false, v -> kiesAlles());
        kop.addView(alles);
        l.addView(kop, Ui.breed(this, 20));
        for (Groep g : r.groepen)
            l.addView(Ui.knop(this, "Categorie " + g.naam, false, v -> wissel(g.apps)), Ui.breed(this, 8));
        appLijst = Ui.kaart(this);
        l.addView(appLijst, Ui.breed(this, 8));
        if (bestaand != null) Ui.balkknop(l, "Verwijderen", v -> Ui.dialoog(this)
                .setMessage("Bloktijd " + bestaand.naam + " verwijderen?")
                .setPositiveButton("Verwijderen", (d, x) -> { Ui.wijzig(this, () -> r.blokken.remove(bestaand)); finish(); })
                .setNegativeButton("Annuleren", null).show());
        beginBewerken(b);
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

    private void voorbeeld(String n, int begin, int eind, int dagen) {
        naam.setText(n);
        w.van = begin;
        w.tot = eind;
        w.dagen = dagen;
        for (int i = 0; i < 7; i++) stijlDag(dagKnop[i], 1 << i);
        toonTijd();
    }

    private void stijlDag(TextView d, int bit) {
        boolean aan = (w.dagen & bit) != 0;
        d.setBackground(Ui.vlak(this, aan ? R.color.accent : R.color.vulling, 24));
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

    private void toonApps() { Ui.vinkjes(this, appLijst, w.apps); }

    /** Zet alle apps uit doel aan, of uit als ze al allemaal aan staan. */
    private void wissel(Set<String> doel) {
        if (w.apps.containsAll(doel)) w.apps.removeAll(doel);
        else w.apps.addAll(doel);
        toonApps();
    }

    private void kiesAlles() {
        if (w.apps.containsAll(Apps.zonderVaste(this))) w.apps.clear();
        else w.apps.addAll(Apps.zonderVaste(this));
        toonApps();
    }

    @Override
    String inhoud() {
        return naam.getText() + "|" + w.dagen + "|" + w.van + "|" + w.tot + "|" + new java.util.TreeSet<>(w.apps);
    }

    @Override
    void bewaar() {
        String mis = w.dagen == 0 ? "Kies minstens één dag" : w.apps.isEmpty() ? "Kies minstens één app" : null;
        if (mis != null) {
            Toast.makeText(this, mis, Toast.LENGTH_SHORT).show();
            return;
        }
        w.naam = naam.getText().toString().trim();
        if (w.naam.isEmpty()) w.naam = "Bloktijd";
        Regels r = Regels.van(this);
        Ui.wijzig(this, () -> {
            int i = r.blokken.indexOf(bestaand);
            if (i >= 0) r.blokken.set(i, w);
            else r.blokken.add(w);
        });
        finish();
    }
}
