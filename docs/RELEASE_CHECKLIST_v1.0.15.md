# Release checklist — v1.0.15 (versionCode 17)

**Status: preparing Play upload** (2026-12-08).

Ship gates after live `1.0.14` / vc16. Status: ☑ done · ◻ open.

**Tip to ship:** `gamified/main` after PR merges **#5** (Firestore rules + docs), **#3** (whiteboard zoom + SVG reveal), **#4** (notes analytics).  
**Do not** resubmit versionCode **13**.

---

## 1. Blockers — must be in the build

- ☑ **Version bumped** — `versionCode = 17`, `versionName = "1.0.15"`.
- ☑ **Whiteboard zoom + pan** — pinch/button zoom; single-finger page scroll at zoom = 1.
- ☑ **SVG timed reveal memoized** on visible-part set + Show all.
- ☑ **Notes analytics** — Room absolute counters → `pdf_note_analytics/{appName}_{studentId}`; owner-scoped rules deployed + tracked in repo.
- ☑ **Merges on main** — #5 → #3 → #4 (2026-12-08).
- ☑ **Commit ship set** — `6b4594b` on `gamified/main` (vc17 + release docs).
- ☑ **Build release AAB** — 2026-12-08 (~24.8 MB). Path: `app/release/app-release-1.0.15-vc17.aab` (also worktree `app/build/outputs/bundle/release/app-release.aab`). Crashlytics mapping upload skipped (DNS); mapping generated locally.
- ◻ **Install release APK/AAB-derived build on device** — R8 smoke (zoom, reveal, Notes open/download).
- ◻ **Production as 17 / 1.0.15** — Play Console.

## 2. Device QA (release build)

- ☑ Debug sideload: whiteboard zoom/scroll OK (CPH2661).
- ☑ Debug sideload: notes analytics sync (mail2anuragmn — math_5 clicked + downloaded).
- ◻ **Release/R8** repeat of whiteboard + Notes smoke.
- ◻ Kannada locale spot-check (class pick / Notes KN if available).

## 3. Play Console

- ◻ Upload AAB to Closed testing (or Internal).
- ◻ Pre-launch report clean enough to promote.
- ◻ **Promote to Production as 17 / 1.0.15**.
- ◻ Release notes from `docs/store-listing/release-notes-1.0.15.txt` (EN + KN).

## 4. Deploy re-checks

- ☑ `pdf_note_analytics` rules already live; repo `firestore.rules` synced (PR #5).
- ⚠ Pages coach / KN sim URLs — unchanged this cut; re-check only if touching coach content.

## 5. Ads / Analytics (carry-over)

- ◻ GA4: confirm `sign_up` Key event.
- ◻ Ads: import `sign_up`; **hold** bid switch until volume supports it.
- ☑ Convention: GA4 primary funnels; Notes absolute counters in Firestore are documented exception (`CLAUDE.md`).

## 6. Explicitly not in this cut

- `feature/notif-reprompt` (still rebase + QA).
- Stale PR #1 / #2 cleanup.
- Math coach authoring backlog.
- `seen` undercount on first download-then-open (known minor; non-blocking).

---

*When live, mark Production checkbox and update `PENDING_BEFORE_NEXT_RELEASE.md`.*
