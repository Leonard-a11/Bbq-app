# Schermtijd

Android-app (Android 9 en hoger) om schermtijd per app te beperken. Staat los van de BBQ-app in deze repo.

- **Limiet per app per dag**, apart voor ma t/m vr en za/zo. 0 minuten = hele dag dicht.
- **Bloktijden**: gekozen apps dicht op vaste uren en dagen, ook over middernacht.
- **Categorieën**: zelf apps bij elkaar zetten (bijv. Socials) en die in één keer uitzetten, of een time-out geven.
- **Time-out** voor een tijd naar keuze: voor één app, een categorie of alle apps (behalve bellen en instellingen).
- **Tijd over** per app: in de app, in de vaste melding en in een widget voor het startscherm.
- Seintje bij 5 minuten over. Is de tijd op, dan sluit de app met uitleg. Extra tijd: 3× per dag
  5 minuten per app (`EXTRA_MIN` en `EXTRA_KEER` in `Regels.java`).
- Gebruik per dag over de afgelopen 7 dagen.

De app heeft geen internettoegang; alles blijft op de telefoon.

## Installeren

1. Open `Schermtijd.apk` op je telefoon en sta "onbekende apps installeren" toe.
2. Open de app en loop de 4 stappen langs (gebruikstoegang, over andere apps tonen, meldingen, accu).
3. Is een schakelaar grijs ("Beperkte instelling")? App-info → ⋮ → **Beperkte instellingen toestaan**.

## Grenzen

- Wie Schermtijd verwijdert of de toestemmingen intrekt, is van de limieten af. Er is geen pincode.
- Video in een zwevend venster (picture-in-picture) telt niet mee.
- Sommige merken (o.a. Samsung, Xiaomi) stoppen achtergrondapps toch; zet Schermtijd dan bij
  de accu-instellingen op "Onbeperkt".

## Techniek

Java zonder extra bibliotheken, in `app/src/main/java/app/schermtijd/`:
`Meter`/`Teller` (gebruik tellen uit Androids gebruiksgegevens), `Regels`/`Blok`/`Groep` (limieten, bloktijden, categorieën,
opslag), `WaakService` (kijkt alleen met scherm aan: elke seconde als er een app dicht is, anders elke 10 s tot 1 min), `BlokScherm`, `TijdWidget`,
`HoofdActivity`/`AppActivity`/`BlokActivity`/`GroepActivity` (schermen), `Ui` (bouwstenen).

Bouwen: `./gradlew testReleaseUnitTest assembleRelease` (Android SDK nodig). De tests zetten
schermafbeeldingen in `app/build/schermen/`. Elke wijziging op `main` bouwt een apk bij Releases
(`.github/workflows/schermtijd.yml`). `app/schermtijd.keystore` is de vaste handtekening, nodig om
updates over de oude versie heen te installeren.
