# GNSS Monitor 1.9.21 – Experimental Compact List

- versionCode 57
- Experimental Android Auto ListTemplate místo GridTemplate
- 3 kompaktní řádky: rychlost/MAX, zrychlení/výška, satelity/směr
- diagnostika zdroje AUTO/GPS zachována
- požadavek invalidate kontrolován každých 250 ms; skutečnou frekvenci překreslení řídí Android Auto host
- build chain zachován z 1.9.20
