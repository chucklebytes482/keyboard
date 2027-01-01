---
nama: Keyboard
ringkas: A light Android keyboard with a Ctrl key, clipboard history, a personal dictionary, OTP codes, and encrypted local backup.
ikon: ikon.png
urutan: 1
---

# Keyboard Guide

Keyboard helps you type faster with personal text shortcuts, passwords and two-factor codes straight from the suggestion bar, in-memory clipboard history, and offline encrypted backup.

## Turn on Keyboard

1. Open the **Keyboard** app and go to **Settings**.
2. Enable **Keyboard** in your Android *Language & input* settings.
3. Return to the app and select **Keyboard** as your default keyboard.
4. Test typing directly in the test box on the Settings screen.

## Appearance

The app and keyboard use a neutral monochrome, borderless design: flat lists, the Geist typeface, and Phosphor icons. Keyboard letters and symbols sit directly on the board with no key boxes; a highlight appears only briefly while a key is pressed. Light/dark theme follows the device system. The **Device Backup** and **Online Guide** rows sit at the top of Settings; open-source license attribution (Geist OFL-1.1, Phosphor Icons MIT) is listed at the bottom of Settings.

## Passkey Allowlist

Browser apps trusted to request passkeys are listed under **Settings → Passkey Allowlist**. Built-in entries can only be viewed. If another browser you trust is not listed yet, add its app package name together with its app signing value, then save. Custom entries can be removed anytime from the same screen. Only add browser apps you fully trust, because a listed app can request passkeys for websites it opens. Built-in browsers: Chrome, Chrome Dev, Firefox, and Firefox Nightly. Custom entries are included in the encrypted `passkey.pgp` backup, and removals propagate on sync.

## Personal Dictionary

Dictionary folders appear as a grid of large tiles with an icon, folder name, and word count. Tap a tile to open the folder; touch and hold to select.

### Searching with Shortcuts

The search box above the dictionary filters every folder at once and shows how many results match. Besides free text, you can use shortcuts to narrow results precisely among many entries. Several shortcuts together mean every condition must hold, for example `folder:mfa domain:google has:totp`.

- `folder:mfa` — only that folder, including its subfolders. Replace `mfa` with another folder name.
- `email:budi` — email addresses containing that text.
- `domain:google` or `site:google.com` — the entry's website; address prefixes and subdomains are recognized automatically.
- `user:budi` — the account username.
- `has:totp`, `has:passkey`, `has:password` — entries that have a two-step code, a passkey, or a password.
- `type:password` — entry type, for example `type:phone` or `type:phrase`.

Values containing spaces can be quoted, for example `folder:"my work"`. When you tap the search box, shortcut chips generated automatically from your dictionary (your most common folders and websites, with counts) appear below it; tap a chip to insert its shortcut, tap again to remove it.

### Folders & Subfolders

- **Six permanent main folders** always stay at the top: `snip`, `mfa`, `pwd`, `env`, `phrs`, and `tmp`.
- Entries in `snip` and `env` are listed newest-first. In the keyboard suggestion strip, matching `snip` entries are ordered by **most recently used**, then alphabetically (**A–Z**) for entries never used.
- `snip` supports manual **subfolders** (tap the pencil icon to rename; long-press entries to move them), while `pwd` only uses generator subfolders (`pwd/12`, `pwd/24`) with no manual add-subfolder action.
- Deleted entries and subfolders move to `tmp` and can be restored to their original folder; items in `tmp` expire automatically after **3 days** (checked whenever the app or keyboard opens).

### Password Generator (`pwd`)

Inside `pwd`, the action buttons from left to right are **shuffle (generator)** and **`+`**:

1. Tap the shuffle icon once (no popup).
2. Two batches of **26 passwords (A–Z)**—starting with an uppercase letter, random lowercase consonants, length digits, and `!`—are generated immediately into permanent subfolders ordered **`12`** and **`24`** (`pwd/12`, `pwd/24`).
3. Any starting letter already present in each subfolder is skipped automatically.

- **Permanent subfolders (`pwd/12`, `pwd/24`)** and their entries cannot be deleted, renamed, or moved in or out, while **`+`** remains available to add manual passwords inside them. Any existing `pwd/8` folder can be deleted.
- Once both subfolders cover all 26 letters A–Z, the generator button hides automatically.
- When syncing a backup from another file, passwords matching the generator pattern are merged into their corresponding length subfolder.

### Suggestions & Folder Rules

Suggestions appear after typing at least **3 characters** (staying hidden in empty password fields). Swipe the suggestion bar left or right when more than 3 matches appear. Tapping inserts the complete text with no extra trailing space, while long labels show up to 3 lines keeping the ending visible.

