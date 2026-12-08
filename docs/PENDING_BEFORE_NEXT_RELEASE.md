# Pending work — before / with / after next release

**Last updated:** 2026-12-08  
**Live Play:** `v1.0.14` / versionCode **16** — live on Google Play (2026-10-30)  
**Next cut in tree:** `versionCode = 17`, `versionName = "1.0.15"` (whiteboard zoom + notes analytics)  
**Do NOT resubmit versionCode 13** (v1.0.11 Broken-Functionality rejection; appeal filed).  
**Ship tip target:** `gamified/main` after #5 / #3 / #4 + vc17 bump.  
**Checklist:** `docs/RELEASE_CHECKLIST_v1.0.15.md`  
**Store notes:** `docs/store-listing/release-notes-1.0.15.txt`

---

## Priority legend

| Tag | Meaning |
|-----|---------|
| **P0** | Blocks next Play upload |
| **P1** | Land soon after live (Ads, Pages) |
| **P2** | Follow-ups; not APK blockers |
| **P3** | Backlog / content |

---

## 1. In 1.0.15 (this cut)

| Item | Notes |
|------|--------|
| Whiteboard pinch-zoom / pan | Scroll passes through at zoom = 1 |
| SVG reveal memoization | Visible-part set; Show all |
| Notes analytics | `pdf_note_analytics` absolute counters; rules tracked |
| Rules/docs sync | PR #5 — PdfNotes + pdf_note_analytics in repo |

---

## 2. P0 — finish before Production promote

| Item | Status |
|------|--------|
| `bundleRelease` AAB (R8) | Done — `app/release/app-release-1.0.15-vc17.aab` (~24.8 MB) |
| Release/R8 device smoke (WB zoom + Notes) | Pending |
| Play upload + Pre-launch | Pending |
| Promote as **17 / 1.0.15** | Pending |

---

## 3. Post-live (P1)

| Item | Status |
|------|--------|
| Watch Play Vitals / Crashlytics on 17 | After promote |
| GA4: mark `sign_up` as Key event | Confirm if not done |
| Ads: import `sign_up`; **hold** bid switch until daily signup volume supports it | Pending |
| Pages `guide-coach.js` / coach coverage / KN sim URL dry-run | Re-check when touching coach content |

---

## 4. Next feature work (P2)

| Item | Notes |
|------|--------|
| `feature/notif-reprompt` | Rebase onto current `main`; device QA Android 13+ |
| Close stale PR #1 `notification_changes` | Superseded; has release binaries — do not merge |
| Close / archive PR #2 whiteboard | Feature already on main |
| Notes `seen` on first open after download | Optional polish |
| Math coach authoring | EN/KN silent chapters — content backlog |

---

## 5. Doc map

| Doc | Role |
|-----|------|
| **This file** | What’s left |
| `docs/RELEASE_CHECKLIST_v1.0.15.md` | 1.0.15 ship gates |
| `docs/store-listing/release-notes-1.0.15.txt` | Play “What’s new” EN + KN |
| `docs/RELEASE_CHECKLIST_v1.0.14.md` | Historical 1.0.14 |
| `docs/NOTIFICATIONS.md` | Notification QA |
| `docs/AUDIT_chat_auth_jwt_vc14.md` | Chat auth / JWT |

---

*After 1.0.15 is live, bump this header to match Production and open the next checklist.*
