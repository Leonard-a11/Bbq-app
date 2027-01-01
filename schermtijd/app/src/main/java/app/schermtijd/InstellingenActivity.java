package app.schermtijd;

import android.app.Activity;
import android.app.StatusBarManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.Switch;

import java.util.Locale;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;

/** Instellingen van de app en controle van de toestemmingen. */
public class InstellingenActivity extends Activity {
    private LinearLayout l;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        l = Ui.scherm(this, "Instellingen");
    }

    @Override
    protected void onResume() {
        super.onResume();
        toon();
    }

    private LinearLayout deel(String kop) {
        l.addView(Ui.tekst(this, kop, 16, R.color.tekst, true), Ui.breed(this, l.getChildCount() == 0 ? 8 : 24));
        LinearLayout k = Ui.kaart(this);
        l.addView(k, Ui.breed(this, 8));
        return k;
    }

    private void toon() {
        l.removeAllViews();
        Regels r = Regels.van(this);
        LinearLayout k = deel("Tijd bijna op");
        keuze(k, "Seintje vooraf", r.waarschuwMin, new int[]{0, 1, 5, 10, 15}, m -> m == 0 ? "Uit" : m + " min", m -> r.waarschuwMin = m);

        k = deel("Extra tijd");
        keuze(k, "Aantal keer per dag, per app", r.extraKeerMax, new int[]{0, 1, 2, 3, 5}, m -> m == 0 ? "Nooit" : m + "×", m -> r.extraKeerMax = m);
        keuze(k, "Hoe lang", r.extraMin, new int[]{1, 5, 10, 15}, m -> m + " min", m -> r.extraMin = m);

        k = deel("Zwakke momenten");
        Switch s = Ui.schakelaar(this, r.traag, aan -> { if (Ui.wijzig(this, () -> r.traag = aan)) l.post(this::toon); });
        s.setText("Versoepelen gaat pas morgenochtend in");
        s.setTextSize(16);
        s.setTextColor(getColor(R.color.tekst));
        s.setMinHeight(Ui.dp(this, 52));
        k.addView(s);
        k.addView(Ui.tekst(this, "Strenger maken kan altijd meteen. Een vergissing kun je vijf minuten lang terugdraaien.", 14, R.color.zacht, false));
        for (String wat : new java.util.ArrayList<>(r.morgen.keySet()))
            k.addView(Ui.keuzeRij(this, "Morgen: " + r.omschrijf(this, wat), "Toch niet", v -> { r.morgen.remove(wat); r.bewaar(); toon(); }));

        k = deel("Pincode");
        boolean pin = !r.pin.isEmpty();
        k.addView(Ui.tekst(this, "Nodig om limieten te wijzigen, iets weer aan te zetten of extra tijd te nemen. "
                + "Schrijf hem op: vergeten betekent de app opnieuw installeren.", 14, R.color.zacht, false));
        k.addView(Ui.knop(this, pin ? "Pincode wijzigen" : "Pincode instellen", !pin, v -> Slot.vraag(this, () -> Slot.kies(this, this::toon))), Ui.breed(this, 12));
        if (pin) k.addView(Ui.knop(this, "Pincode uitzetten", false, v -> Slot.vraag(this, () -> {
            r.pin = "";
            r.bewaar();
            toon();
        })), Ui.breed(this, 8));

        k = deel("Sneltegel");
        k.addView(Ui.tekst(this, "Zet een categorie in één tik uit vanuit het snelmenu, naast wifi en bluetooth.", 14, R.color.zacht, false));
        Groep g = r.snelGroep();
        if (g == null) k.addView(Ui.tekst(this, "Maak eerst een categorie.", 15, R.color.tekst, false), Ui.breed(this, 8));
        else {
            k.addView(Ui.keuzeRij(this, "Categorie", g.naam, v -> {
                String[] n = new String[r.groepen.size()];
                for (int i = 0; i < n.length; i++) n[i] = r.groepen.get(i).naam;
                Ui.dialoog(this).setTitle("Categorie voor de sneltegel")
                        .setItems(n, (d, i) -> { r.snel = n[i]; r.bewaar(); toon(); }).show();
            }));
            if (Build.VERSION.SDK_INT >= 33) k.addView(Ui.knop(this, "Tegel toevoegen", false, v ->
                    getSystemService(StatusBarManager.class).requestAddTileService(new ComponentName(this, SnelTegel.class),
                            getString(R.string.app_naam), Icon.createWithResource(this, R.drawable.ic_melding), getMainExecutor(), x -> { })),
                    Ui.breed(this, 8));
        }

        k = deel("Toestemmingen");
        toegang(k, "Gebruikstoegang", Toegang.gebruik(this), () -> Toegang.vraagGebruik(this));
        toegang(k, "Over andere apps tonen", Toegang.overlay(this), () -> Toegang.vraagOverlay(this));
        toegang(k, "Meldingen", Toegang.meldingen(this), () -> Toegang.vraagMeldingen(this));
        toegang(k, "Actief op de achtergrond", Toegang.accu(this), () -> Toegang.vraagAccu(this));
        if (Build.MANUFACTURER.toLowerCase(Locale.ROOT).contains("xiaomi"))
            k.addView(Ui.keuzeRij(this, "Automatisch starten (Xiaomi)", "Openen", v -> Toegang.open(this,
                    new Intent().setComponent(new ComponentName("com.miui.securitycenter",
                            "com.miui.permcenter.autostart.AutoStartManagementActivity")),
                    Toegang.appInfoIntent(this))));

        String versie = "";
        try {
            versie = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException e) {
            // het eigen pakket bestaat altijd
        }
        l.addView(Ui.tekst(this, "Schermtijd " + versie + "\nGeen internettoegang: alles blijft op je telefoon.", 13, R.color.zacht, false), Ui.breed(this, 24));
    }

    private void toegang(LinearLayout k, String naam, boolean aan, Runnable open) {
        k.addView(Ui.keuzeRij(this, naam, aan ? "In orde" : "Toestaan", v -> open.run()));
    }

    private void keuze(LinearLayout k, String naam, int nu, int[] opties, IntFunction<String> tekst, IntConsumer zet) {
        k.addView(Ui.keuzeRij(this, naam, tekst.apply(nu), v -> {
            String[] s = new String[opties.length];
            int sel = -1;
            for (int i = 0; i < s.length; i++) {
                s[i] = tekst.apply(opties[i]);
                if (opties[i] == nu) sel = i;
            }
            Ui.dialoog(this).setTitle(naam).setSingleChoiceItems(s, sel, (d, i) -> {
                Ui.wijzig(this, () -> zet.accept(opties[i]));
                d.dismiss();
                toon();
            }).show();
        }));
    }
}
