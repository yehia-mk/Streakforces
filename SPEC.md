# Habit App: Product Spec (v1)

## Goal
A personal Android app that helps me stay consistent with good habits and stay away from bad ones.
For now it's just for me. I may publish it on Google Play later, so it should be built cleanly enough to publish.

## Principles
- **Fast to use:** checking in for the day should take under 10 seconds.
- **Works offline:** all data stays on the phone. No account, no login, no internet needed.
- **Motivating, not guilt-inducing:** celebrate streaks; when I slip, show the reset kindly ("Fresh start") and never shame me.
- **Simple and clean:** a calm, modern look. Support light and dark mode.
- **Language:** English only.

## Two kinds of habits

### 1. Good habits (things to BUILD)
Examples: read 10 pages, exercise, drink water, pray, study.
- Each habit has: name, optional icon/emoji, color, and a **goal**: every day, X days a week (1–6), or X days a month (1–28). There are no fixed weekdays; every Build habit is available on any day.
- Any day I can mark it **Done** with one tap (at most once per day). Tapping again undoes it.
- I can also mark a past day (up to 7 days back) in case I forgot to log it.
- **Current streak**, counted in the goal's unit:
  - every-day habits: days in a row done ("🔥 12 days");
  - weekly goals: weeks in a row where the goal was met ("🔥 4 weeks");
  - monthly goals: months in a row where the goal was met.
  - A week or month is judged only after it ends; today is never "missed" until midnight.
- **Best streak:** the longest streak ever.

### 2. Bad habits (things to QUIT)
Examples: smoking, scrolling social media, junk food.
- Each one has: name, optional icon/emoji, color, and a start date and time ("clean since").
- Tracked in **calendar days since the last slip**: slip at 11 PM, and the next morning it shows "1 day clean". On the same date as the slip, show "Clean since today" (whole days only, no hours; changed 2026-11-28).
- A **"I slipped"** button logs a slip (date/time, plus an optional short note about what triggered it), then the counter restarts.
- The app keeps a history of all slips.
- **Best clean streak:** the longest stretch ever without a slip.
- Milestones shown as badges: 1 day, 3 days, 1 week, 2 weeks, 1 month, 3 months, 6 months, 1 year.

## Screens

### Today (home screen)
- Top: today's date and a simple progress summary, e.g. "3 of 5 done". It counts every-day habits, plus any weekly/monthly habit done today.
- **Build section:** all active good habits, each with a big check button and its current streak (🔥 7). Weekly/monthly habits also show their progress ("1 of 3 this week").
- **Quit section:** bad habits, each showing "X days clean" and an "I slipped" button.
- A button to add a new habit.
- When I've completed all **every-day** habits for the day, show a small celebration (brief animation or message). Weekly/monthly habits never block it.

### Add / Edit habit
- Choose type first: **Build** or **Quit**.
- Fields: name, emoji/icon, color, goal (Build) or clean-since date and time (Quit).
- Options to archive a habit (hides it but keeps its history) or delete it (with confirmation).

