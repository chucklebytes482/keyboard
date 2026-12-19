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

## Personal Dictionary

### Folders & Subfolders

- **Seven permanent main folders** always stay at the top: `snip`, `pwd`, `phrs`, `num`, `totp`, `env`, and `tmp`.
- Entries in `snip` and `env` are listed newest-first, while keyboard suggestions remain sorted alphabetically (**A–Z**).
- `pwd` and `snip` support **subfolders** (tap the pencil icon to rename; long-press entries to move them).
- Inside `snip` subfolders, `https://` links without spaces show a browser launch button (the `https://` prefix is hidden on cards while staying intact when editing).
- Deleted entries and subfolders move to `tmp` and can be restored to their original folder; items in `tmp` expire automatically after **3 days** (checked whenever the app or keyboard opens).

### Password Generator (`pwd`)

Inside `pwd`, the action buttons from left to right are **shuffle (generator)**, **subfolder**, and **`+`**:

1. Tap the shuffle icon once (no popup).
2. Three batches of **26 passwords (A–Z)**—starting with an uppercase letter, random lowercase consonants, length digits, and `!`—are generated immediately into permanent subfolders ordered **`8`**, **`12`**, and **`24`** (`pwd/8`, `pwd/12`, `pwd/24`).
3. Any starting letter already present in each subfolder is skipped automatically.

- **Permanent subfolders (`pwd/8`, `pwd/12`, `pwd/24`)** and their entries cannot be deleted, renamed, or moved in or out, while **`+`** remains available to add manual passwords inside them.
- Once all three subfolders cover all 26 letters A–Z, the generator button hides automatically.
- When syncing a backup from another file, passwords matching the generator pattern are merged into their corresponding length subfolder.

### Suggestions & Folder Rules

Suggestions appear after typing at least **3 characters** (staying hidden in empty password fields). Swipe the suggestion bar left or right when more than 3 matches appear. Tapping inserts the complete text with no extra trailing space, while long labels show up to 3 lines keeping the ending visible.

- **Manual shortcuts** (outside `pwd`, `phrs`, `totp`): type the first 3 characters of the shortcut (or the full shortcut if under 3 characters).
- **`snip`**: new or edited entries require at least **8 characters**.
- **`pwd`**: type `pwd` + first letter (displayed as `…` + last 3 characters in suggestions, sorted by most recently used). Manual passwords require at least **8 characters**, tapping an entry opens no popup, and each card has a copy box icon in the right corner.
- **`num`**: type `num` for all numbers, or add the last digit (e.g. `num6`). Minimum **8 digits**.
- **`env`**: type `env`, `env` + first character (e.g. `enva`), the first 3 characters of the value, or a manual shortcut (starts empty, editable anytime). Suggestions preview only the first 5 characters. Minimum **8 characters**, no subfolders, and entry text locks after saving.
- **`totp`**: type `totp` + first domain letter (e.g. `totpg`, with domain suggestions sorted by most recently used), then tap a domain suggestion to show its 6-digit codes right in the bar (or add the first email letter, e.g. `totpgooglea`).

## Clipboard & Quick Keys

### Clipboard

- Copied items live in process memory only for **1 hour** (cleared if the system stops the keyboard process).
- Tap a card to paste, or tap the bolt icon in the bottom-right corner to move it directly to `snip`.

### Ctrl Key & Navigation

- **One-tap Ctrl**: pair with **A** (select all), **C** (copy), **X** (cut), **V** (paste), or **S** (save file); turns off automatically after one action, or tap Ctrl again to cancel.
- **Symbols & numbers**: tap `?123` to open symbols (stays open across multiple taps); tap `ABC` to return to letters.
- **Cursor & quick punctuation**: slide **Space** left or right to move the cursor, hold **period (`.`)** for a 16-symbol popup grid, and hold **Delete** to erase continuously.
- **Floating mode**: tap the floating icon in the top bar to shrink the keyboard and drag its handle anywhere on screen.

## Device Backup

Your personal dictionary and A2F accounts are stored offline in one encrypted OpenPGP file (`keyboard_backup_pgp/keyboard.pgp`):

1. Open **Settings → Device backup** and pick a storage folder.
2. Enter your backup password (leading/trailing spaces are ignored), then tap **Unlock & sync**.
3. To restore on another device, place `keyboard.pgp` inside the selected folder and enter the same password.

- Sync merges entries safely without overwriting an existing backup when local data is empty, and can be paused anytime via **Lock backup**.
- The file uses standard symmetric AES-256 OpenPGP encryption with JSON inside, compatible with OpenKeychain, GnuPG, and Kleopatra. Corrupted or tampered files are ignored to protect local data.

## Troubleshooting

- **"Wrong password or damaged OpenPGP file. Local data was kept."** — double-check your password and letter casing.
- **"The folder could not be read. Choose the backup folder again."** — re-select your backup folder in Settings.
- **Keyboard does not appear** — confirm Keyboard is enabled and chosen as the system default keyboard.
