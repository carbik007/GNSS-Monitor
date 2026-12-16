# GNSS Monitor 1.9.27 — Android Auto Width Diagnostic

Testovací vydání: versionCode 63. Základ 1.9.26.

- MapTemplate + Surface se aktualizuje po 200 ms (beze změny).
- Vpravo dole je malý údaj `MAP šířka×výška / Surface šířka×výška`.
- Nové tlačítko **TEST ŠÍŘKY** přepne do standardního ListTemplate. Vyfoť obě obrazovky; porovnáme, jak host přiděluje plochu šablonám.
- V seznamu tlačítko **ZPĚT NA SURFACE** vrátí původní zobrazení.
- RESET MAX zůstává v Surface i v mapové akční liště.

Tato verze neslibuje fullscreen. Zjišťuje skutečné rozměry hostem přidělené Surface a porovnává ji se standardním ListTemplate. Neobchází pravidla Android Auto.

Projekt nemá plný Gradle wrapper (`gradlew.bat`), ale lze jej otevřít v Android Studiu. Sestavení Androidu nebylo v tomto prostředí provedeno.
