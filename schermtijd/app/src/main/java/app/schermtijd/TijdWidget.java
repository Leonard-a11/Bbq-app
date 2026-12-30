package app.schermtijd;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.view.View;
import android.widget.RemoteViews;

import java.time.ZoneId;
import java.util.List;

/** Widget voor het startscherm: per app de tijd die over is. */
public class TijdWidget extends AppWidgetProvider {
    @Override
    public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        if (Toegang.gebruik(c)) Meter.bijwerken(c);
        werkBij(c);
    }

    static void werkBij(Context c) {
        AppWidgetManager m = c.getSystemService(AppWidgetManager.class);
        ComponentName ik = new ComponentName(c, TijdWidget.class);
        if (m == null || m.getAppWidgetIds(ik).length == 0) return;
        ZoneId z = ZoneId.systemDefault();
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget);
        v.removeAllViews(R.id.rijen);
        List<Stand> l = Stand.metRegel(c);
        for (int i = 0; i < Math.min(8, l.size()); i++) {
            Stand s = l.get(i);
            RemoteViews r = new RemoteViews(c.getPackageName(), R.layout.widget_rij);
            r.setTextViewText(R.id.naam, s.naam);
            r.setTextViewText(R.id.rest, Tijd.stand(s.status, z));
            r.setTextColor(R.id.rest, c.getColor(Ui.kleur(s.status)));
            v.addView(R.id.rijen, r);
        }
        v.setViewVisibility(R.id.leeg, l.isEmpty() ? View.VISIBLE : View.GONE);
        v.setOnClickPendingIntent(R.id.widget, PendingIntent.getActivity(c, 0,
                new Intent(c, HoofdActivity.class), PendingIntent.FLAG_IMMUTABLE));
        m.updateAppWidget(m.getAppWidgetIds(ik), v);
    }
}
