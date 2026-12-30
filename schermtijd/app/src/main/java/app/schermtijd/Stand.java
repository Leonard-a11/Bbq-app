package app.schermtijd;

import android.content.Context;

import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Naam en stand van een app met een regel. */
class Stand {
    String id, naam;
    Regels.Status status;

    /** Eén regel voor melding en widget. */
    static class Regel {
        final String naam, tekst;
        final int kleur;

        Regel(String naam, String tekst, int kleur) {
            this.naam = naam;
            this.tekst = tekst;
            this.kleur = kleur;
        }
    }

    /** Kort overzicht: een categorie die dicht is krijgt één regel in plaats van een per app. */
    static List<Regel> overzicht(Context c, List<Stand> standen) {
        ZoneId z = ZoneId.systemDefault();
        List<Regel> uit = new ArrayList<>();
        Set<String> gehad = new HashSet<>();
        for (Groep g : Regels.van(c).groepenUit(Tijd.nu())) {
            uit.add(new Regel(g.naam, g.uitTot == Groep.TOT_AAN ? "uit" : "dicht tot " + Tijd.klok(g.uitTot, z), R.color.rood));
            gehad.addAll(g.apps);
        }
        Set<String> samen = new HashSet<>();
        for (Stand s : standen) {
            Regels.Status st = s.status;
            // Een app met extra tijd is wel open en blijft dus apart staan.
            if (gehad.contains(s.id) && st.geblokkeerd) continue;
            // Een gezamenlijke limiet: ook één regel, tenzij de app om een andere reden dicht is of eerder dichtgaat.
            boolean groep = st.limietVan != null && !st.extra && st.dichtTot() == 0
                    && st.over == Math.max(0, st.limiet - st.limietGebruikt);
            if (groep && !samen.add(st.limietVan)) continue;
            uit.add(new Regel(groep ? st.limietVan : s.naam, Tijd.stand(st, z), Ui.kleur(st)));
        }
        return uit;
    }

    /** Alle apps met een regel, de app met de minste tijd over eerst. */
    static List<Stand> metRegel(Context c) {
        Regels r = Regels.van(c);
        Map<String, Long> gebruik = Meter.vandaag();
        long nu = Tijd.nu();
        List<Stand> l = new ArrayList<>();
        for (String id : r.appsMetRegel()) {
            Regels.Status st = r.status(id, gebruik, nu, ZoneId.systemDefault());
            // Alleen een limiet op andere dagen: vandaag valt er niets te melden.
            if (st.over == Regels.Status.ONBEPERKT || !Apps.geinstalleerd(c, id)) continue;
            Stand s = new Stand();
            s.id = id;
            s.naam = Apps.naam(c, id);
            s.status = st;
            l.add(s);
        }
        l.sort((a, b) -> a.status.over != b.status.over
                ? Long.compare(a.status.over, b.status.over) : a.naam.compareToIgnoreCase(b.naam));
        return l;
    }
}
