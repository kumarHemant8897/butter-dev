# Implementation status

Last updated 31 December 2026. The current release is **v0.3.4** (versionCode 7). Phases 1–4 are done; push notifications are not built yet.
The table below is from v0.2.0; each later version has its own section.
Phases 1–3 were first tested against a local Supabase stack (see "Testing on two phones"). Phase 4 and the v0.1.0 build were then verified on a phone
against the hosted `butter-dev` project over HTTPS (see "Hosted backend and shareable build").
Only things that were actually done and checked are marked as done.

## Verified

| Check | Result |
|---|---|
| `assembleDevDebug` | Builds, no compiler warnings |
| `assembleProdRelease` (R8 shrinking on, release-signed) | Built for v0.1.0 (15 Nov) and v0.2.0 (21 Nov); v0.1.0 smoke-tested on the phone against the hosted project |
| JVM unit tests (`testDevDebugUnitTest testDebugUnitTest :core:domain:test`) | 187 tests, 0 failures (v0.2.0) |
| Database rules (`rls_smoke_test.sql`, `social_rules_test.sql`, `playlists_test.sql`, `safety_groups_test.sql`, `mixes_test.sql`, each in a rolled-back transaction) | All pass: mixes are read-only for users, follow only by request, library visible only to approved followers, chat only between connected people, strangers see nothing, blocks cut follows and stop requests and direct messages, reports are write-only, groups only add connected people, avatar uploads only into your own folder |
| Social flow on the phone, over Wi-Fi only (no USB tunnel) | New user's Chats shows "Find your people"; people search finds Riya; her profile shows counts and a locked music card; Follow becomes "Requested" and creates a request row; after she accepts, her liked songs and a Message button appear; a sent message is stored and her reply appears in the open chat without refreshing; the heart and save buttons on the Player store the song |
| Song search on the phone | Typing "kesariya" in Discover returns real Bollywood results from the iTunes India store, with album art |
| Preview playback on the phone | Tapping play starts the 30-second preview; Android reports the app playing music; the Player shows real art, title, artists and a moving progress bar; the mini player appears on other tabs |
| Compose UI tests on a physical device (moto g34 5G, Android 15) | 5 tests, 0 failures (bottom bar, profile screen) |
| Local Supabase (`supabase start`) | At end of Phase 1: 6 migrations applied (all 12 now exist); `rls_smoke_test.sql` passed; security advisor shows only 3 intentional warnings |
| Sign-in on the phone against the local stack | Works: correct password signs in, wrong password shows "That email and password don't match", sign-out returns to the sign-in screen |
| Profile on the phone | Real profile loads; Edit profile saves name/username/bio to the database; a taken username shows "That username is taken"; the profile refreshes after saving |
| Home greeting | Uses the signed-in user's real first name |
| Secret scan (end of Phase 1) | No keys or tokens in source; `local.properties` is git-ignored. **Not re-run after Phase 2** |

## Full songs from Audius (test version, not released)

- Discover has a "Full songs" section with six hand-picked songs that play from start to end and continue to the next one. Apple's previews still stop after each song.
- `AudiusSongDataSource` lists and plays only the ids in `TRACK_IDS`: anyone can upload to Audius, including songs they do not own. The picks are originals on verified accounts, but **ownership is not proven**; confirm it before a public release.
- Full songs can only be played for now: like, playlists, sharing and song of the day are hidden for them, because other people's apps could not play them.
- The Player shows the artist, a rights and licence notice, and links to Audius and the Open Music License.
- `FULL_SONGS_ENABLED` in `local.properties` switches it. Default: on in dev builds, off in prod builds. Needs `PREVIEWS_ENABLED`.
- Covers sit on many independent Audius servers and some are down, so the app uses the first one that answers.
- Checked on 31 December 2026: 273 unit tests pass. On a phone (motorola edge 60 fusion, Android 17, hosted server): the section and all six covers show, a song plays past 30 seconds to its end, tapping and dragging the bar seek, the next song starts by itself, and music keeps playing with the screen off. **Not confirmed:** the next song starting while the screen stays off.
- To test against the hosted server, build `assembleProdDebug` with the environment variable `FULL_SONGS_ENABLED=true`. The dev build needs the local Supabase server running.
- Before a public release: read Audius's API Terms, add social features and a way to block a song without an app update, and update the store text and privacy policy.