- **Manual shortcuts** (outside `pwd`, `phrs`, `mfa`): type the first 3 characters of the shortcut (or the full shortcut if under 3 characters).
- **`snip`**: new or edited entries require at least **7 characters** (leading `https://www.`, `https://`, and `www.` prefixes are stripped when saved). Type the **first 3 characters of the entry** or an optional **manual shortcut**; insertions always use the full text.
- **`pwd`**: type `pwd` + first letter (displayed as `…` + last 3 characters in suggestions, sorted by most recently used). Manual passwords require at least **7 characters**, tapping an entry opens no popup, and each card has a copy box icon in the right corner.
- **`env`**: manual shortcut only (starts empty); typing `env` shows no suggestions. Suggestions preview only the first 5 characters. Minimum **7 characters**, no subfolders. The shortcut can be edited anytime; in the entry dialog the value field shows at most 2 lines, starts unlocked for manual typing when adding a new entry, while saved entries start locked (the clear icon empties it and unlocks manual typing); the paste icon or restoring from history fills and re-locks it; the previous value is automatically kept in history (up to 3) when saved.
- **Encryption**: only `snip` is plaintext. Values in `pwd`, `phrs`, `mfa`, `env`, and custom folders are stored encrypted on device; legacy plaintext entries migrate automatically when read/synced.
- **`mfa`**: type `mfa` + first domain letter (e.g. `mfag`, with domain suggestions sorted by most recently used), then tap a domain suggestion to show its 6-digit codes right in the bar (or add the first email letter, e.g. `mfagooglea`). The `mfa` popup uses 5 fixed fields in order: **email**, **website**, **totp**, **passkey**, and **ID** (username). Incomplete entries can be saved and updated anytime: `email`, `totp`, and `ID` stay editable, while `website` locks once filled and `passkey` stays read-only. The `website`, `totp`, and `passkey` fields include an instant-clear `X` button and a history button opening a dedicated picker popup (up to 5 recent values per field; TOTP history shows live 6-digit codes without exposing plaintext secrets, and clearing a passkey preserves its private key so it can be restored anytime). The `ID` value appears automatically in keyboard suggestions alongside `email` and `website`. Saving a passkey auto-fills `website` with the main domain and merges into an existing entry with the same email and main domain; passkey-linked entries show the first 8 characters of the Passkey ID without an ellipsis as a compact card badge, in the read-only field, and in the history popup.

## Clipboard & Quick Keys

### Clipboard

- Copied items live in process memory only for **1 hour** (cleared if the system stops the keyboard process).
- Tap a card to paste, or tap the bolt icon in the bottom-right corner to move it directly to `snip`.

### Ctrl Key & Navigation

- **One-tap Ctrl**: pair with **A** (select all), **C** (copy), **X** (cut), **V** (paste), or **S** (save file); turns off automatically after one action, or tap Ctrl again to cancel. While Ctrl is active, tapping **Shift** redirects to **Ctrl+A** to avoid accidental Shift toggles (with no key dimming).
- **Symbols & numbers**: tap `?123` to open the 3-page symbol panel (`10+10+7`, stays open across multiple taps); tap `ABC` to return to letters. Row 3 has a fixed **`=\<` (`1/3`–`3/3`)** button on the bottom-left to cycle pages instantly on click (no swipe needed) and a fixed **Delete (`⌫`)** button on the bottom-right aligned with QWERTY. **Page 1** digits & punctuation (comma stays available by holding **`.`**), **Page 2** CLI tools (`Esc`, `Tab`, `↓`, `↑`, `Home`, `End`, `Del`) & coding tokens, and **Page 3** currency, typography, core math (`×`, `÷`, `√`, `π`, `±`, `≠`, `≤`, `≥`, `∞`), fractions/powers, and checkmarks. Hold opening symbols (`(`, `[`, `{`, `<`, `"`, `'`, `` ` ``, `$`, `/`) to insert paired symbols with the cursor centered inside, or hold digits **`0`–`9`** for numbered list formatting (`1. `–`9. `).
- **AI Text (Gemini)**: save your **Gemini API key** in **Settings** (encrypted locally in Android Keystore, excluded from backups; automatically enabled once saved with no separate toggle). When text is selected in a non-password field, the suggestion bar shows **`Fix`**, **`ID↔EN`**, and **`Formal`**, with **`Cancel`** while processing and local 1-tap **`Undo`** after replacement. Requests race in parallel (first valid response wins, TLS is pre-warmed with zero tokens on text selection): `gemini-3.1-flash-lite ∥ gemini-3.5-flash-lite` → emergency fallback `gemini-4-helium`.
- **Cursor & compact period popup**: slide **Space** left or right to move the cursor, hold **period (`.`)** for a compact `2×6` popup (6 face/hand emoji, centered-cursor pairs `()` `""` `<>`, plus `!`, `,`, `?` with comma as default), and hold **Delete** to erase continuously.
- **Floating mode**: tap the floating icon in the top bar to shrink the keyboard and drag its handle anywhere on screen.

## Device Backup

Your personal dictionary and MFA accounts are stored offline in the `keyboard_backup_pgp` folder across four files: `keyboard.pgp` (main), `env.pgp` (env folder), `passkey.pgp` (passkey keys and custom allowlist), and `snip.json` (snip folder, plain text that is easy to edit manually). The three `.pgp` files are OpenPGP-encrypted:

1. Open **Settings → Device backup** and pick a storage folder.
2. Enter your backup password (leading/trailing spaces are ignored), then tap **Unlock & sync**.
3. To restore on another device, place all four files inside the selected folder and enter the same password.

- Sync merges entries safely without overwriting an existing backup when local data is empty, and can be paused anytime via **Lock backup**.
- The `.pgp` files use standard symmetric AES-256 OpenPGP encryption with JSON inside, compatible with OpenKeychain, GnuPG, and Kleopatra.
- Editing `snip.json` manually: `scopeSubfolder` selects which subfolder is overwritten (`"cmd"` overwrites only `cmd`, `"*"` overwrites all snip, empty is inferred from the file contents); root and other subfolders are not overwritten. An empty file with an explicit scope clears that scope.
- A corrupted backup file or one with mismatched metadata (`keyboard.pgp`, `env.pgp`, `passkey.pgp`, `snip.json`) is not merged into local data and is rewritten automatically from local data during that same sync, with no copy kept. A wrong password is different: sync stops and the file is left unchanged.

## Troubleshooting

- **"Wrong password or damaged OpenPGP file. Local data was kept."** — double-check your password and letter casing.
- **"The folder could not be read. Choose the backup folder again."** — re-select your backup folder in Settings.
- **Keyboard does not appear** — confirm Keyboard is enabled and chosen as the system default keyboard.
