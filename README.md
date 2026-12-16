# GNSS Monitor 1.9.15 – Google Play Android Auto Manifest Fix – Gradle 9.3.1 Fix

- versionName: 1.9.15
- versionCode: 51
- Target/Compile SDK: 36
- Java 25 compatible Gradle toolchain retained from 1.9.12
- Android Auto Refresh Diagnostics retained
- Device compatibility: location/GPS/network-location/automotive/touchscreen hardware features are explicitly optional (`required=false`) so Google Play should not filter ordinary phones/tablets solely on those capabilities.

# GNSS Monitor 1.9.0

## Změny 1.9.0
- Zeměkoule v měření vzdálenosti nyní používá stejné pozadí podle světlého/tmavého motivu jako hlavní 3D zeměkoule.
- Textura povrchu Země zůstává zachována; mění se pouze barva OpenGL pozadí.


## Změny 1.8.16
- Kompletní vizuální redesign podle nového tmavě modrého GNSS návrhu.
- Tmavé navy pozadí, tyrkysové/cyan akcenty, jemné modré rámečky a kompaktnější technické karty.
- Nový vzhled horního GNSS panelu a spodní navigace.
- Upravené metriky polohy, přesný čas, informační karty a obloha/kompas do stejného vizuálního stylu.
- Funkce, databáze, výpočty, navigace obrazovek a nastavení zůstávají beze změny.
- Tmavý vzhled je výchozí pro novou instalaci; světlý vzhled zůstává dostupný v Nastavení.

## Změny 1.8.11
- 3D zeměkoule: noční polokoule je nově skutečně ztmavená v GPU shaderu s plynulým soumrakovým přechodem; původní čára terminátoru byla odstraněna.
- Poloha Slunce a střed noční strany zůstávají zobrazené jako body.
- Stejné stínování platí i pro zeměkouli v Měření vzdálenosti.
- Obloha / Kompas: doplněna výrazná červená grafická severka, která se otáčí podle kompasu.
- Nastavení / O aplikaci: přidáno tlačítko PayPal Donate pro hosted_button_id JNVXC647V7PP8.


Změny proti 1.8.7:

- čistý seznam jazyků bez rámečků jednotlivých voleb, ve stylu PrestaOrder Mobile
- FIX a jeho kvalita jsou trvale v horní hlavičce na všech kartách
- hlavní 3D zeměkoule: body hlavních měst až při vyšším zoomu, názvy států a měst ještě později
- stejné stupňované popisky na zeměkouli v měření vzdálenosti
- výrazně nižší citlivost otáčení od 20× a dále
- poloha Slunce, anti-solární bod (střed noční strany) a hranice dne/noci na obou zeměkoulích
- Obloha: volitelný kompasový režim podle orientace telefonu
- Poloha: přesný místní čas, UTC a námořní čas odvozený z aktuální zeměpisné délky

Projekt: Android Studio, Kotlin, Jetpack Compose, OpenGL ES 2.0.


## Změny 1.8.9
- Na kartě Poloha zůstávají nahoře čtyři hlavní dlaždice; Přesný čas je až pod nimi.
- Sever v pohledu Obloha je zvýrazněn červeným N.
- Maximální zoom hlavní 3D zeměkoule zvýšen z 30× na 50×.
- Při zoomu nad 20× je otáčení postupně ještě jemnější, zejména 30×–50×.
- Zeměkoule v Měření vzdálenosti umožňuje zoom až 20×.

## 1.8.11
- Main 3D globe zoom increased to 100× with finer high-zoom rotation.
- Added Slovak and Italian language options.
- Added Units & format settings: Metric / Imperial / Nautical and coordinate formats DD / DMS / DDM.
- PayPal Donate section redesigned in PayPal colors with localized support text.


## 1.8.16
- Oprava kompilace Compose v SkyView: MaterialTheme barva se nyní načítá v @Composable kontextu před Canvas draw blokem.


## 1.8.16
- Oprava kompilace: tmavý režim 3D zeměkoule se nyní odvozuje z aktivního MaterialTheme v Composable kontextu.

## Změny 1.8.16
- Opraveno vykreslování textury 3D zeměkoule v tmavém režimu.
- Tmavé pozadí je nyní řešeno pouze barvou OpenGL clear bufferu a kontejneru, nikoli překrytím GLSurfaceView.


## 1.9.0 – Android Auto (experimental)
- Android Auto dashboard: speed, altitude, GNSS FIX, satellites, accuracy and coordinates.
- Existing phone functions and UI are unchanged.
- Grant precise location permission in the phone app before opening the Android Auto screen.
- Uses Android for Cars App Library 1.7.0.
- Prototype uses the POI category for local/DHU testing. GNSS Monitor does not cleanly fit Google's
  current public Android Auto categories; Play distribution requires category/policy review.

## 1.9.2 – Android Auto runtime fix
- Fixed HostValidator constant: ALLOW_ALL_HOSTS_VALIDATOR.
- Added SessionInfo-based session creation for current Car App Library hosts.


### 1.9.2
- Added required `androidx.car.app.minCarApiLevel=1` metadata for Android Auto.
- About screen now reads the installed app version dynamically from PackageManager.


## 1.9.3 – Android Auto / Play internal test preparation
- versionCode 39 / versionName 1.9.3
- Added Android Auto-specific `androidx.car.app:app-projected:1.7.0` dependency.
- Retains minCarApiLevel=1 and the working CarAppService from 1.9.2.
- Phone UI unchanged; About reads version dynamically.
- POI declaration is retained only for experimental/internal testing. GNSS Monitor is primarily a GNSS diagnostic utility and is not yet a genuine POI discovery app.

