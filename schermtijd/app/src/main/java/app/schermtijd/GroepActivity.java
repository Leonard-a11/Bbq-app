package app.schermtijd;

import android.os.Bundle;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Categorie maken of wijzigen. Pas bij Bewaren wordt er iets vastgelegd. */
public class GroepActivity extends BewerkActivity {
    static final List<String> SOCIALS = Arrays.asList("com.instagram.android", "com.instagram.barcelona",
            "com.facebook.katana", "com.facebook.lite", "com.zhiliaoapp.musically", "com.ss.android.ugc.trill",
            "com.snapchat.android", "com.twitter.android", "com.reddit.frontpage", "com.pinterest",
            "com.linkedin.android", "com.bereal.ft", "com.tumblr", "xyz.blueskyweb.app", "org.joinmastodon.android");

    private Set<String> apps = new HashSet<>();
    private Groep bestaand;
    private EditText naam;
    private int[] limiet = {-1, -1};
    private LinearLayout limieten;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Regels r = Regels.van(this);
        int nr = getIntent().getIntExtra("nr", -1);
        bestaand = nr >= 0 && nr < r.groepen.size() ? r.groepen.get(nr) : null;
        boolean socials = getIntent().getBooleanExtra("socials", false);
        String begin = bestaand != null ? bestaand.naam : socials ? "Socials" : "";
        if (b != null) {
            begin = b.getString("naam");
            apps = new HashSet<>(b.getStringArrayList("apps"));
        } else if (bestaand != null) apps.addAll(bestaand.apps);

        LinearLayout l = Ui.scherm(this, bestaand == null ? "Nieuwe categorie" : "Categorie wijzigen");
        naam = Ui.invoer(this, "Naam, bijvoorbeeld Socials", begin);
        l.addView(naam, Ui.breed(this, 8));
        Ui.onderknop(l, "Bewaren", v -> bewaar());
        l.addView(Ui.tekst(this, "Limiet voor alles samen", 16, R.color.tekst, true), Ui.breed(this, 24));
        limieten = Ui.kaart(this);
        l.addView(limieten, Ui.breed(this, 8));
        if (b != null) limiet = b.getIntArray("limiet");
        else if (bestaand != null) limiet = bestaand.limiet.clone();
        Ui.limietKaart(limieten, limiet, false, n -> limiet = n);

        l.addView(Ui.tekst(this, "Apps in deze categorie", 16, R.color.tekst, true), Ui.breed(this, 24));
        LinearLayout lijst = Ui.kaart(this);
        l.addView(lijst, Ui.breed(this, 8));
        if (bestaand != null) Ui.balkknop(l, "Verwijderen", v -> Ui.dialoog(this)
                .setMessage("Categorie " + bestaand.naam + " verwijderen? De apps zelf blijven staan."
                        + (r.grill.lopend(bestaand.id) == null ? "" : " Er loopt een time-out: die brandt aan en kost "
                        + r.grill.lopend(bestaand.id).boete() + " kolen."))
                .setPositiveButton("Verwijderen", (d, x) -> {
                    if (!Ui.wijzig(this, () -> r.groepen.remove(bestaand))) {
                        r.grill.stop(bestaand.id, Tijd.nu());
                        r.bewaar();
                    }
                    finish();
                })
                .setNegativeButton("Annuleren", null).show());
        Runnable toon = () -> {
            if (socials && b == null) for (Apps.App a : Apps.lijst) if (SOCIALS.contains(a.id)) apps.add(a.id);
            Ui.vinkjes(this, lijst, apps);
            beginBewerken(b);
        };
        if (Apps.lijst.isEmpty()) Apps.laad(this, toon);
        else toon.run();
    }

    @Override
    String inhoud() { return naam.getText() + "|" + limiet[0] + "|" + limiet[1] + "|" + new java.util.TreeSet<>(apps); }

    @Override
    void bewaar() {
        if (apps.isEmpty()) {
            Toast.makeText(this, "Kies minstens één app", Toast.LENGTH_SHORT).show();
            return;
        }
        Groep g = bestaand == null ? new Groep() : bestaand;
        String n = naam.getText().toString().trim();
        Ui.wijzig(this, () -> {
            g.naam = n.isEmpty() ? "Categorie" : n;
            g.apps = apps;
            g.limiet = limiet;
            if (bestaand == null) Regels.van(this).groepen.add(g);
        });
        finish();
    }

    @Override
    protected void onSaveInstanceState(Bundle b) {
        super.onSaveInstanceState(b);
        b.putString("naam", naam.getText().toString());
        b.putIntArray("limiet", limiet);
        b.putStringArrayList("apps", new ArrayList<>(apps));
    }
}
