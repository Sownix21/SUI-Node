# Release verification — 2.8.0 (14)

The supplied backends identify themselves as **s-ui 1.6.12** and **xS-UI 1.3.2**.
Both reference sing-box 1.14.10. The source checks include the two xS-UI GET
routes handled before the main action switch.

| Registry | s-ui | xS-UI |
| --- | ---: | ---: |
| APIv2 GET | 19 | 22 |
| APIv2 POST | 11 | 13 |
| Writable settings | 32 | 33 |

Both bundled frontends matched the app's inbound (19), outbound (19), DNS (13),
service (6) and endpoint (6) types and the OpenVPN cipher and digest lists.

**187 JVM tests passed across 25 suites**, with no errors, failures or skips.
Local HTTP fixtures cover the fork-only plan and device routes, numeric JSON for
device removal, change-log clearing and string-valued settings. Regression tests
also cover disabled clones and address overrides, plan timing, profile import,
static-key mode and excluding the server private key from client exports.
The Persian README rendered with nine RTL headings, three tables and LTR addresses.

Debug and release lint each reported zero errors and nine warnings (eight library
update advisories and one Kotlin extension suggestion). No lint checks were disabled.

This is not live-panel acceptance. Before distribution, use disposable profiles
to test writing changes on both panels, device removal, subscription policy,
OpenVPN interoperability and chart interaction on a signed Android build.
No live panel was modified or signed package produced for this verification.

## Historical verification — 2.7.0 (13)

Source snapshots checked December 2, 2026: official **s-ui 1.6.9** and
**xS-UI 1.0.5** (versions from each backend's `config/version`).

| Source registry | Official | xS-UI |
| --- | ---: | ---: |
| APIv2 GET actions | 19 | 20 |
| APIv2 POST actions | 10 | 11 |
| Writable settings | 29 | 30 |

Both supplied frontends matched the app's protocol registries (19 inbound,
19 outbound, 13 DNS, 8 service and 6 endpoint types) and OpenVPN option lists.
The Kotlin fixture tests exercise fork detection on an empty panel, isolation of
fork-only actions and settings, private subscription lookups and rotation recovery,
and default versus generated AnyTLS padding. Registry counts do not establish that
every server-side protocol combination works on a device.

Android checks: **179 JVM tests in 24 suites**, zero failures, errors or skips.
Debug and release lint reported **0 errors** and **9 dependency-update advisories**
per variant. The release compilation, resource processing and R8 shrinking checks
do not package or sign the application.

The Persian README rendered right-to-left, with all nine section headings in the
correct direction and three tables present. No APK or app bundle was generated or
signed for these checks. Neither live panel was modified. Installing the signed app
and exercising both variants on disposable profiles remains a separate release check.

## Historical verification — 2.6.0 (11)

Results reviewed November 19, 2026. Targets **s-ui 1.6.8 / sing-box 1.14.4**,
frontend `461ec847b354d9c98ba80f2c74adc83eee3abade`.
See [compatibility](PANEL-1.6.8.md) and [release notes](CHANGES-2.6.0.md).

- **175 JVM tests passed** in 24 suites; no failures, errors or skipped tests.
  New coverage includes boolean inbound enable/disable with full-record saves,
  Gecko cleanup, atomic ECH PEM replacement and public-name API requests,
  Happ URLs, opaque proxy/ECH links, Snell addresses, WireGuard zero listen port,
  client last-online timestamps, multiple inbound IDs and retained core version.
- Lint passed with **0 errors / 9 warnings per variant**. All warnings are
  dependency-update advisories: Kotlin Compose plugin, Lifecycle (two artifacts),
  Activity Compose, Compose BOM, Coroutines (two artifacts), OkHttp and ZXing.
  No suppression or baseline was added. Offline lint is not a vulnerability audit.
- Final verification completed successfully with these Gradle tasks:
  `testDebugUnitTest lintDebug lintRelease compileReleaseKotlin
  compileReleaseJavaWithJavac processReleaseResources minifyReleaseWithR8`.
  This checks compilation, resources and release code optimization without packaging.
  Final run: **BUILD SUCCESSFUL**, 66 tasks (18 executed, 48 up-to-date).
  Completion was confirmed from the Gradle daemon log after the chat interruption.
- **No APK/AAB was generated or signed.** Older local build artifacts were left untouched;
  their signatures, alignment and packaging results do not certify this update.
- Source registry parity passed: **19 GET / 10 POST / 29 writable settings**,
  **19 inbound / 19 outbound / 13 DNS / 8 service / 6 endpoint types**.
  OpenVPN CBC, static/TLS cipher additions and digest choices match the supplied frontend.
- Documentation links, patch formatting and Persian README RTL checks passed
  (nine RTL headings, three tables, LTR address blocks). Hosted GitHub Actions
  was not run; its workflow was not changed in this update.

Automated HTTP tests use local fixtures. No live panel or device was accessed or changed.
Live inbound toggles, actual Happ/Clash/sing-box subscription output, Gecko connections,
ECH handshakes, signed-device UI and OEM background behavior still require controlled
acceptance tests. Local HTTP fixtures verify Android requests/parsing, not a running backend.
Panel updates/checks are web-session-only in this backend and are not exposed as fake
APIv2 actions. Signing, final package verification and publishing remain owner-controlled.