## 1.9.4 – Target API 36
- versionCode 40
- versionName 1.9.4
- compileSdk 36
- targetSdk 36
- minSdk remains 24
- Android Auto implementation from 1.9.3 retained unchanged
- Prepared to satisfy Google Play requirement for target API level 36


## 1.9.5 – Android Auto Telemetry Dashboard
- versionCode 41
- versionName 1.9.5
- compileSdk / targetSdk remain 36
- Android Auto dashboard redesigned around current speed as the primary metric
- live acceleration estimate from GNSS speed changes (m/s²)
- graphical 5-segment acceleration intensity indicator
- heading with cardinal direction
- altitude + accuracy in one telemetry block
- FIX quality, used/visible satellites and DOP diagnostics
- GNSS signal strength summary (dB-Hz)
- latitude / longitude formatted with N/S/E/W
- phone UI and existing GNSS functionality unchanged

Note: Android Auto does not permit arbitrary custom-drawn dashboards for this app category.
The implementation therefore uses the native Android Auto ListTemplate while following
the visual hierarchy of the approved dashboard concept as closely as the platform allows.


## 1.9.6 – Android Auto Pane / Grid Dashboard
- versionCode 42 / versionName 1.9.6
- Main Android Auto screen uses PaneTemplate.
- Speed is the primary value; also FIX, satellites, accuracy, signal, heading and acceleration.
- DALŠÍ ÚDAJE opens GridTemplate with altitude, accuracy, satellites, heading, PDOP and FIX.
- Phone application unchanged; targetSdk/compileSdk remain 36.


## 1.9.7 – Google Play versionCode fix
- versionCode 43
- versionName 1.9.7
- Android Auto PaneTemplate / GridTemplate dashboard unchanged from 1.9.6
- compileSdk / targetSdk remain 36
- Phone application functionality unchanged


## 1.9.8 – Android Auto Grid Dashboard
- versionCode 44 / versionName 1.9.8
- Main Android Auto screen is now GridTemplate (not PaneTemplate).
- Six visible telemetry tiles: Speed, Acceleration, Altitude, Satellites, Accuracy, Heading.
- Each GridItem now contains a proper CarIcon resource to maximize host compatibility.
- Removed the "DALŠÍ ÚDAJE" navigation path that crashed on the tested head unit.
- Acceleration remains live and filtered from GNSS speed changes.
- Phone application remains unchanged.
- compileSdk / targetSdk remain 36.


## 1.9.9 – Android Auto Telemetry Polish
- versionCode 45 / versionName 1.9.9
- RYCHLOST tile now also shows session MAX speed.
- MAX only rises when a higher GNSS speed is reached.
- Tap the RYCHLOST tile to reset MAX to the current speed (or zero without a speed fix).
- Acceleration indicator simplified to ▲ / ● / ▼ while retaining the numeric m/s² value.
- Direction keeps the compass-arrow icon and adds numeric degrees plus cardinal direction (e.g. 123° SE).
- Existing six-tile GridTemplate layout retained for proven head-unit compatibility.
- targetSdk remains 36.


## 1.9.10 – Live Telemetry Fix
- versionCode 46 / versionName 1.9.10
- Acceleration is calculated in GnssRepository from consecutive GNSS Location samples using elapsedRealtimeNanos.
- Faster acceleration response with light filtering and zero dead-zone.
- MAX speed is persisted in SharedPreferences and survives Android Auto screen/session recreation.
- Speed tile shows current speed and MAX value; tapping the speed tile resets MAX to the current speed.
- Every new GNSS state requests Android Auto template invalidation; actual redraw cadence remains host-controlled.
- Altitude, satellites, accuracy and heading remain in the six-tile GridTemplate.
- Target SDK 36.


## 1.9.11 – Java 25 Compatibility Fix
- versionCode 47 / versionName 1.9.11
- Gradle Wrapper upgraded from 8.9 to 9.3.1 (supports running Gradle on Java 25).
- Android Gradle Plugin upgraded to 9.1.1 for Gradle 9.x / API 36 compatibility.
- Migrated to AGP 9 built-in Kotlin; removed legacy org.jetbrains.kotlin.android plugin.
- Kotlin Compose compiler plugin updated to 2.2.20.
- Application bytecode target remains Java 17 for Android compatibility; Java 25 is used only as the Gradle runtime.
- Live Telemetry Fix functionality from 1.9.10 is retained.


## 1.9.12 – Android Auto Refresh Diagnostics
- versionCode 48 / versionName 1.9.12
- Live GNSS telemetry remains sampled by the repository at 500 ms minimum interval.
- Android Auto refresh requests are paced to at most once per second and only after fresh location telemetry.
- The acceleration tile includes diagnostics: `G` = age of latest GNSS location arrival, `UI` = interval between actual host calls to `onGetTemplate()`.
- Persistent MAX speed and the six-tile GridTemplate dashboard are retained.
- Target/Compile SDK 36; Java 25 compatible Gradle/AGP setup retained from 1.9.11.


## 1.9.15 – Google Play Android Auto Manifest Fix
- versionCode 51 / versionName 1.9.15
- Removed `android.hardware.type.automotive` from the phone/Android Auto manifest because Google Play rejects an app that declares this feature together with `com.google.android.gms.car.application`.
- Kept the Android Auto metadata and all functionality from 1.9.14.
- Gradle wrapper remains 9.3.1.
