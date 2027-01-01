package app.schermtijd;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

import android.app.Activity;
import android.app.AppOpsManager;
import android.app.Application;
import android.app.Notification;
import android.app.NotificationManager;
import android.app.usage.UsageStatsManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.GradientDrawable;
import android.os.Looper;
import android.os.Process;
import android.provider.Settings;
import android.view.View;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ServiceController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowPackageManager;
import org.robolectric.shadows.ShadowSettings;
import org.robolectric.shadows.ShadowUsageStatsManager;

import java.io.File;
import java.io.FileOutputStream;
import java.time.Duration;

/** Draait de echte service en schermen in een nagebootst Android. Afbeeldingen: app/build/schermen. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "nl-w392dp-h800dp-xhdpi")
public class BewakingTest {
    static final long MIN = 60_000;
    static final String THUIS = "nl.thuis", INSTA = "nl.insta";
    Application c;
    ShadowUsageStatsManager gebruik;
    Regels regels;
    long nu;

    @Before public void klaarzetten() throws Exception {
        c = RuntimeEnvironment.getApplication();
        for (Object[] v : new Object[][]{{Regels.class, "een"}, {Meter.class, "teller"}, {WaakService.class, "actief"}}) {
            java.lang.reflect.Field f = ((Class<?>) v[0]).getDeclaredField((String) v[1]);
            f.setAccessible(true);
            f.set(null, null);
        }
        shadowOf(c.getSystemService(AppOpsManager.class)).setMode(AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(), c.getPackageName(), AppOpsManager.MODE_ALLOWED);
        ShadowSettings.setCanDrawOverlays(true);
        gebruik = shadowOf(c.getSystemService(UsageStatsManager.class));
        app(THUIS, "Startscherm", Intent.CATEGORY_HOME, 0xFF888888);
        app(INSTA, "Instagram", Intent.CATEGORY_LAUNCHER, 0xFFC13584);
        app("nl.yt", "YouTube", Intent.CATEGORY_LAUNCHER, 0xFFE02F2F);
        app("nl.app", "WhatsApp", Intent.CATEGORY_LAUNCHER, 0xFF25A35A);
        app("nl.nu", "NU.nl", Intent.CATEGORY_LAUNCHER, 0xFF1A2F6B);
        app("nl.spel", "Een spel met een heel erg lange naam", Intent.CATEGORY_LAUNCHER, 0xFFB98A1B);
        regels = Regels.van(c);
        // Altijd om half negen 's avonds, zodat de uitkomst niet van het moment van testen afhangt.
        java.time.ZoneId z = java.time.ZoneId.systemDefault();
        Tijd.verschuiving = java.time.LocalDate.of(2026, 3, 4).atTime(20, 30).atZone(z).toInstant().toEpochMilli()
                - System.currentTimeMillis();
        nu = Tijd.nu();
    }

    void app(String id, String naam, String categorie, int kleur) {
        ShadowPackageManager pm = shadowOf(c.getPackageManager());
        PackageInfo p = new PackageInfo();
        p.packageName = id;
        p.applicationInfo = new ApplicationInfo();
        p.applicationInfo.packageName = id;
        p.applicationInfo.nonLocalizedLabel = naam;
        pm.installPackage(p);
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(kleur);
        pm.setApplicationIcon(id, g);
        ComponentName n = new ComponentName(id, id + ".Main");
        ActivityInfo a = new ActivityInfo();
        a.packageName = id;
        a.name = n.getClassName();
        a.applicationInfo = p.applicationInfo;
        pm.addOrUpdateActivity(a);
        IntentFilter f = new IntentFilter(Intent.ACTION_MAIN);
        f.addCategory(categorie);
        f.addCategory(Intent.CATEGORY_DEFAULT);
        try { pm.addIntentFilterForActivity(n, f); } catch (Exception e) { throw new RuntimeException(e); }
    }

    void open(String id, long t) { gebruik.addEvent(id, t, Teller.OPEN); }
    void dicht(String id, long t) { gebruik.addEvent(id, t, Teller.PAUZE); }

    int aantalSchermen() {
        return android.view.inspector.WindowInspector.getGlobalWindowViews().size();
    }

    View bovenste() {
        java.util.List<View> v = android.view.inspector.WindowInspector.getGlobalWindowViews();
        return v.get(v.size() - 1);
    }

    static View zoek(View v, String begin) {
        if (v instanceof android.widget.TextView && ((android.widget.TextView) v).getText().toString().startsWith(begin)) return v;
        if (v instanceof android.view.ViewGroup) for (int i = 0; i < ((android.view.ViewGroup) v).getChildCount(); i++) {
            View r = zoek(((android.view.ViewGroup) v).getChildAt(i), begin);
            if (r != null) return r;
        }
        return null;
    }

    void wacht(long sec) {
        for (long i = 0; i < sec; i++) {
            Tijd.verschuiving += 1000;
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1));
        }
    }

    ServiceController<WaakService> service() {
        return Robolectric.buildService(WaakService.class, new Intent()).create().startCommand(0, 1);
    }

    @Test public void sluitAppAlsLimietOpIsEnGeeftExtraTijd() {
        regels.zetLimiet(INSTA, 0, 0);
        open(INSTA, nu);
        service();
        assertEquals(1, aantalSchermen());
        assertTrue(shadowOf(c).getNextStartedActivity().hasCategory(Intent.CATEGORY_HOME));
        teken(bovenste(), "blokscherm");

        View extra = zoek(bovenste(), "Nog 5 minuten");
        extra.performClick();
        assertEquals(0, aantalSchermen());
        assertEquals(INSTA, shadowOf(c).getNextStartedActivity().getComponent().getPackageName());
        assertEquals(2, regels.extraOver(INSTA, Tijd.vandaag()));
        wacht(60);
        assertEquals("tijdens extra tijd open", 0, aantalSchermen());
        wacht(5 * 60);
        assertEquals("daarna weer dicht", 1, aantalSchermen());
    }

    @Test public void bloktijdSluitEnAndereAppsNiet() {
        Blok b = new Blok();
        b.naam = "Hele dag";
        b.van = b.tot = 0;
        b.apps.add(INSTA);
        regels.blokken.add(b);
        open("nl.yt", nu);
        service();
        wacht(3);
        assertEquals(0, aantalSchermen());
        dicht("nl.yt", Tijd.nu());
        open(INSTA, Tijd.nu());
        wacht(2);
        assertEquals(1, aantalSchermen());
        // inkomend gesprek: blokscherm gaat opzij
        dicht(INSTA, Tijd.nu());
        open("nl.app", Tijd.nu());
        wacht(2);
        assertEquals(0, aantalSchermen());
    }

    @Test public void waarschuwtEenKeerEnSluitDaarna() {
        regels.zetLimiet(INSTA, 5, 5);
        open(INSTA, nu);
        service();
        wacht(2);
        NotificationManager m = c.getSystemService(NotificationManager.class);
        assertEquals("Instagram: nog 5 min", shadowOf(m).getNotification(2).extras.getString(Notification.EXTRA_TITLE));
        assertTrue(shadowOf(m).getNotification(1).extras.getString(Notification.EXTRA_TITLE).startsWith("Instagram: nog"));
        m.cancel(2);
        wacht(200);
        assertNull(shadowOf(m).getNotification(2));
        assertEquals(0, aantalSchermen());
        wacht(120);
        assertEquals(1, aantalSchermen());
    }

    @Test public void categorieInEenKeerUitEnWeerAan() {
        voorbeeld();
        Groep g = regels.groepen.get(0);
        HoofdActivity h = scherm(HoofdActivity.class, new Intent(), "leeg");
        View v = h.getWindow().getDecorView();
        service();
        open(INSTA, Tijd.nu());
        wacht(2);
        assertFalse(regels.status(INSTA, 0, Tijd.nu(), java.time.ZoneId.systemDefault()).geblokkeerd);
        zoek(v, "Uitzetten").performClick();
        assertTrue(g.uit(Tijd.nu()));
        assertTrue(regels.status("nl.app", 0, Tijd.nu(), java.time.ZoneId.systemDefault()).geblokkeerd);
        wacht(2);
        View b = bovenste();
        assertNotNull(zoek(b, "Instagram staat uit"));
        zoek(b, "Oké").performClick();
        dicht(INSTA, Tijd.nu());
        zoek(v, "Weer aanzetten").performClick();
        assertFalse(g.uit(Tijd.nu()));
    }

    String melding(String wat) {
        return shadowOf(c.getSystemService(NotificationManager.class)).getNotification(1).extras.getString(wat);
    }

    @Test public void meldingVatCategorieSamen() {
        voorbeeld();
        regels.zetGroep(regels.groepen.get(0), nu + 5 * MIN);
        service();
        assertEquals("Socials: dicht tot 20:35", melding(Notification.EXTRA_TITLE));
        assertEquals("Nieuws: dicht tot 21:15 · Een spel met een heel erg lange naam: dicht · +1", melding(Notification.EXTRA_TEXT));
        regels.zetGroep(regels.groepen.get(0), 0);
        open("nl.yt", Tijd.nu());
        wacht(2);
        assertEquals("YouTube: nog 55 min", melding(Notification.EXTRA_TITLE));
        assertEquals("5 min van 1 u gebruikt", melding(Notification.EXTRA_TEXT));
    }

    @Test public void kijktMinderVaakAlsHetKan() {
        assertEquals(60_000, WaakService.wacht(Stand.metRegel(c)));
        regels.zetLimiet(INSTA, 30, 30);
        assertEquals(10_000, WaakService.wacht(Stand.metRegel(c)));
        service();
        // een nieuwe regel werkt meteen, ook als de volgende controle pas later zou zijn
        open("nl.yt", Tijd.nu());
        regels.zetLimiet("nl.yt", 0, 0);
        wacht(1);
        assertEquals(1, aantalSchermen());
        assertEquals(1000, WaakService.wacht(Stand.metRegel(c)));
    }

    @Test public void tipZetLimietInTweeTikken() {
        voorbeeld();
        shadowOf(c.getSystemService(android.os.PowerManager.class)).setIgnoringBatteryOptimizations(c.getPackageName(), true);
        regels.limieten.clear();
        regels.groepen.clear();
        regels.blokken.clear();
        HoofdActivity h = scherm(HoofdActivity.class, new Intent(), "tip");
        h.toonWeek(Meter.week(c));
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100));
        View v = h.getWindow().getDecorView();
        teken(v, "tip");
        assertNotNull(zoek(v, "Begin met Instagram"));
        zoek(v, "Limiet instellen").performClick();
        View d = org.robolectric.shadows.ShadowDialog.getLatestDialog().getWindow().getDecorView();
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100));
        teken(d, "limietkeuze");
        zoek(d, "30 min").performClick();
        assertArrayEquals(new int[]{30, 30}, regels.limieten.get(INSTA));
    }

    @Test public void terugVraagtAlleenNaWijziging() {
        voorbeeld();
        BlokActivity a = scherm(BlokActivity.class, new Intent().putExtra("nr", 0), "terug");
        a.terug();
        assertTrue(a.isFinishing());
        BlokActivity n = scherm(BlokActivity.class, new Intent(), "terug");
        zoek(n.getWindow().getDecorView(), "Werk").performClick();
        n.terug();
        assertFalse(n.isFinishing());
        android.app.AlertDialog d = (android.app.AlertDialog) org.robolectric.shadows.ShadowDialog.getLatestDialog();
        d.getButton(android.app.AlertDialog.BUTTON_NEGATIVE).performClick();
        shadowOf(Looper.getMainLooper()).idle();
        assertTrue(n.isFinishing());
        assertEquals(1, regels.blokken.size());
    }

    @Test public void gehaaldeTimeoutGeeftKolenEnMelding() {
        regels.zetPauze(INSTA, "Instagram", nu + 15 * MIN, false);
        service();
        wacht(15 * 60 + 2);
        assertEquals(3, regels.grill.saldo);
        assertEquals(1, (int) regels.grill.klaar.get("Hotdog"));
        NotificationManager m = c.getSystemService(NotificationManager.class);
        assertEquals("🌭 Hotdog klaar! +3 kolen", shadowOf(m).getNotification(3).extras.getString(Notification.EXTRA_TITLE));
    }

    @Test public void stoppenWaarschuwtEnBrandtAan() {
        regels.zetPauze(INSTA, "Instagram", nu + 60 * MIN, false);
        Tijd.verschuiving += 2 * MIN;
        AppActivity a = scherm(AppActivity.class, AppActivity.voor(c, INSTA), "leeg");
        zoek(a.getWindow().getDecorView(), "Time-out stoppen").performClick();
        assertTrue("eerst bevestigen", regels.heeftPauze(INSTA, nu));
        android.app.AlertDialog d = (android.app.AlertDialog) org.robolectric.shadows.ShadowDialog.getLatestDialog();
        d.getButton(android.app.AlertDialog.BUTTON_NEGATIVE).performClick();
        shadowOf(Looper.getMainLooper()).idle();
        assertFalse(regels.heeftPauze(INSTA, nu));
        assertEquals(1, regels.grill.aangebrand);
        assertEquals(-24, regels.grill.saldo);
        assertTrue(regels.grill.verwerk(nu + 120 * MIN).isEmpty());
    }

    @Test public void vraagtWaaromBijOpenen() {
        regels.plan.start(java.util.Collections.singleton(INSTA), 30, "ik me verveel", "pak ik mijn boek", Tijd.vandaag());
        open("nl.nu", nu);
        service();
        wacht(3);
        assertEquals(0, aantalSchermen());
        naar("nl.nu", INSTA);
        wacht(2);
        assertEquals(1, aantalSchermen());
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100));
        teken(bovenste(), "vraag");
        zoek(bovenste(), "Verveling").performClick();
        assertEquals("meetweek: meteen door", 0, aantalSchermen());
        wacht(120);
        assertEquals("niet tijdens het gebruik", 0, aantalSchermen());
        for (int i = 0; i < 3; i++) {
            naar(INSTA, THUIS);
            wacht(20);
            naar(THUIS, INSTA);
            wacht(2);
            assertEquals("elke keer opnieuw", 1, aantalSchermen());
            zoek(bovenste(), "Iets nodig").performClick();
            wacht(5);
            assertEquals(0, aantalSchermen());
        }
        naar(INSTA, THUIS);
        wacht(20);

        regels.plan.begin = 60;
        regels.plan.stap = 2;
        regels.plan.zetLimiet();
        while (shadowOf(c).getNextStartedActivity() != null) { }
        naar(THUIS, INSTA);
        wacht(2);
        zoek(bovenste(), "Gewoonte").performClick();
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100));
        teken(bovenste(), "afspraak");
        assertNotNull(zoek(bovenste(), "Als ik me verveel, dan pak ik mijn boek."));
        assertFalse(zoek(bovenste(), "Toch openen").isEnabled());
        wacht(6);
        assertTrue(zoek(bovenste(), "Toch openen").isEnabled());
        zoek(bovenste(), "Doe ik").performClick();
        assertEquals(0, aantalSchermen());
        assertTrue(shadowOf(c).getNextStartedActivity().hasCategory(Intent.CATEGORY_HOME));
        assertEquals(1, regels.plan.afgezien);
        assertEquals(1, regels.plan.aantal(0));
        // het startscherm komt pas even later; de vraag mag niet meteen terugspringen
        wacht(2);
        assertEquals(0, aantalSchermen());
        naar(INSTA, THUIS);
        naar(THUIS, INSTA);
        wacht(2);
        assertEquals("meteen terug na Doe ik", 1, aantalSchermen());
        // wegvegen naar het startscherm is geen sluiproute
        naar(INSTA, THUIS);
        wacht(2);
        assertEquals(0, aantalSchermen());
        // startscherm of gesprek: de vraag gaat vanzelf weg
        naar(THUIS, INSTA);
        wacht(2);
        assertEquals(1, aantalSchermen());
        naar(INSTA, "nl.app");
        wacht(2);
        assertEquals(0, aantalSchermen());
    }

    @Test public void programmaSchermen() {
        voorbeeld();
        regels.limieten.clear();
        PlanActivity a = scherm(PlanActivity.class, new Intent(), "plan-start");
        View v = a.getWindow().getDecorView();
        zoek(v, "Programma starten").performClick();
        assertFalse("zonder apps niet", regels.plan.actief);
        zoek(v, "Instagram").performClick();
        zoek(v, "45 min").performClick();
        zoek(v, "Programma starten").performClick();
        assertTrue(regels.plan.actief);
        assertTrue(regels.traag);
        assertEquals(45, regels.plan.doel);
        assertNotNull(zoek(a.getWindow().getDecorView(), "Alleen kijken"));

        Plan p = regels.plan;
        java.time.LocalDate d = Tijd.vandaag();
        p.start(java.util.Collections.singleton(INSTA), 30, "ik me verveel op de bank", "pak ik mijn boek", d.minusDays(23));
        int[] m = {110, 95, 80, 102, 90, 120, 103, 70, 85, 60, 95, 80, 74, 66, 60, 71, 55, 64, 90, 58, 62, 40, 35};
        for (int dag = 0; dag < m.length; dag++) {
            java.util.List<java.util.Map<String, Long>> w = new java.util.ArrayList<>();
            for (int i = 0; i < 7; i++) w.add(java.util.Collections.emptyMap());
            w.set(5, java.util.Collections.singletonMap(INSTA, m[dag] * MIN));
            if (dag == 15) for (int i = 0; i < 6; i++) p.antwoord(i % 3 == 0 ? 1 : 0, nu);
            p.verwerk(w, d.minusDays(22 - dag));
        }
        for (int i : new int[]{0, 0, 0, 0, 1, 1, 2, 3}) p.antwoord(i, nu);
        p.afgezien = 5;
        for (String t : new String[]{"licht-", "donker-"}) {
            if (t.startsWith("donker")) RuntimeEnvironment.setQualifiers("+night");
            a = scherm(PlanActivity.class, new Intent(), t + "plan");
            View s = zoek(a.getWindow().getDecorView(), "Je afspraak met jezelf");
            assertNotNull(zoek(a.getWindow().getDecorView(), "Terugblik week 3"));
            assertNotNull(zoek(a.getWindow().getDecorView(), "38 min van 1 u 10 min"));
            while (!(s instanceof android.widget.ScrollView)) s = (View) s.getParent();
            s.scrollTo(0, 5000);
            teken(a.getWindow().getDecorView(), t + "plan2");
        }
        RuntimeEnvironment.setQualifiers("+notnight");
        zoek(a.getWindow().getDecorView(), "Verder").performClick();
        assertFalse(p.terugblik);
        HoofdActivity h = scherm(HoofdActivity.class, new Intent(), "plan-hoofd");
        assertNotNull(zoek(h.getWindow().getDecorView(), "Programma: nog"));
        p.stap = Plan.KLAAR;
        a = scherm(PlanActivity.class, new Intent(), "plan-klaar");
        zoek(a.getWindow().getDecorView(), "Limiet houden").performClick();
        assertFalse(p.actief);
        assertEquals(30, regels.groepen.get(regels.groepen.size() - 1).limiet[0]);
    }

    @Test public void weekWordtVanzelfAfgesloten() throws Exception {
        regels.plan.start(java.util.Collections.singleton(INSTA), 30, "a", "b", Tijd.vandaag().minusDays(7));
        for (int i = 1; i < 7; i++) {
            open(INSTA, nu - i * 1440 * MIN - 95 * MIN);
            dicht(INSTA, nu - i * 1440 * MIN);
        }
        service();
        for (int i = 0; i < 50 && regels.plan.stap == 0; i++) {
            Thread.sleep(20);
            shadowOf(Looper.getMainLooper()).idle();
        }
        assertEquals(1, regels.plan.stap);
        assertEquals(95, regels.plan.begin);
        assertTrue(shadowOf(c.getSystemService(NotificationManager.class)).getNotification(4).extras.getString(Notification.EXTRA_TEXT).startsWith("Week 1 zit erop"));
    }

    void naar(String van, String app) {
        dicht(van, Tijd.nu());
        open(app, Tijd.nu());
        wacht(2);
    }

    @Test public void hardcoreSluitHeleTelefoonBehalveBellen() {
        shadowOf(c.getSystemService(android.telecom.TelecomManager.class)).setDefaultDialer("nl.bel");
        android.media.AudioManager geluid = c.getSystemService(android.media.AudioManager.class);
        service();
        open("nl.nu", Tijd.nu());
        wacht(1);
        regels.startHardcore(30);
        wacht(3);
        assertEquals("ook zonder regel voor die app", 1, aantalSchermen());
        assertTrue(shadowOf(c).getNextStartedActivity().hasCategory(Intent.CATEGORY_HOME));
        naar("nl.nu", THUIS);
        assertEquals("ook op het startscherm", 1, aantalSchermen());
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100));
        teken(bovenste(), "hardcore");
        bovenste().dispatchKeyEvent(new android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, android.view.KeyEvent.KEYCODE_BACK));
        assertEquals("terugknop doet niets", 1, aantalSchermen());

        // scherm uit en weer aan
        c.sendBroadcast(new Intent(Intent.ACTION_SCREEN_OFF));
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(0, aantalSchermen());
        c.sendBroadcast(new Intent(Intent.ACTION_SCREEN_ON));
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals("na ontgrendelen meteen terug", 1, aantalSchermen());

        // zelf bellen
        while (shadowOf(c).getNextStartedActivity() != null) { }
        zoek(bovenste(), "Bellen").performClick();
        assertEquals(Intent.ACTION_DIAL, shadowOf(c).getNextStartedActivity().getAction());
        wacht(3);
        assertEquals(0, aantalSchermen());
        naar(THUIS, "nl.bel");
        wacht(60);
        assertEquals("telefoon-app blijft open", 0, aantalSchermen());
        naar("nl.bel", INSTA);
        assertEquals("andere app niet", 1, aantalSchermen());
        naar(INSTA, THUIS);
        // "Bellen" is geen sluiproute naar andere apps
        zoek(bovenste(), "Bellen").performClick();
        naar(THUIS, INSTA);
        assertEquals(1, aantalSchermen());

        // gebeld worden
        geluid.setMode(android.media.AudioManager.MODE_RINGTONE);
        wacht(2);
        assertEquals(0, aantalSchermen());
        geluid.setMode(android.media.AudioManager.MODE_NORMAL);
        wacht(2);
        assertEquals(1, aantalSchermen());

        wacht(30 * 60);
        assertEquals("na afloop open", 0, aantalSchermen());
        assertEquals("4 per 5 minuten", 24, regels.grill.saldo);
    }

    @Test public void hardcoreNoodstop() {
        service();
        regels.startHardcore(15);
        wacht(5);
        zoek(bovenste(), "Toch niet").performClick();
        wacht(1);
        assertEquals(0, aantalSchermen());
        assertEquals("eerste minuut gratis", 0, regels.grill.saldo);

        regels.startHardcore(15);
        wacht(70);
        zoek(bovenste(), "Noodstop (−24").performClick();
        wacht(10);
        zoek(bovenste(), "Denk er nog").performClick();
        assertNotNull("te vroeg", regels.hardcore(Tijd.nu()));
        wacht(21);
        zoek(bovenste(), "Ja, stop").performClick();
        wacht(1);
        assertEquals(0, aantalSchermen());
        assertEquals(-24, regels.grill.saldo);
    }

    @Test public void hardcoreKanNooitBlijvenHangen() throws Exception {
        service();
        regels.startHardcore(15);
        long start = Tijd.nu();
        wacht(2);
        // overleeft opnieuw opstarten
        Regels k = new Regels();
        k.lees(new org.json.JSONObject(regels.schrijf().toString()));
        assertTrue(k.hardcore(Tijd.nu()).hard);
        // klok een dag terug
        assertNull(k.hardcore(start - 1440 * MIN));
        // toegang ingetrokken
        shadowOf(c.getSystemService(AppOpsManager.class)).setMode(AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(), c.getPackageName(), AppOpsManager.MODE_IGNORED);
        wacht(2);
        assertEquals(0, aantalSchermen());
    }

    @Test public void hardcoreKiezen() {
        HoofdActivity h = scherm(HoofdActivity.class, new Intent(), "leeg");
        Ui.vraagHardcore(h);
        View d = org.robolectric.shadows.ShadowDialog.getLatestDialog().getWindow().getDecorView();
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100));
        teken(d, "hardkeuze");
        zoek(d, "🍔").performClick();
        assertEquals(30, regels.hardcore(Tijd.nu()).minuten());
    }

    @Test public void strengeTimeoutIsNietTeStoppen() {
        regels.zetPauze(INSTA, "Instagram", nu + 10 * MIN, true);
        open(INSTA, nu);
        service();
        assertNull(zoek(bovenste(), "Nog 5 minuten"));
        regels.zetPauze(INSTA, "Instagram", 0, false);
        assertTrue(regels.heeftPauze(INSTA, nu));
        assertFalse(regels.heeftPauze(INSTA, nu + 10 * MIN));
    }

    @Test public void pincodeVoorExtraTijd() {
        regels.pin = Slot.maak("1234");
        regels.zetLimiet(INSTA, 0, 0);
        open(INSTA, nu);
        service();
        Slot.dicht();
        zoek(bovenste(), "Nog 5 minuten").performClick();
        assertEquals("nog niets gegeven", 3, regels.extraOver(INSTA, Tijd.vandaag()));
        android.app.AlertDialog d = (android.app.AlertDialog) org.robolectric.shadows.ShadowDialog.getLatestDialog();
        android.widget.EditText e = (android.widget.EditText) d.getCurrentFocus();
        e.setText("1234");
        d.getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick();
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(2, regels.extraOver(INSTA, Tijd.vandaag()));
        assertFalse(Slot.klopt(regels.pin, "1235"));
    }

    @Test public void timeoutLooptVanzelfAf() {
        regels.zetPauze("nl.yt", "YouTube", nu + 2 * MIN, false);
        open("nl.yt", nu);
        service();
        assertEquals(1, aantalSchermen());
        assertNotNull(zoek(bovenste(), "YouTube is dicht tot 20:32"));
        zoek(bovenste(), "Oké").performClick();
        dicht("nl.yt", Tijd.nu());
        wacht(121);
        open("nl.yt", Tijd.nu());
        wacht(2);
        assertEquals(0, aantalSchermen());
    }

    // --- schermen ---

    void voorbeeld() {
        long d = nu - 60 * MIN;
        Object[][] g = {{INSTA, 38}, {"nl.yt", 5}, {"nl.app", 9}, {"nl.nu", 4}};
        for (Object[] x : g) {
            open((String) x[0], d);
            d += (int) x[1] * MIN;
            dicht((String) x[0], d);
        }
        for (int i = 1; i < 7; i++) {
            open(INSTA, nu - i * 1440 * MIN - 95 * MIN);
            dicht(INSTA, nu - i * 1440 * MIN - (95 - 13 * i) * MIN);
        }
        regels.zetLimiet(INSTA, 45, 90);
        regels.zetLimiet("nl.yt", 60, 60);
        regels.zetLimiet("nl.spel", 0, 0);
        Blok b = new Blok();
        b.naam = "Nachtrust";
        b.apps.add(INSTA);
        b.apps.add("nl.app");
        regels.blokken.add(b);
        Apps.lijst = Apps.lees(c);
        Groep g1 = new Groep();
        g1.naam = "Socials";
        g1.limiet = new int[]{90, 90};
        g1.apps.add(INSTA);
        g1.apps.add("nl.app");
        regels.groepen.add(g1);
        Groep g2 = new Groep();
        g2.naam = "Nieuws";
        g2.apps.add("nl.nu");
        regels.groepen.add(g2);
        regels.zetGroep(g2, nu + 45 * MIN);
    }

    void teken(View v, String naam) {
        float s = c.getResources().getDisplayMetrics().density;
        if (v.getWidth() == 0) {
            v.measure(View.MeasureSpec.makeMeasureSpec((int) (392 * s), View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec((int) (800 * s), View.MeasureSpec.EXACTLY));
            v.layout(0, 0, v.getMeasuredWidth(), v.getMeasuredHeight());
        }
        Bitmap b = Bitmap.createBitmap(v.getWidth(), v.getHeight(), Bitmap.Config.ARGB_8888);
        v.draw(new Canvas(b));
        File f = new File("build/schermen/" + naam + ".png");
        f.getParentFile().mkdirs();
        try (FileOutputStream o = new FileOutputStream(f)) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
        catch (java.io.IOException e) { throw new RuntimeException(e); }
    }

    <T extends Activity> T scherm(Class<T> k, Intent i, String naam) {
        T a = Robolectric.buildActivity(k, i).setup().get();
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100));
        if (a instanceof HoofdActivity) ((HoofdActivity) a).ververs();
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100));
        teken(a.getWindow().getDecorView(), naam);
        return a;
    }

    void alleSchermen(String v) {
        voorbeeld();
        HoofdActivity h = scherm(HoofdActivity.class, new Intent(), v + "hoofd-stappen");
        assertNotNull(zoek(h.getWindow().getDecorView(), "Instagram"));
        shadowOf(c.getSystemService(android.os.PowerManager.class)).setIgnoringBatteryOptimizations(c.getPackageName(), true);
        h = scherm(HoofdActivity.class, new Intent(), v + "hoofd");
        h.kies(1);
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100));
        teken(h.getWindow().getDecorView(), v + "categorieen");
        h.kies(2);
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100));
        teken(h.getWindow().getDecorView(), v + "bloktijden");
        h.toonWeek(Meter.week(c));
        h.kies(3);
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100));
        teken(h.getWindow().getDecorView(), v + "inzicht");
        regels.grill.klaar.put("Hotdog", 4);
        regels.grill.klaar.put("Spareribs", 2);
        regels.grill.goud.put("Spareribs", 1);
        regels.grill.hitte = 4;
        if (v.startsWith("donker")) regels.grill.neemAan(3, nu);
        regels.grill.voortgang = 310;
        regels.grill.verdiend = 168;
        regels.grill.saldo = 118;
        Grill.Beloning b1 = new Grill.Beloning();
        b1.naam = "Mooie côte de boeuf";
        b1.prijs = 300;
        regels.grill.beloningen.add(b1);
        h.kies(4);
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100));
        View grill = h.getWindow().getDecorView();
        assertNotNull(zoek(grill, "Hamburger op het vuur"));
        teken(grill, v + "grill");
        View schuif = zoek(grill, "Doelen van vandaag");
        while (!(schuif instanceof android.widget.ScrollView)) schuif = (View) schuif.getParent();
        schuif.scrollTo(0, 860);
        teken(grill, v + "grill2");
        scherm(InstellingenActivity.class, new Intent(), v + "instellingen");
        AppActivity a = scherm(AppActivity.class, AppActivity.voor(c, INSTA), v + "app");
        a.toonWeek(Meter.week(c));
        teken(a.getWindow().getDecorView(), v + "app");
        scherm(GroepActivity.class, new Intent().putExtra("nr", 0), v + "categorie");
        scherm(BlokActivity.class, new Intent(), v + "blok-nieuw");
        scherm(BlokActivity.class, new Intent().putExtra("nr", 0), v + "blok");
    }

    /** Tekent via de echte grafische kaartroute, waar de navigatiebalk de inhoud vervaagt. */
    @Test public void glasbalkVervaagt() throws Exception {
        voorbeeld();
        HoofdActivity h = scherm(HoofdActivity.class, new Intent(), "leeg");
        h.toonWeek(Meter.week(c));
        h.kies(3);
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100));
        View v = h.getWindow().getDecorView();
        android.graphics.RenderNode n = new android.graphics.RenderNode("proef");
        n.setPosition(0, 0, v.getWidth(), v.getHeight());
        android.graphics.RecordingCanvas r = n.beginRecording();
        assertTrue(r.isHardwareAccelerated());
        v.draw(r);
        n.endRecording();
        try (android.media.ImageReader lezer = android.media.ImageReader.newInstance(v.getWidth(), v.getHeight(),
                android.graphics.PixelFormat.RGBA_8888, 1)) {
            android.graphics.HardwareRenderer hr = new android.graphics.HardwareRenderer();
            hr.setSurface(lezer.getSurface());
            hr.setContentRoot(n);
            hr.createRenderRequest().setWaitForPresent(true).syncAndDraw();
            android.media.Image beeld = lezer.acquireNextImage();
            android.media.Image.Plane p = beeld.getPlanes()[0];
            Bitmap b = Bitmap.createBitmap(p.getRowStride() / p.getPixelStride(), v.getHeight(), Bitmap.Config.ARGB_8888);
            b.copyPixelsFromBuffer(p.getBuffer());
            try (FileOutputStream o = new FileOutputStream("build/schermen/glas.png")) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
            hr.destroy();
        }
    }

    @Test public void schermenLicht() { alleSchermen("licht-"); }

    @Test @Config(qualifiers = "+night") public void schermenDonker() { alleSchermen("donker-"); }

    @Test public void widget() {
        voorbeeld();
        Meter.bijwerken(c);
        android.appwidget.AppWidgetManager m = c.getSystemService(android.appwidget.AppWidgetManager.class);
        int id = shadowOf(m).createWidget(TijdWidget.class, R.layout.widget);
        TijdWidget.werkBij(c);
        View v = shadowOf(m).getViewFor(id);
        assertNotNull(zoek(v, "Instagram"));
        teken(v, "widget");
        assertEquals(View.GONE, v.findViewById(R.id.leeg).getVisibility());
    }
}
