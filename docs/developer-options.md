# Developer options and the network log

Saltboard has hidden developer options with a **network log**: a list of the app's requests to Garmin and what
Garmin answered. It helps when something does not load on your phone, for example a missing map, and you want
to see which request failed, without a computer. It works in every build, including the ones you download.

## Turn them on

1. Open **Settings** (the gear on Me).
2. Scroll down to **About** and tap the row with the version (**Saltboard x.y.z (build n)**) **7 times**.
3. A message at the bottom says "Developer options are on". A **Developer options** section now appears in
   Settings, under About.

## Read the log

1. **Settings** → **Developer options** → **Network log**.
2. The newest entry is at the top. Each row shows what happened and its status as an icon and a word:
   - a check, "Success": Garmin answered with data (HTTP 2xx);
   - a warning sign, "Warning": Garmin answered without data, for example 404 (not found) or 429 (too many
     requests);
   - an error sign, "Error": a server error (5xx), no answer at all (no connection, time-out) or a load that
     failed;
   - a storage sign, "Cache": the app used data already on the phone and asked Garmin nothing.
3. Tap a row to see it in full.

The log is empty when the app starts and keeps the last 300 entries.

## Basic and extended logs

- **Basic** (the default) keeps, for each request: the method, the address with every id and date replaced by
  `{id}` and `{date}`, the status code and the time taken; and when the app used cached data or a load failed.
  No health values.
- **Extended logs** (Developer options → **Extended logs**) also keep the full address of each request and
  Garmin's whole answer (up to 16,000 characters). **Extended logs contain your personal health data**: heart
  rate, sleep, activities. Use them only for your own troubleshooting. Turning them off empties the log. They are
  off again every time the app starts.

At both levels your Personal API key and your access token are always hidden (shown as `***`), and the answer
of the key exchange is never kept. The web address of your Garmin profile picture, which Garmin sends with every activity
list, is hidden too: whoever has the address can open the picture.

The log is about the requests to Garmin. Loading your profile picture, if you turned it on, goes to another server
([PRIVACY.md](../PRIVACY.md#your-profile-picture)) and is not in it, so a copied log does not tell which server that was.

## Copy and clear

- **Copy all** (the copy icon at the top of the log) copies every entry; **Copy** on an entry copies that one.
  The text is plain, one line per entry. Android 13 and later show no preview of it, because it is marked as
  sensitive. Copying puts it on Android's clipboard, where your keyboard or a clipboard-sync feature may keep or
  sync it; an extended log holds health data, so check what you copied before you paste it anywhere. Saltboard
  clears the clipboard if it still holds its copy when you sign out, use "Reset to defaults" or turn extended
  logs or developer options off.
- **Clear** (the sweep icon at the top of the log) empties the log.

## Turn them off

**Settings** → **Developer options** → switch **Use developer options** off. The section disappears from
Settings and the log is emptied. Tap the version 7 times to turn them on again.
**Reset to defaults** in Settings turns them off too.

## Where the log is kept

Only in the app's memory on your phone. It is never written to storage, never in a backup and never sent
anywhere by Saltboard. It is kept until you clear it, turn extended logs or developer options off, use "Reset to
defaults", sign out, or Android closes the app. The log screens cannot be captured in screenshots, screen recordings or the recent apps
view. If you copy it, it is on Android's clipboard, where your keyboard or a clipboard-sync feature may keep or
sync it (see [Copy and clear](#copy-and-clear)). See [PRIVACY.md](../PRIVACY.md).

When you report a bug, a **basic** log is usually enough: copy the rows of the failing requests into the issue.