### Habit detail
- Current streak, best streak, completion rate (Build: how much of each period's goal was reached, in the last 30 days and all time).
- **Calendar view:** month grid showing done days, missed days (every-day habits) and the weeks/months that met the goal (Build), or slip days (Quit).
- **Chart:** completions per week over the last 12 weeks (Build), or the length of each clean streak (Quit).
- Slip history with notes (Quit).

### Stats (overview)
- Overall completion rate for this week and this month.
- A heatmap of the last ~3 months (like GitHub's contribution graph) across all good habits.
- Ranked list: strongest habits first, the ones needing attention last.
- Total clean days per bad habit.

### Settings
- Theme: system / light / dark.
- First day of the week: Saturday / Sunday / Monday.
- **Export and import data** as a file (backup, so I never lose my history when I change phones). Importing replaces all current data after one warning.
- Archived habits, with Restore.
- About / version.

## Out of scope for v1 (possible later)
- Reminders/notifications
- Home-screen widget
- Daily notes/mood journal
- Cloud sync or accounts
- Arabic language
- Habits measured by amount (e.g. "8 glasses") instead of done/not done
- Reordering habits

## What "done" means for v1
- I can create, edit, archive and delete both kinds of habits.
- Daily check-in works, and streaks are calculated correctly (including weekly/monthly goals, and timezone/midnight changes).
- Slips reset the counter, and their history is saved.
- The calendar, charts and stats screens show correct numbers.
- Data survives closing the app, restarting the phone and app updates. Export → import gives back exactly the same data.
- No crashes in normal use. The app works on Android 10+ phones in light and dark mode. *(Changed by the owner on 2026-11-30: was Android 8.0+.)*

## Changes agreed on 2026-11-27 (planning Q&A)
The original spec said Build habits had a weekday schedule. These changes and rules were agreed during planning, and the text above has been updated to match.

**Owner's answers**
- Build habits use a goal (every day / X a week / X a month) instead of fixed weekdays.
- Weekly/monthly streaks count weeks/months in a row that met the goal; every-day habits count days.
- The "all done" celebration and the "X of Y done" count cover every-day habits only. Weekly/monthly habits show progress and count when done, but never block the celebration.
- Days end at midnight. A check-in at 12:40 AM counts for the new day.
- "Days clean" counts calendar days (next date = 1 day); on the same date as the slip, show hours. *(Changed by the owner on 2026-11-28: no hours. The same date shows "Clean since today".)*
- Export/import stays. Import replaces everything after one warning, with no extra safety copy.

**Smaller rules (proposed by Claude, accepted with the plan)**
1. Changing a habit's goal applies from the current week/month onward; past periods keep the old goal.
2. The week/month a habit is created in is a free pass: it counts if the goal is met, and never breaks the streak if not.
3. Today is never counted as missed until midnight.
4. "I slipped" offers Undo for a few seconds; any slip can be deleted from the history; the slip time defaults to now but can be changed (not before "clean since", not in the future).
5. "Clean since" has a date and a time (defaults to now).
6. Milestone badges are always on. "1 month" and "1 year" follow the calendar (Jan 15 → Feb 15).
7. The Stats ranking uses the last-30-days completion %; ties go to the longer current streak.
8. Archived habits live under Settings → Archived habits, with Restore.
9. First day of week defaults to the phone's region; changing it regroups past weeks.
10. Google cloud backup is off (data never leaves the phones). Android's phone-to-phone transfer still copies the data.
11. Habits appear in creation order (reordering later).
12. App name "Streakforces"; app ID `com.streakforces.app`.
13. The app uses its own fixed calm color palette (not wallpaper-based colors).

**How the numbers work**
- **Completion %:** per day/week/month, how much of that period's goal was reached (capped at 100%), averaged over periods. The current period counts only once it's over or its goal is already met. "Last 30 days" = periods that ended in the last 30 days; "all time" = since the habit was created.
- **This week / this month (Stats):** done so far vs. what the goals ask for up to now (a Tuesday isn't judged against a whole week).
- **Heatmap:** one square per day for ~13 weeks; darker = more Build habits done that day.
- **Best clean streak:** the longest stretch in days between slips. **Total clean days:** days since starting without a slip.

## Rules added in M2 (2026-11-28, proposed by Claude, confirmed by the owner)
These came up while building streaks and weren't covered above.
1. **Logging days before the habit existed:** a day checked off before the creation date (using the back arrows) counts. Missed days in between still break the streak.
2. **Periods cut short are free passes:** if a goal change (or a change of the week's first day) cuts a week or month short, that short piece can't break the streak. It still counts if its goal is met.
3. **Switching unit starts a new streak:** changing 3 → 4 a week keeps the streak going, but switching between every day / weekly / monthly starts a new streak in the new unit. Best streak is shown in the current unit.
4. **Flying west:** if a time-zone change makes "today" a day earlier than the last check-in, the streak is judged from that check-in's day, so it never disappears.
5. **Celebration:** it shows only for today, not when looking at past days. Habits that aren't every-day count in "X of Y done" only on days they're done.

## Rules added in M3 (2026-11-28, proposed by Claude; the owner can change them)
1. ~~Hours and minutes under one day~~. **Removed by the owner:** the counter shows whole days only; on the same date as the start or last slip it says "Clean since today".
2. **Badge on Today:** the card shows only the biggest badge of the current clean streak. All earned and upcoming badges come with the detail screen (M5).
3. **Undo** stays on screen for about 10 seconds after "I slipped".
4. **Quit habits on past days:** when you arrow back to an earlier day, Quit cards still show the clean time as of now (they aren't per-day). They never count in "X of Y done".
5. **"I slipped" is a small dialog** rather than a sheet sliding up from the bottom (the sheet is still an experimental part of the toolkit).

## Rules added in M4 (2026-11-28, proposed by Claude; the owner can change them)
1. **When a new goal starts:** at the start of the period the *old* goal is in today: today for an every-day goal, the start of this week for a weekly one, the 1st for a monthly one. Finished days/weeks/months keep the old goal. A second change in the same period replaces the first, and changing back removes it. A change in the week/month the habit was created simply replaces the first goal.
2. **The type is fixed:** a Build habit can't become a Quit habit (or the other way round) once created, because their histories don't mix. Make a new habit instead.
3. **Editing "clean since":** it can move earlier or later, but not into the future and not past the first logged slip (that slip would drop out of the history). Slips themselves don't change.
4. **Archive from the ⋮ menu is instant,** with "Restore it any time in Settings" and Undo. Archive from the Edit screen asks first (the screen closes, so there's no Undo). **Delete always asks first** and can't be undone.
5. **Days while archived count as normal days.** An every-day habit archived for 3 days comes back with its old history but a broken streak. Confirmed by the owner on 2026-11-28: no pausing.
6. **A restored habit goes back to its old place** in the list.

## Rules added in M5 (2026-11-29, proposed by Claude; the owner can change them)
1. **Completion % and free passes:** the week/month a habit was created in, and periods cut short by a goal change, count only if their goal was met. They can raise the rate but never lower it. When nothing can be judged yet (a new habit, not done today), the screen says "Not yet".
2. **"Last 30 days"** = the days/weeks/months that ended in the 30 days up to today, plus the current one once its goal is met. A month that ended on Oct 31 still counts on Nov 28.
3. **Calendar marks:** done days are filled with the habit's color. Only every-day habits show missed days (a soft outline); the creation day and today are never shown as missed. Weekly habits get a ✓ at the end of each week that met the goal; monthly habits show "8 of 10 this month · Goal met ✓" under the calendar. Missed weeks and months get no mark (no guilt).
4. **Changing past days from the calendar:** the same limit as Today: today and the 7 days before it. Older days can't be changed.
5. **Badges on the detail screen** are for the current clean streak: earned ones with the date they were earned, upcoming ones faded with the date they'll be earned. They start again after a slip.
6. **Slip history** shows each slip's time on the clock where it happened. Deleting a slip asks first, can't be undone, and the clean days are counted again without it.
7. **Archive from the detail screen** asks first and closes the screen (like the Edit screen).
8. **Tapping a habit card** (anywhere except the check button, "I slipped" or ⋮) opens its detail screen.

## Rules added in M6 (2026-11-29, proposed by Claude; the owner can change them)
1. **Weekly chart (Build detail):** the last 12 calendar weeks (using the week's first day), one bar per week = the days checked off that week (0–7). The current week is labeled "Now". Weeks that ended before the habit existed are left empty. Weekly goals get a dashed goal line at that week's goal, so a goal change shows from the week it started. Under the chart: the average of the finished weeks.
2. **Clean-streak chart (Quit detail):** one bar per clean streak, oldest first; the current streak is the last bar, in full color. Only the newest 12 are shown, with a note saying how many older ones are left out.
3. **This week / this month (Stats):** each day asks for a share of its goal: 1 for every day, 3/7 for "3 a week", 4/30 for "4 a month" in a 30-day month. Days count up to yesterday, plus today once it's done. Each habit is capped at what it was asked for, so one habit done extra can't hide another that's behind. With nothing to judge yet (e.g. the first day of the week, nothing done), the tile says "Not yet".
4. **Heatmap (Stats):** the last 13 weeks, one square per day, the week's first day on top. Each square is that day's "X of Y done", counted like on Today (every-day habits always count, weekly/monthly ones only when done). Four shades by the share done; the stronger the color, the more was done. Tap a square to see "3 of 4 done" for that day.
5. **Ranking (Stats):** by the last-30-days % as shown (whole percent). Ties go to the longer current streak, counting a week as 7 days and a month as 30. Full ties keep the order on Today. Habits with nothing to judge yet come last. Tapping a habit opens its screen.
6. **Total clean days (Stats):** every date after the start date, up to today, that had no slip. With no slips it equals the "days clean" counter. (The clean-streak bars count the slip day as the end of a streak, so they add up to a little more than the total.)
7. **Archived habits are left out of Stats**, like everywhere else outside Settings → Archived habits.

## Rules added in M7 (2026-11-29, proposed by Claude; the owner can change them)
1. **Theme:** System default (follows the phone), Light or Dark. It changes at once. The phone's own screens (the file picker, the start-up splash) keep following the phone's setting.
2. **First day of the week:** Saturday, Sunday or Monday. Until one is picked, the phone's region decides and Settings says so ("Sunday (your phone's region)"); a region whose week starts on another day (e.g. Friday) uses Monday. Changing it regroups every week everywhere, past weeks too; a weekly goal's week cut short by the change is a free pass (M2 rule 2).
3. **Export** saves `streakforces-backup-YYYY-MM-DD.json` wherever you pick with the phone's "Save as" screen. It holds everything: all habits (archived ones too), goal history, check-ins, slips with notes and time zones, and the theme and first-day settings. It's readable text (JSON).
4. **Import:** pick a file → the app checks the whole file first → "Replace all data?" shows the backup's date and how many habits it has → **Replace**. It replaces all habits, history and both settings. A damaged file, a file that isn't a Streakforces backup, or one made by a newer app version is refused with a message, and nothing changes. A slip's time zone this phone doesn't know becomes UTC instead of refusing the whole file.
5. **About** shows the app name, its version and that all data stays on the phone.

## Rules added in M8 (2026-11-30, proposed by Claude; the owner can change them)
1. **Large text:** the app follows the phone's text size everywhere. The calendar, heatmap and chart labels stop growing at a medium-large size so their numbers still fit. With very large text, the Quit card's "I slipped" button moves under the name, the Build card's streak and weekly progress go on separate lines, and the goal choice (every day / per week / per month) becomes a list.
2. **Touch feedback:** ticking or unticking a habit (on Today or in the calendar) gives a light tick; finishing the last every-day habit of the day gives a short "done" buzz. It follows the phone's touch-feedback setting.
3. **Empty screens** show a friendly message: Today has an "Add your first habit" button; Stats and Archived habits explain what will show up there.
4. **Start-up screen:** on Android 12+ it follows the app's Theme choice from the next start; on Android 10–11 it follows the phone.

## Change on 2026-11-30 (owner's choice)
- **Minimum Android version is now Android 10** (was 8.0). Android 8 and 9 phones are a small share of phones in use; this removes the need for a separate Android 8.0 test. The app won't install on Android 8 or 9.

## Rules added in M9: home-screen widget (2026-11-30, proposed by Claude; the owner can change them)
1. **What it shows:** today's date, "X of Y done" (or "All done for today!", the same rule as Today), every active Build habit in Today's order with its icon, name, streak or weekly/monthly progress and a check button, then the Quit habits with their clean days. It scrolls when there are more habits than fit. With no habits it says "No habits yet" and opens the app.
2. **Ticking:** the check button ticks or unticks **today** only. Going back to earlier days and logging a slip (which needs a time and a note) stay in the app. Tapping anywhere else opens the app.
3. **Always current:** it updates right after a tick (on the widget or in the app), after any change in the app, at midnight, when the time zone or clock changes, and after a phone restart. Midnight is exact while the app has been used recently; otherwise Android may let it slip by up to about 10 minutes (it does the same for Google Calendar's widget), so the widget shows the date it's for. If it is still showing yesterday when you tap a check button, the tap only brings it up to today and ticks nothing.
4. **Look:** follows the app's Theme (Light / Dark / System default) and first day of the week. It can be resized; when it's narrow, each habit shows its name only.
