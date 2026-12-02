# Roadmap

Current release: **v0.2.0** (22 November 2026), shared with testers. What works and what was verified: [IMPLEMENTATION_STATUS.md](IMPLEMENTATION_STATUS.md).

| Phase | Goal | Status and main work |
|---|---|---|
| 1. Foundation | Buildable, structured project with the Afterglow UI | **Done.** Modules, design system, navigation shell, error/logging foundations, schema migrations, tests |
| 2. Accounts and profiles | Real users | **Done.** Sign-up/sign-in/sign-out, real and editable profiles, profile photos (Storage), people search, other people's profiles, follow requests. Hosted project has the migrations. Still to do: password reset, email confirmation with a real sender, onboarding, account deletion |
| 3. Music | Real catalogue and playback | **Done for previews.** iTunes India search, 30-second previews, Player and mini player, charts, artist pages, likes, saves, playlists, background playback (Media3). v0.2.0 added "More like this" and mood mixes. Open: full-length songs need a licensed catalogue provider |
| 4. Chat | Real-time messaging | **Done.** 1:1 and group chats over Realtime, read receipts, retry on failed send, song sharing, block and report. Still to do: offline outbox, older-message paging, editing groups after creation |
| 5. Engagement | Retention features | **Next.** Push notifications (FCM + Edge Function), friends activity ("listening now", opt-in), feed/recommendations, settings, light theme |
| 6. Hardening and launch | Play Store readiness | **Partly started.** Done: local release signing, R8 release builds. To do: permanent application id, Play App Signing, crash reporting vendor, analytics and privacy policy, account deletion, baseline profiles, TalkBack review, moderation tools, load testing, store listing |

Open product decisions: catalogue provider and licensing, final app/package id (`applicationId` is permanent after release),
whether previews should auto-advance through a list, whether follow lists are visible to approved followers only, and privacy
defaults for listening activity.
