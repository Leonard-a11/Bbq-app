package app.schermtijd;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Start de bewaking na het aanzetten van de telefoon en na een update van de app. */
public class StartReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        String a = i.getAction();
        if (Intent.ACTION_BOOT_COMPLETED.equals(a) || Intent.ACTION_MY_PACKAGE_REPLACED.equals(a)) WaakService.start(c);
    }
}