## Implemented

- Phase 1 foundation: Gradle multi-module project, Afterglow design system (colours, Inter font, Lucide icons, components), navigation shell, logging with redaction, `AppResult`/`AppError`, Room cache, DataStore, build-time secrets (build rejects service_role keys).
- **Sign-in / sign-up screen** (`feature:auth`) with field validation (email, password of at least 8 characters, username rules, display name), backend error messages, and a gate in the app shell: restoring session -> sign-in -> main app. Without backend credentials the main app runs on sample data.
- **Real profile** (`feature:profile`): own profile, Edit profile (only changed fields are sent), sign-out.
- **Real "People to follow"** in Discover with optimistic follow/unfollow that rolls back on failure.
- `data:auth` and `data:user` implementations (Supabase), `UserRepository` with get/update/search/suggested/follow/unfollow.
- Database: 12 migrations (Phase 1's six: foundation, profiles+follows, catalogue, playlists+likes, chat, hardening; then 7–12 described below), seed, config, five SQL rule tests.

## Phase 3: music

- Catalogue: iTunes Search API, India storefront (`ItunesMusicRemoteDataSource`). Response URLs are accepted only when HTTPS on Apple hosts; song ids are validated before lookups.
- Playback: one app-wide `PlaybackController` (interface in `core:domain`, ExoPlayer in the new `core:playback` module) with queue, shuffle and repeat rules in a unit-tested `PlaybackQueue`.
- Discover search with a 450 ms typing delay, loading/empty/error states, play/pause per row, and an "Open in Apple Music" link plus the iTunes credit (required by Apple's terms).
- Player tab and mini player use the real playback state; the sample now-playing data was removed.
- Home is fully real: "Trending in India" is Apple Music's India top-songs chart (25 songs, cached 30 min, shared with Discover's top songs), with a fallback to Apple's older iTunes chart feed when the main feed fails or hangs (8 s limit). "Back in your orbit" lists songs played this session (not saved across restarts). The Home search box opens Discover. Verified on the phone: chart loads, tapping a row plays it, the row turns into a pause button, and the mini player and history row appear.
- Discover music sections are real: "Voices you'll fall for" is a swipeable row of the India chart's lead artists (up to 12, names and genres from an iTunes lookup, image = album art of their chart song because the catalogue has no artist photos). "Stay a little longer" is Apple's live Bollywood chart (genre 1263), labelled "Listeners' choice". It reflects what Apple Music listeners in India play, not Butter users: a real Butter community playlist needs play/like tracking in the backend.
- New `feature:music` module with one shared song-list screen (`SongListRoute`, top level in the NavHost): the full chart ("See all" on Home's "Trending in India" and Discover's "The night's on repeat"), the Bollywood chart, and artist pages (up to 50 songs, most popular first). Each has Play all, Shuffle, per-row play/pause, Apple Music links and the iTunes credit. The bottom bar keeps the tab it was opened from highlighted. Verified on the phone: artists row, Bollywood card, artist page (Karan Aujla, A. R. Rahman) with artwork, Play all plays audio.
- Mini player has previous / next and a draggable seek bar; the content no longer slides under the status bar.
- Concurrent chart requests (Home, Discover, artists) share one download; the main chart feed gets 4 s before the fallback feed is tried.
- Home's sample social sections (friends listening, shared with you, sample mix) were removed; they return with chat and activity in Phase 4.
- Preview audio is streamed only: preview URLs are never written to the local cache. (Playback now continues in the background; see below.)

## Social (follow requests, profiles, library, chat)

- Migration 7 (`20261111000007_follow_requests_library_chat_rules.sql`):
  - every account approves its followers. Follow inserts into `follow_requests`; only the target can turn it into a follow (`accept_follow_request`). Clients can no longer insert into `follows`.
  - `library_songs` holds liked and saved songs (display data only; preview audio is never stored). Readable by the owner and approved followers only.
  - `create_direct_conversation` refuses unless one person follows the other. `my_conversations()` returns the chat list with the other person, last message and unread count in one call.
- Other people's profiles (`UserProfileRoute`): name, photo, bio and counts for everyone; Follow / Follow back / Requested / Following; liked and saved songs once approved; Message once either follows the other. A waiting request is re-checked every few seconds.
- Follow requests screen (from your Profile): accept or decline.
- Find your people (`PeopleSearchRoute`): search by name or username, newest members as suggestions. Opened from the Chats empty state, the Chats compose button, Discover's "See all" and Profile.
- Your own Profile shows your real liked and saved songs and how many requests are waiting.
- Player: heart (like) and + (save) write to your library.
- Chats: real conversations only. A new user sees "Find your people". The list refreshes every 8 s while open.
- Conversation: history, live messages through Supabase Realtime plus a 5 s refresh as a safety net, optimistic send with "Not sent. Tap to try again", "Seen" on your latest read message, read cursor updated on open.

## Playlists and background playback (end of Phase 3)

- Migration 8 (`20261112000008_playlists_v2.sql`): `playlist_songs` now stores catalogue songs (like `library_songs`), with song count and cover kept by a trigger, at most 100 playlists per user and 500 songs per playlist. A playlist is visible to its owner, and to approved followers when "Followers can see it" is on. `playlists_test.sql` checks this.
- Player: playlist button opens "Add to playlist" (your playlists plus "New playlist", which creates it with the playing song in it).
- Profile: "Playlists" section with "New"; other people's public playlists show to approved followers. A playlist opens on the shared song-list screen; the owner can remove songs and delete the playlist (both ask first).
- Background playback: `PlaybackService` (Media3 `MediaSessionService`) keeps music playing after leaving the app, with the media notification, lock-screen and Quick Settings controls; next/previous there use the app's queue. Verified on the phone: audio still playing 75 s after pressing Home, service in the foreground, Next and Pause in Quick Settings work, the queue advances in the background.
- Verified on the phone: creating "Road trip" from the Player stored it with the playing song. **Not yet checked on the phone:** the Playlists section on the profile, opening a playlist, removing a song, deleting a playlist (all covered by unit tests).

## Phase 4: sharing, safety, photos, groups

- Song sharing (migration 9, `20261113000009_song_messages.sql`): `message_songs` replaces the unused `message_shares`; `send_song_message` sends a song with an optional comment in one step and is safe to retry. The Player's Share button opens a sheet of your chats. A shared song plays from the chat. Verified on the phone.
- Followers / following lists (`FollowListRoute`): tap the counts on any profile. Visible to anyone signed in, like the counts. Verified on the phone (your own "following" list).
- Block and report (migration 10, `20261115000010_blocks_reports_avatars_groups.sql`), from the ⋯ menu on a profile:
  - Block asks first, removes follows and requests both ways, and stops follow requests and direct messages. Only the blocker can see the block. Blocked people are hidden from search and suggestions. Groups are not affected.
  - Report has five reasons and optional details (up to 1000 characters). Users can only add reports; moderators read them with the service role.
  - Verified on the phone: a report is stored, Block removes the follow and shows "You blocked …" with Unblock, Unblock brings back the Follow button.
- Profile photos: Edit profile → Change photo opens the system photo picker. The photo is shrunk to 512 px JPEG and uploaded straight away to the public `avatars` bucket (2 MB limit, JPEG/PNG/WebP, each user writes only to their own folder). Every upload gets a new file name, so the upload does not overwrite. Verified on the phone: the photo shows on the profile and in the group member list.
- Group chats: Chats compose → New group, name it and pick people you're connected to (1–49 others; anyone else is skipped by the server). Other people's messages show their first name above the bubble; the chat list shows "Riya: …" for groups. Tapping the header opens the member list with Leave group. Verified on the phone: create with two people, send, a reply arrives live with the name above it, Leave removes it from your list.

## Hosted backend and shareable build

- Hosted project `butter-dev` (`pzrsrbasiyxqcvqvyrgi`, region Sydney) has all 11 migrations (`supabase db push --remote`). Auth: minimum password length 8, email confirmation off (testers can sign up without an email step). API row limit 200, storage file limit 10 MB.
- Migration 11 (`20261115000011_private_block_check.sql`): `is_blocked_between` only answers when the caller is one of the two people, so nobody can probe whether two others blocked each other. `safety_groups_test.sql` checks this.
- Security advisor: 7 warnings, all "signed-in users can execute SECURITY DEFINER function". They are intentional (follow accept, chat creation, block and membership checks used by row rules); each function checks `auth.uid()` itself.
- Release build: `assembleProdRelease` (R8 on), signed with `~/.butter/butter-release.jks`. The keystore path and passwords are in `local.properties` (git-ignored). **Back up the keystore and its password**: updates to installed copies must be signed with the same key.
- Shareable file: `dist/Butter-0.1.0.apk` (4.2 MB, git-ignored). Verified on the phone against the hosted server over HTTPS: sign-up from the app, Home charts with album art, people search, follow request accepted by a second account, chat both ways, profile photo upload to hosted Storage.
- Accounts on the hosted server start empty; local test accounts were not copied. Test accounts there: `testing.user` and `riya.sings` (credentials kept out of the repository).

## v0.2.0: More like this and mood mixes (22 November 2026)

- Player: "More like this" under the controls. It mixes the India chart for the playing song's genre with more songs by the same artist, follows the song as it changes, loads only while the Player is open, and keeps the old list on screen while the next one loads.
- Home: "Made for every mood" row below "A little more your speed": Road trip, Late night, Gym, Chill, Party, Romance, Heartbreak. Each opens a 30-song list on the shared song-list screen: hand-picked songs first, then songs from matching genre charts.
- Migration 12 (`20261117000012_mixes.sql`): read-only `mixes` and `mix_songs` tables seeded with 97 hand-picked songs. They can be edited in the Supabase dashboard without an app update. `mixes_test.sql` checks that users can read but not change them.
- Songs now carry their catalogue genre; devotional tracks, instrumentals and ringtones are kept out of mixes and "More like this".
- `social_rules_test.sql`: the song-sharing check no longer depends on a random tie-break.
- Shareable file: `dist/Butter-0.2.0.apk` (4.4 MB, git-ignored), release-signed with the same key as v0.1.0, so it installs as an update.
- **Not recorded:** whether migration 12 was pushed to the hosted project, and an on-phone check of the v0.2.0 build. If the mood row is empty on the hosted build, run `supabase db push --remote`.

## v0.3.0: reactions, song of the day, taste match, password reset (27 December 2026, not released)

Checked on a phone (moto g34 5G, dev build against the local stack, two throwaway accounts), plus unit and database tests. Not checked against the hosted project, and not as a release build on a phone.

- Migration 13 (`20261227000013_reactions_daily_songs_taste.sql`): message reactions, songs of the day, taste match. Pushed to the hosted project on 27 December 2026 (migration 12 was already there); signed-out access is refused and the security advisor shows no new function warnings. The app needs it: without it chats fail to load.
- Chat: long-press a message to react (one of six emojis per person), day separators, older messages load while scrolling up, times follow the phone's 12/24-hour setting.
- Song of the day: chosen on the Player, shown on Home to approved followers for 24 hours. One per person per day.
- Taste match on the profile of someone you follow: percentage, shared artists and songs. Hidden when either side has fewer than 3 songs.
- Discover's "Pick a feeling" chips open the mood mixes (they were sample data).
- Password reset by email (PKCE: the link works only on the phone that asked for it) and "Show" on password fields. The hosted project needs `butter://reset-password` under Authentication -> URL Configuration -> Redirect URLs. Checked on the phone with the code from the real email; the redirect from the email itself needs that dashboard setting.
- Share a song as a picture (Player -> Share) and "Invite a friend" (Profile). `butter://u/<username>` opens a profile. Chat apps do not make such addresses tappable: host `web/invite/index.html` on an https site and set `INVITE_WEB_URL` in `local.properties` to send real links. Without it the invite names the username.
- Fixed:
  - Messages turned "Seen" while the phone was locked or the app was in the background; the chat screens also kept refreshing there.
  - New messages could land out of sight below the visible part of the chat; an unsent message could sort above older ones when the phone's clock was off.
  - Music, recently played and hearts carried over to the next account after signing out.
  - Discover stayed empty for the whole session after a start without a connection. Search could keep spinning after typing a space.
  - The first refresh after returning to the app failed, because the session is reloaded at that moment. Calls now wait for it.
  - The report and New playlist dialogs closed by themselves during a background refresh.
  - The follower count was out of date after a request was accepted. A failed sign-out showed no message.

## v0.3.1: permanent app id, Settings, account deletion (29 December 2026, not released)

Checked with unit tests, the database tests and the local stack's API. Migration 14 was pushed to the hosted project on 29 December 2026; signed-out access is refused there. **Not checked on a phone, and no account has been deleted on the hosted project yet.**

- Application id changed to `io.github.kumarhemant8897.butter`.
- Settings (gear at the top right of your Profile): edit profile, change password (asks for the current one), follow requests, blocked people with Unblock, privacy policy, sign out, delete account. Sign out moved here from Profile.
- Delete account: type DELETE to confirm. The app removes the profile photos, then `delete_my_account()` removes the login and everything that belongs to it. Direct chats go for both people; in groups only the leaver's messages go. Migration 14 (`20261229000014_delete_account.sql`), checked by `delete_account_test.sql`.
- Reports by or about a deleted account are deleted with it.
- `web/privacy/index.html` and `web/delete-account/index.html` are hosted with GitHub Pages from the `gh-pages` branch, which holds only the `web` folder. After changing a page, commit it and run `git push origin "$(git subtree split --prefix=web):refs/heads/gh-pages"`. `INVITE_WEB_URL` and `PRIVACY_POLICY_URL` in `local.properties` point there.

## v0.3.4: change groups and playlists, unsent messages, welcome screen (released on GitHub 31 December 2026)

Checked with unit tests, all database tests and the local stack's API. The owner tried it on a phone before release. Migration 16 is on the hosted project since 31 December 2026; v0.3.3 keeps working with it.

- Groups: any member adds people they are connected with (up to 50 in a group); the owner renames it. New members see messages from the moment they joined, not earlier ones; the database enforces this. When the owner leaves, the longest-standing member becomes the owner.
- Playlists: "Edit playlist" changes the name and who sees it. The ⋯ button on a song moves it to the top, up or down, or removes it.
- Unsent messages: a text message is stored on the phone before it is sent. Without a connection it shows "Waiting to send" and goes out when the connection returns. It survives closing the app, but nothing is sent while the app is closed. Tap to try now, hold to delete. Signing out deletes unsent messages. Shared songs do not wait; they fail as before.
- Message limit: 30 messages a minute per person. The server also sets the time of each message, so a changed client cannot backdate one.
- Welcome screen once after signing up, with "Find friends" and "Look around first".
- The Room database is now version 2 (new `outbox_messages` table) with a real migration; it is no longer wiped when its structure changes.
- Fixed the one Android lint error (the bottom bar used a restricted navigation API).
- Migration 16: `20261231000016_groups_playlists_message_limit.sql`, checked by `groups_playlists_limit_test.sql`.

## v0.3.3: one search, 18+ check, no automatic playback (30 December 2026, released on GitHub 31 December 2026)

- Home has no search box. Discover's search finds people (up to 5, "See all" opens the full people search) as well as songs.
- Creating an account needs "I am 18 or older", as the privacy policy says. The answer is not stored.
- A preview never starts the next one by itself: lists stop after the song, and a finished story waits for a tap. Apple allows previews to promote its store, not as a stream of music. Repeat one still works because the user asks for it. This lowers the risk with Apple's terms; it does not remove it.

## v0.3.2: song of the day as stories (29 December 2026, not released)

Checked with unit tests, the database tests and the local stack's API. Migration 15 was pushed to the hosted project on 30 December 2026; signed-out access is refused there. **Not checked on a phone.**

- Home: a row of circles above the search box replaces the large "Songs of the day" cards. Your story is first; friends' unwatched stories have a coloured ring and come before the watched ones.
- A story fills the screen, plays 15 seconds of the preview (since v0.3.3 it then waits for a tap). Tap right or left to move, hold to pause. It takes over the player, so music that was playing does not resume afterwards.
- Your own story shows "Seen by" with the list of people, and can be removed there. A new song starts with no views.
- Migration 15 (`20261229000015_story_views.sql`): only the owner sees who watched; checked by `story_views_test.sql`.

## Testing on two phones (same Wi-Fi)

1. On the PC: `supabase start` in `backend/`. The PC must stay on, on the same Wi-Fi as both phones. Windows Firewall has an inbound rule "Butter local Supabase (54321)" limited to the local subnet.
2. Set `SUPABASE_URL=http://<PC Wi-Fi address>:54321` in `local.properties` and rebuild. Debug builds allow plain HTTP to any address (`app/src/debug/res/xml/network_security_config.xml`); release builds are HTTPS only. When the router gives the PC a new address, update the URL and rebuild.
3. APK: `dist/Butter-dev-wifi-test.apk` (debug-signed, git-ignored). Send it to the other phone, allow "install unknown apps", install.
4. Accounts: sign up on each phone, or use the local test accounts (kept out of the repository).

## Still sample data (clearly marked in the UI and code)

`core:sample` feeds the sample profile and sample people, only when the build has no backend.

## Not implemented

- Email-confirmation handling beyond a "check your inbox" message (untested), social logins
- A "private account" switch (every account approves followers today)
- Full-length songs (needs a licence; see Known limitations), catalogue rows in Supabase
- Push notifications for messages and requests (needs Firebase and the hosted backend), sending messages while the app is closed
- Removing someone from a group, group photos; a moderator screen for reports
- Crash reporting vendor (a no-op `CrashReporter` is bound), analytics, Play App Signing (local release signing is done)
- Light theme design, tablet/landscape layouts, localisation beyond English

## Known limitations and risks

- Email confirmation is **off** on the hosted project so testers can sign up without an email step. Before launch it needs a real email sender and an end-to-end test.
- The application id is `io.github.kumarhemant8897.butter` since v0.3.1. Copies up to v0.3.0 used the placeholder id, so testers must install v0.3.1 as a new app and remove the old one. The code package is still `com.yourcompany.musicsocial`, which users never see.
- `profiles` are readable by every signed-in user (needed for people search); add privacy controls before launch if private accounts are wanted.
- Usernames taken at sign-up silently get a placeholder (`user_xxxx`); the user can change it in Edit profile, but the sign-up screen cannot warn in advance because anonymous users cannot read profiles.
- Retrofit is in the version catalog but unused; the Supabase Kotlin client is a community library (pin and review upgrades).
- Room holds unsent messages since v0.3.4, so every change to its tables needs a migration.
- Accessibility: content descriptions, headings and 44 dp targets were applied, but no TalkBack testing or formal audit was done.
- Not tested: tablets, small screens, process death, slow networks, the light theme.
- Local-only test accounts exist in the local Supabase database; they are not in the repository.

- The iTunes Search API allows about 20 requests per minute per IP and is free with no SLA; it is fine for development but not a production catalogue.
- The Wi-Fi test setup sends traffic over plain HTTP on the home network (debug builds only). Never ship it; production must use the hosted project over HTTPS.
- On the local stack the second phone was simulated through the API from the PC. On the hosted project a second account accepted a follow and chatted both ways; two real phones in a **group** have not been tested.
- Changing the backend address signs everyone out once (sessions are stored per server).
- KSP is pinned to 2.3.12. Version 2.3.13 sometimes produced no Hilt code for a module in parallel builds ([google/ksp#3286](https://github.com/google/ksp/issues/3286)), which crashed the app at start with `NoSuchMethodException …ViewModel.<init>`. Move up only to a release that fixes that issue.
- Group messages from other members were simulated from the PC database; a real second phone in a group has not been tested.

## Blockers

None for testers. Push notifications need a Firebase project (the hosted backend now exists).

## Next steps

1. Collect feedback on v0.3.4 from testers.
2. Make sure `butter://reset-password` is in the hosted project's redirect URLs.
3. Push notifications (Firebase Cloud Messaging plus a server function), which needs a Firebase project.
4. Before a Play Store release: email confirmation with a real email sender, crash reporting. Draft store text: [STORE_LISTING.md](STORE_LISTING.md).
5. Decide whether follow lists should be visible to approved followers only.
