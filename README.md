<div align="center">
  <img src="design/sonix-switchline.svg" width="112" height="112" alt="S-UI Node — SONIX Switchline icon">
  <h1>S-UI Node</h1>
  <p><strong>Your panels. One Android workspace.</strong></p>
  <p>A Material 3–based glass interface for managing s-ui through APIv2.</p>
  <p>Android 8.0+ · Kotlin / Jetpack Compose · APIv2 only · GPLv3</p>
  <p>English · <a href="README.fa.md">فارسی</a></p>
  <p><a href="#get-connected">Connect</a> · <a href="docs/VERIFICATION.md">Verification</a> · <a href="https://github.com/Sownix21">SONIX on GitHub</a></p>
</div>

---

S-UI Node is an independent Android management client for
[alireza0/s-ui](https://github.com/alireza0/s-ui), a sing-box management panel.
Manage multiple panels, edit clients and protocol configurations, inspect server status,
and opt into local reminders without using the web-session API.

**This is a management app, not a VPN connection app.** It does not route your phone's
traffic through a VPN. Android 8.0 or later, a reachable s-ui server and its API token are required.

## At a glance

| Area | What the app provides |
| --- | --- |
| Panel workspace | Multiple profiles, switching, groups, favorites, provider memos, local read-only mode and optional encrypted offline summaries |
| Clients | Search, filters, sorting, complete-record editing, calendar/time expiry pickers, bulk tools, renewal previews, subscription links and QR display |
| Configuration | Inbounds, outbounds, endpoints, services, TLS templates, certificate providers, routing, DNS and HTTP-client configuration |
| Conditional editors | Protocol-dependent transport, TLS, multiplexing, listen and nested option controls; structured JSON/Clash subscription settings |
| Operations | Server/core status, traffic views, logs, database backup/restore and supported restart/maintenance operations |
| Optional monitoring | Client expiry/quota, panel-unavailable and unexpected-core-stop alerts, recovery notices, quiet hours and encrypted history |
| Optional VPS tools | Monthly traffic estimates, directional accounting, reset day/time/timezone, start-now or next-cycle tracking and billing renewal reminders |
| Appearance | Light, Dark and true-black AMOLED, accent palettes, optional dynamic colors, glass surfaces, English/Persian interface options |
| Local protection | Android Keystore vault, optional PIN-first app lock (8–32 digits), optional strong biometrics after PIN setup, automatic-lock presets and configurable screenshot/Recents protection |

Available operations depend on the panel/core version, platform and APIv2 support.
A visible editor or successful unit test does not prove every configuration runs on every
server. See [Compatibility](#compatibility-and-limits).

## Get connected

1. In the s-ui web panel, open **Admin** and create an API token.
2. Add a panel profile in S-UI Node.
3. Enter the complete panel URL, including its configured web path, for example:
   `https://panel.example.com:2095/app/`.
4. Paste the API token, leave certificate verification enabled, and test the connection.
5. Save the profile and open it. Allow the initial synchronization to finish before editing.

Use the panel address, **not** its subscription address. Do not append `/apiv2` yourself.
The token is sent in the `Token` HTTP header, never as a query parameter.
Username/password web login and legacy `/api` fallback are not supported.

Addresses without a scheme default to HTTPS. Keep certificate and hostname verification enabled.
HTTP and explicitly insecure TLS are compatibility options, not secure alternatives.
Redirects are intentionally not followed; enter the final correct panel URL directly.

### Reverse proxies and subscription links

For a panel behind nginx or another proxy, use its externally reachable URL and web path.
The proxy must forward APIv2 requests and the `Token` header to the panel.

**Public subscription URI** is the panel's override for the subscription base URL.
For example, if the internal subscription listener is
`http://127.0.0.1:2096/sub/` but nginx exposes it as
`https://sub.example.com/sub/`, use that public address in the setting.
This supplies the public base for generated subscription links/QRs without exposing the
internal port. It does not configure nginx, create DNS records, or change the management URL.
No separate port-stripping feature is needed.

## Compatibility and limits

Version **2.8.0 (14)** supports **s-ui 1.6.12** and **xS-UI 1.3.2** through the token-authenticated APIv2. Add either panel using its management URL and token. The app identifies the fork from its authenticated load response, not its hostname; profiles can mix both panels.

**Reading charts:** Tap a point to inspect the sample time and values. CPU and memory show percentages. Network, disk and live speed charts show rates. Traffic history shows bytes per interval, plus totals for the selected range. Peaks refer to the displayed window.

**Both panels:** Configure trusted reverse proxies, toggle change logging and set retention in days (zero keeps all entries). Clearing history removes the entire log, not just the filtered view. Cloned inbounds start disabled. Assign clients before enabling the copy.

**xS-UI only:** Apply a plan when creating a client, manage registered devices, require device IDs, and set upload/download speeds in Mbps. Device slots, simultaneous IPs and connections are separate limits. Bulk edits change only the selected limits or formats. The sharing page follows the panel’s per-app QR, copy and launch permissions. Renewals and purchases stay on the panel’s storefront.

On xS-UI, client editors expose concurrent IP and connection limits (zero means unlimited) and optional monthly reset days. Client cards show active IPs and recent IP-limit rejections. Open a traffic chart and choose **Live speed** for per-resource rates. Sharing uses the panel-issued subscription URL, even after token migration. You can copy the subscriber dashboard URL, migrate or rotate links, or retire a legacy link. Rotation invalidates old links; copy the new ones after confirming.

Panel settings on xS-UI also offer seven subscriber dashboard themes. After a listener change and restart, reconnect at the new address and confirm the working listener before its three-minute rollback deadline. Telegram bot administration is web-only; the app does not send its API token to the web-session API.

Both panels support TUN route inclusions/exclusions, process routing conditions, AnyTLS default/random/custom padding and gRPC name warnings. The official panel exposes independent NAT only with gVisor; the fork offers UDP mapping/filtering modes instead. The app checks certificate/key paths as a pair. Route-referenced outbound deletion, restore integrity checks, and Clash/NaiveProxy export fixes are enforced by the backend.

| Reference | Scope |
| --- | --- |
| Backend snapshots | Official 1.6.12 and xS-UI 1.3.2, both referencing sing-box 1.14.10; neither is bundled |
| Frontends | Vue forms supplied with each backend snapshot |
| Earlier panels | Existing APIv2 features remain available; 1.6.3-only actions report an error when unsupported |
| Later releases | Require a fresh contract/form review; not automatically certified |

See the [2.8.0 verification report](docs/VERIFICATION.md) and the [upstream APIv2 documentation](https://github.com/alireza0/s-ui/wiki/API-Documentation).

### Protocol families

**New in 2.6.0:** enable or disable individual inbounds without deleting their client
assignments; configure Hysteria2 Gecko obfuscation with conditional packet sizes; edit
Snell client-side dial options and extra addresses; share Happ subscriptions/import QR
codes; and view the linked sing-box version. Client cards and details now show the
panel's **last online** timestamp (local time), or “Not recorded” when unavailable.
This timestamp is the last traffic activity recorded by the panel, not a precise session-start time.

The default subscription URL lets s-ui 1.6.8 detect supported apps from their User-Agent.
Explicit JSON, Clash and Happ formats remain available. Happ imports omit HTTP/HTTPS
proxies and use its SOCKS scheme; the panel performs that conversion. Proxy links,
ECH, Gecko and per-address TLS settings are retained without local link rewriting.
ECH generation asks for a **public outer SNI**, separate from the private server name;
DNS query-name input is disabled while an explicit ECH config is present.

Inbound editors include direct, mixed, SOCKS, HTTP, Shadowsocks, Snell, VMess, Trojan,
Naive, Hysteria, ShadowTLS, TUIC, Hysteria2, VLESS, AnyTLS, TUN, redirect, TProxy and
Cloudflared. Outbound editors cover proxy protocols and core-specific routing/group
choices such as selector and URL test.

Endpoints include **WireGuard, WARP, Tailscale, OpenConnect, OpenVPN client and OpenVPN
server**. New endpoint drafts accept WireGuard, OpenVPN and sing-box endpoint JSON from a file or pasted text. Review one profile at a time: only the first OpenVPN remote is used, scripts are not run, and server-side paths must exist on the panel host. WireGuard public keys are derived locally. OpenVPN TLS server users can export client profiles or show a QR when the profile fits. Protect exported files: they include credentials. Read any certificate or key warnings before use.

Services include DERP, Resolved DNS, Shadowsocks API, Core API, Hysteria Realm and OOM killer. The updated core no longer supports CCM or OCM. Some choices depend on the host OS.

### Wire behavior

**Hysteria2 realm** provides conditional NAT-traversal settings on inbounds/outbounds:
realm server URL, ID/token, STUN servers, IP version and optional port mapping.
IPv6-only disables port mapping. Enabling realm on an outbound clears its direct server
address and port hopping. The inbound client-side tab supports a separate realm token;
the panel generates realm-aware sing-box JSON subscriptions. Clash subscriptions omit
realm nodes because that format cannot represent them. **Hysteria Realm** services include
listener/TLS settings and users with tokens and optional realm limits.

**Subscription node names** can optionally omit the client remark prefix on panels
exposing `subRemarkPrefix`. Changes remain drafts until saved.

**OpenConnect** supports APIv2 client-certificate generation and a local password generator.
A generated certificate must be trusted by your VPN server; generating it does not
provision a VPN account. OpenVPN offers mode-specific cipher/digest selectors and
conditional optional fields. Existing unlisted values are retained until explicitly edited.

**Core debug options** expose pprof listen address, memory limit and GC percent only when
enabled. Keep pprof on loopback: exposing it publicly may leak sensitive runtime data.
These are server configuration options, not an Android debugging mode.

Panel release-check/update operations are **not available through APIv2** in these snapshots.
Use its web interface for panel upgrades; the app does not bypass this with legacy API calls.

**Custom subscription response headers** appear under Panel settings → Subscription
when the panel exposes this setting (1.6.5+). Enter one `Header: value` per line, for example
`announce-url: https://example.com/`. Empty lines and `#`/`//` comments are ignored;
the panel also skips malformed lines. Clear the field and save to remove custom headers.
These are publicly served subscription metadata, **not** authentication headers—never
put API tokens or passwords here. Save, then explicitly restart the panel to apply changes.
Built-in subscription metadata may override a custom header with the same name.
Subscription gzip compression is automatic on the new panel; it has no app switch.

**Custom test URL** on Outbounds and Endpoints reveals an HTTP/HTTPS input when enabled.
Blank or disabled uses the core's default target; malformed nonempty URLs block the test.
The panel, not the phone, probes the target via APIv2. One target is used throughout a
Test all batch. The choice is shared between these two screens for the current panel
session only, is not saved to disk, and changing it clears previous displayed results.
Read-only profiles block probes. No test runs just because a URL was entered.

**Live sessions** shows connections by client, inbound, outbound or endpoint, including
addresses, matched rule, start time and transferred bytes. Open it from the list shortcuts
or Tools; optional five-second refresh runs only while the screen is resumed. Disconnecting
a selected client's sessions requires confirmation, respects read-only mode and does not
disable the client—reconnection is still possible.

The current editors include Snell user-key editing, mDNS, a default shared HTTP client,
TLS cipher-suite and handshake-timeout controls, mutual TLS and record fragmentation.
Dependent fields appear when enabled. Certificate-provider settings replace the obsolete
inline ACME creation controls; existing legacy fields are preserved for explicit migration.

Shared and inline HTTP clients expose full dial controls, including detour, interface/IP
binding, routing marks and DNS resolver selection. DNS source-IP conditions reveal CIDR
or private-address controls when enabled. DNS and routing rules have move-up/down actions;
client sorting offers separate **Traffic used** and **Traffic quota** choices.

On s-ui 1.6.4, resetting all client traffic updates inbound users without restarting the
core. It also re-enables **all** clients, including manually disabled ones, so confirmation
is required. The global reset cron is validated by the panel and schedule changes take
effect without a restart; the first reset occurs at the next scheduled boundary.

- Only actions registered by the backend's APIv2 handler are permitted.
- Full synchronization uses `GET load`, without a phone-clock `lu` cursor.
- Summary lists are not used as complete editable objects: fetch full records first.
- Saves use form-encoded `object`, `action`, JSON `data` and optional `initUsers`.
- Responses use `{ success, msg, obj }`. HTTP 200 alone does not mean success.
- Ordinary edits retain unrelated/unknown protocol fields. Changing a protocol or disabling
  an option can intentionally remove the fields belonging to that choice.
- Panel settings use a reviewed allowlist of 29 writable keys. Internal flags and protected
  settings are never echoed back through the general settings save.
- JSON/YAML subscription extensions retain their string representation.
- Failed refreshes keep the last good snapshot and display the failure.

Web administrator credentials, API-token management and generated core-configuration
downloads are not implemented as pretend APIv2 operations.
Maintenance uses its dedicated action, not a generic settings flag.

**Verification boundary:** automated fixtures validate wire shapes and app logic, not a
running sing-box instance. Physical-device navigation and GET checks do not certify live
POST operations, every protocol combination, or background delivery across all OEMs.
Use a disposable panel for write/restore/runtime acceptance tests before broad deployment.
The current evidence and remaining manual checks are in [VERIFICATION](docs/VERIFICATION.md).

## Save safeguards

Client creation, editing and bulk expiry changes use a calendar followed by a time picker.
Dates use the Gregorian calendar and the phone's timezone; the saved value is Unix time.
Cancel leaves the draft unchanged. Unlimited expiry is an explicit clear action, not the
result of an invalid date. First-use activation and automatic-reset controls remain separate.

Optional save review shows a redacted summary before submission. Full records are read
again to detect intervening changes. Interrupted-save recovery stores encrypted evidence
and checks server state with GET; it does not blindly retry POST.
An unresolved write must be reconciled before further writes.

Local read-only profiles block write operations and active probes. This is an app safeguard,
not a server-side restricted token. Backend saves do not offer an atomic compare-and-swap
guarantee. Details: [Save safety](docs/SAVE-SAFETY.md).

Database backups are the **original SQLite bytes received from the panel**. They are
deliberately not encrypted or repackaged by the app. Treat them as sensitive credentials.
Restore, reset, restart, maintenance and renewal operations can affect real users.
Opening Android's document picker does not discard a backup request. If app lock engages,
authenticate when returning and the selected export continues. Restore requests are not
automatically replayed after activity/process recreation.

## Optional monitoring

Monitoring starts disabled. Enable it explicitly, select panels and alert types, and save.
On Android 13+, allow notification permission. The app posts its own notifications;
it does not request access to other apps' notifications.

Choose the expiry warning window in **days (1–90)** or hours, for example, notify when
a client has at most 3 days remaining. Choose checks every 15/30 minutes or 1, 2, 3, 4,
6, 8, 12 or 24 hours. The separate repeat interval controls reminders about a condition
already reported; 0 means no repeats unless the condition resolves and returns or worsens.

A confirmed in-app client save invalidates an older in-flight monitoring result and clears
that panel's displayed notification while requesting a fresh check. Extending an expiry
within the warning window keeps the previous repeat schedule and defers a new warning
for at least one check interval. Edits made elsewhere are visible after the next successful
GET. A renewed client may still qualify if its new expiry remains within your chosen window.

Checks use Android WorkManager, with a minimum interval of 15 minutes. Doze, battery saver,
device lock, loss of connectivity and OEM autostart restrictions can delay them.
Force-stopping the app prevents work until it is reopened. These are best-effort alerts,
not an exact scheduler or uptime SLA.

VPS traffic tracking supports combined, receive-only, send-only and separate directional
limits. It estimates usage from panel counters; provider accounting and missed observations
may differ. Limits use decimal GB/TB; client quotas use GiB. Configure the monthly reset
day, hour, minute and provider timezone, then choose **Now** or **At the next billing reset**.
Now uses the first successful sample and any already-used traffic you enter. Next cycle
waits for the saved reset date/time and starts from zero at the first successful sample
after it. Traffic between the reset and that sample cannot be reconstructed precisely.
Saving other options does not keep postponing an already scheduled start.

VPS billing reminders store a due date, period, optional price/currency and warning window
locally. Pick the due date from a calendar; its day stays unchanged when choosing a billing
timezone. Billing reset times and quiet-hour boundaries open popup controls. They neither
contact your provider nor make payments. Dates advance only when you explicitly mark a
renewal and save it.

The quota screen previews the next reset date. Changing an existing billing calendar
requires correcting already-used traffic or explicitly starting at the next cycle. Persian/Arabic
digits are accepted in PINs, quota amounts and renewal-date inputs; renewal dates use the
Gregorian calendar. Refreshing monitoring status preserves unsaved option changes.

Read [Monitoring and renewals](docs/MONITORING.md) before relying on these features.

## Security and privacy

Profiles, tokens and sensitive local state use an authenticated AES-256-GCM vault backed
by non-exportable Android Keystore keys. StrongBox is preferred where available; actual
hardware protection depends on the device. Vault files are excluded from Android backup.

App lock is optional. To enable it, first set an **8–32 digit app PIN**, separate from the
phone's screen-lock PIN. You can then enable **strong biometric unlock** by confirming
a supported biometric directly, without entering the app PIN again. The PIN remains the fallback; biometrics
cannot be enabled without it. Removing the PIN also disables biometrics and app lock.
Changing/removing the PIN and changing the app-lock switch require the current PIN.
There is no biometric PIN-reset shortcut: keep your PIN safe.
PIN setup, change, removal and lock confirmations open in a popup instead of below the
settings scroll position. The form scrolls independently of its confirmation buttons.

Existing biometric-only installations require their previous Android authentication,
then PIN setup, before profiles can be opened. An unreadable PIN vault does not fall back
to an unprotected unlock. App lock protects the UI; choose Immediate, 1 minute, 5 minutes,
15 minutes or screen-off locking after leaving.
Screen-off always locks the app, and a fresh process requires authentication when app lock
is enabled. Timed presets intentionally retain the unlocked session during their grace period.
Explicitly enabled background monitoring can still access the vault to perform checks.
Screenshot/Recents protection is optional and updates immediately.

A changed server certificate requires fingerprint review. A legitimate renewal can trigger
this; verify the new fingerprint independently before trusting it. Root, compromised
firmware or an instrumented process is outside the vault's protection guarantees.

**Do not uninstall or clear app data to fix vault errors:** doing so can destroy encryption
keys and saved profiles. Do not share real database backups or device dumps in issues.

See the [security model](docs/SECURITY.md) and [private reporting guidance](SECURITY.md).

## Troubleshooting

| Symptom | Check |
| --- | --- |
| Invalid/expired token | Generate or replace the token in the web panel, then edit the profile. The backend does not distinguish these two rejection causes. |
| Empty lists or failed sync | Verify the panel URL/web path, API token, proxy header forwarding and displayed error; don't save an empty replacement configuration. |
| Certificate warning | Check the server certificate and fingerprint through a trusted channel; do not disable verification merely to dismiss a warning. |
| Subscription links contain an internal port | Configure Public subscription URI to the externally reachable subscription base. |
| Notifications are late/missing | Global monitoring, selected panels, permission, quiet hours, device unlock and OEM battery/autostart settings all matter. |
| Vault cannot open | Do not clear data/uninstall. Preserve the installation and investigate the key/storage error. |
| Setting not reflected on the panel | A toggle changes the draft. Review and save with the tick, check the response, then refresh. |
| Backup reports `backing up stats: too many SQL variables` | The panel could not copy its stats table. Explicitly selecting Exclude traffic graphs can allow a backup without that history; it does not delete panel data. A full-history backup requires resolving the server-side error. |

## License and credits

Copyright (C) 2026 **SONIX**. Original project code is licensed under
**GNU GPL version 3 only** (`GPL-3.0-only`). See [LICENSE](LICENSE) and [NOTICE](NOTICE).
Preserve applicable copyright/license notices, identify distributed modifications and
provide corresponding source when distributing binaries as required by GPLv3.
The software is provided without warranty.

Thanks to [alireza0 and s-ui contributors](https://github.com/alireza0/s-ui) and the
[s-ui frontend contributors](https://github.com/alireza0/s-ui-frontend).
Third-party code, libraries and assets retain their own licenses and notices.
This independent client is not endorsed by the upstream project or GitHub.

<div align="center">
  <strong>Developed by <a href="https://github.com/Sownix21">SONIX</a></strong>
</div>
