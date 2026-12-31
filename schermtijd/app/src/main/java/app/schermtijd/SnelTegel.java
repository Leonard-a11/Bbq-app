package app.schermtijd;

import android.annotation.SuppressLint;
import android.app.PendingIntent;
import android.content.Intent;
import android.os.Build;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

/** Tegel in het snelmenu: zet één categorie in één tik uit en weer aan. */
public class SnelTegel extends TileService {
    @Override
    public void onStartListening() { toon(); }

    @Override
    public void onClick() {
        Regels r = Regels.van(this);
        Groep g = r.snelGroep();
        boolean uit = g != null && g.uit(Tijd.nu());
        // Weer aanzetten kan alleen hier zonder pincode, en niet als er een time-out loopt: stoppen kost kolen.
        if (g == null || !Toegang.gebruik(this) || uit && (g.streng || r.grill.lopend(g.id) != null || !Slot.open(this))) {
            openApp();
            return;
        }
        r.zetGroep(g, uit ? 0 : Groep.TOT_AAN);
        toon();
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    private void openApp() {
        Intent i = new Intent(this, HoofdActivity.class).putExtra("tab", 1).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (Build.VERSION.SDK_INT >= 34)
            startActivityAndCollapse(PendingIntent.getActivity(this, 2, i, PendingIntent.FLAG_IMMUTABLE));
        else startActivityAndCollapse(i);
    }

    private void toon() {
        Tile t = getQsTile();
        if (t == null) return;
        Groep g = Regels.van(this).snelGroep();
        boolean uit = g != null && g.uit(Tijd.nu());
        t.setLabel(g == null ? "Schermtijd" : g.naam + (uit ? " uit" : " aan"));
        t.setState(uit ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        t.updateTile();
    }
}
