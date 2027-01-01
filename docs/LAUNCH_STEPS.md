# Launch steps

What to do before Butter goes on Google Play, in order. Rules were read from Apple's and Google's pages on 31 December 2026.

## 1. Ask Apple about previews (do this first)

Apple's [Search API terms](https://performance-partners.apple.com/search-api) and what Butter does:

| Apple's condition | Butter today |
|---|---|
| Previews are streamed, never downloaded, saved or cached | Meets it: no audio is stored |
| Credit: "provided courtesy of iTunes" | Shown. Chat song cards and stories were missing it; added after v0.3.4 |
| A store badge, approved by Apple, next to the content | **Open:** Butter uses its own "Open in Apple Music" link or an arrow, not Apple's official badge |
| Used only to promote the song in Apple's store | **Unclear:** song of the day, chat and mood mixes use previews socially |
| Not for entertainment | **Unclear**, same reason |
| Not used to promote other goods or services | **Take care:** no Apple artwork or previews in ads or store screenshots. The current ads use made-up songs |

Only Apple can settle the unclear rows. Open the page above, choose **Support > Contact Us**, and send:

> Subject: Is this use of iTunes Search API previews allowed?
>
> Hello,
>
> I am building Butter, a free Android app with no ads, for people in India aged 18 and over. It uses the iTunes Search API and Apple's chart feeds.
>
> People can search songs, play the 30-second preview, like songs, make playlists, send a song to a friend in a chat, and post a "song of the day" that followers see for 24 hours. Previews are streamed only and never stored. The app shows the credit "provided courtesy of iTunes" and a link that opens the song in Apple Music.
>
> Before I publish it on Google Play, please tell me:
>
> 1. Is this use of previews and artwork allowed under the Search API terms, including in chats and the song of the day?
> 2. Is a text link to Apple Music enough, or must I use an official badge? Which one for an Android app?
> 3. May I use album artwork in the app's own Google Play screenshots?
> 4. If this use is not allowed, which Apple programme or licence should I use instead?
>
> Thank you.

- **Apple says yes:** save the reply and continue.
- **Apple asks for a change:** make it before the public launch.
- **Apple says no, or nothing after two weeks:** do not assume yes. Build the version without previews (below). Ask a lawyer if previews are essential.

### The version without previews

Set this in `local.properties` and build as usual. Leave it out, or use `true`, to keep previews.

```properties
PREVIEWS_ENABLED=false
```

- No sound is requested or played. Play buttons, the seek bar, shuffle and repeat are hidden.
- The Player tab becomes "Song": choose a song to like, save, share or post it. Songs open in Apple Music.
- A story shows the song for the same time as before, without sound.
- Charts, search and artwork still come from Apple, so Apple's answer about artwork matters here too.

Before publishing that version, take the preview wording out of [STORE_LISTING.md](STORE_LISTING.md) ("play 30-second previews", "play it right there", and the line that says what Butter plays) and take new screenshots.

## 2. Search limit

Apple allows about 20 requests a minute. Each phone sends its own, so people on the same Wi-Fi share the limit.

Added after v0.3.4: the app remembers searches, artist pages and preview addresses for 30 minutes, shows an older chart instead of an error, and says "wait a moment" when the limit is reached. New searches on a busy shared network can still fail.

During the closed test, ask testers on the same Wi-Fi to search at the same time and report the "Slow down a little" message. If it is common, the next step is a small server cache in Supabase. Check that with Apple too.

## 3. Google's closed test

1. Create a [Play Console](https://play.google.com/console) account: $25 once, plus identity checks.
2. Create the app. Use [STORE_LISTING.md](STORE_LISTING.md) for the texts and form answers.
3. Turn on email confirmation with a real email sender, and add a test login for Google's reviewers.
4. Upload the signed release bundle (`.aab`) to **Testing > Closed testing**.
5. Add testers by email address. Invite 18 to 20, because you need 12 who stay.
6. Send them the opt-in link. Each must join with the Google account you added, then install from Google Play. The APK from GitHub does not count.
7. Wait until at least 12 have stayed opted in for **14 days in a row**. Someone who leaves and rejoins starts again.
8. Ask for feedback and publish at least one update that fixes something they found. Google asks what you changed.
9. Open **Dashboard > Apply for production**. Review usually takes seven days or less.

Plan for about four weeks from creating the account.

### Message to testers

> Hi! I'm launching Butter, an app to find songs and share them with friends. Google needs 12 people to test it for 14 days before I can publish it. Can you help? It's free, for Android 8 or newer, and you must be 18 or older.
>
> 1. Send me the Gmail address you use on your phone's Play Store.
> 2. I'll send a link. Tap "Become a tester", then install Butter from Google Play.
> 3. Please stay in the test for the full 14 days, and open the app every day or two.
> 4. Tell me anything that is broken or confusing.

### Notes to keep for Google's form

| Google asks about | Write down |
|---|---|
| Finding testers | How you found them and how easy it was |
| How they used it | Which features they used, and whether that is how real users would |
| Feedback | What they said and how you collected it |
| The app | Who it is for, what it gives them, expected installs in the first year |
| Readiness | What you changed because of the test, and why it is ready |
