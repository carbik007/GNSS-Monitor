# 1.9.28 (64) – GitHub & Security Update
- Updated Compose BOM, Activity, Lifecycle and Core KTX to conservative newer versions; not a verified CVE remediation.
- osmdroid 6.1.20 retained (archived upstream; migration needs map regression tests). Car App 1.7.0 retained for Android Auto compatibility.
- HostValidator uses AndroidX sample allowlist and privileged host permission rather than allowing every host. Test on real Android Auto.
- GitHub latest-release check on phone launch for non-Play installs; manual check in About. Play installs open Play Store on manual check; no automatic Play in-app update implemented.
- Weekly Dependabot configuration and tagged release workflow with existing signing secrets. No secrets included.
- No Android compilation or resolved dependency/CVE audit performed locally. Enable Dependabot alerts and dependency graph on GitHub and inspect resolved dependency report after CI.
- Publish only after checking source/assets redistribution rights, successful CI and real-device tests. Existing Google Play app signing certificate may differ from upload key.
