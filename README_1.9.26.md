# GNSS Monitor 1.9.26 – MapTemplate Layout Experiment

versionCode 62, versionName 1.9.26.

Experimental Android Auto layout: switches from MapWithContentTemplate (API 7) to legacy MapTemplate (API 5) with a minimal ItemList. This template is deprecated as of Car App Library 1.7; it is used ONLY to test whether the host changes the left overlay width. It still requires a header and pane/list, so full-screen Surface is NOT guaranteed.

Keeps 200 ms Canvas Surface refresh, live telemetry, GPS/car fallback and both MAX reset paths. Fallback ListTemplate for hosts below API 5.

Important: Experimental POI use of a map Surface for a dashboard may not satisfy Google Play car app quality rules. Internal test only. Build in Android Studio and check on a real head unit.
