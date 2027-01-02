---
nama: Keyboard
ringkas: A light Android keyboard with a Ctrl key, clipboard history, a personal dictionary, OTP codes, passkeys, text AI, and encrypted local backup.
urutan: 1
---

## Install and Enable

1. Download the installer from this page and open it to install.
2. Open the **Keyboard** app and tap to open **Language & input** settings.
3. Enable **Keyboard** in the list of installed keyboards.
4. Return to the app and select **Keyboard** as your default keyboard.
5. Confirm the status indicator turns active and try typing in the test box inside settings.

!!! tip "Quick Keyboard Switch"
    Press and hold the **spacebar** in any app to open Android's input method picker without leaving your screen.

## Layout and Gestures

The keyboard uses a fixed **4-row layout** without a dedicated number row so typing keys stay roomy on phone screens.

### Top Bar and Floating Mode

- **Left side of top bar:** shows suggestions, shortcuts, 2FA/OTP codes, AI text buttons (when text is selected and an AI key is saved), and status messages. Swipe horizontally when more than 3 items appear.
- **Right side of top bar:** 3 fixed buttons — **Clipboard**, **Settings**, and **Floating mode**.
- **Floating mode:** fixed width at 70% of portrait screen width. Drag the **bottom handle** to move it anywhere; the last position is remembered automatically.

### Keys and Gestures

| Key / Gesture | Action |
| --- | --- |
| Tap **Shift** once | Capitalizes the next single letter |
| Double-tap **Shift** quickly | Toggles **Caps Lock** on or off |
| Slide **spacebar** left/right | Moves the cursor smoothly character by character |
| Hold **spacebar** | Opens Android's keyboard picker |
| Hold **Backspace** | Repeats deletion continuously |
| Hold period **`.`** | Opens a 2×6 quick popup: emoji (`😀 😂 😊 😭 👍 👎`) and marks (`()`, `""`, `<>`, `!`, `,`, `?`) |

!!! info "Direct Typing"
    Typing uses no auto-correct and no auto-capitalization so codes, passwords, and technical terms always match exactly what you enter.

## Ctrl Key (5 Shortcuts)

Tap **Ctrl** once to arm modifier mode for the **next single letter**. Tap **Ctrl** again to cancel.

| Combo | Function | Notes |
| --- | --- | --- |
| **Ctrl + A** | Select all | Selects everything inside the active field |
| **Ctrl + C** | Copy | Copies selection to the system clipboard and clipboard history |
| **Ctrl + X** | Cut | Cuts selection and saves it to clipboard history |
| **Ctrl + V** | Paste | Pastes from system clipboard or latest history entry |
| **Ctrl + S** | Save | Sends a save shortcut to apps that support it |

!!! warning "Ctrl Scope"
    Other combinations (such as **Ctrl + Z**) are not supported; pressing any unsupported letter cancels Ctrl mode and types the letter normally.

## Symbol Panels (3 Pages)

Tap **`?123`** to open symbols and **`ABC`** to return to letters. Tap the **`=\<`** key (showing page `1/3`, `2/3`, `3/3`) to switch pages.

### Page 1 — Numbers and Daily Punctuation

| Row | Keys |
| --- | --- |
| Row 1 | `1 2 3 4 5 6 7 8 9 0` |
| Row 2 | `@ # $ _ & - + ( ) /` |
| Row 3 | `* " ' : ; ! ?` |

### Page 2 — Navigation and Operators

| Row | Keys |
| --- | --- |
| Row 1 | `Esc`, `Tab`, `↓`, `↑`, `Home`, `End`, `Del`, `~`, `` ` ``, `^` |
| Row 2 | `% = \| \ [ ] { } < >` |
| Row 3 | `&&`, `\|\|`, `==`, `!=`, `=>`, `->`, `//` |

### Page 3 — Currency, Math, and Symbols

| Row | Keys |
| --- | --- |
| Row 1 | `Rp € £ ¥ ° • … — – →` |
| Row 2 | `× ÷ √ π ± ≠ ≤ ≥ ∞ ✓` |
| Row 3 | `✕ ½ ¼ ¾ ¹ ² ³` |

### Long-Press Actions on Symbol Keys

| Hold Key | Result |
| --- | --- |
| **`1`** through **`9`**, **`0`** | Inserts numbered prefix: `1. `, `2. `, …, `0. ` |
| **`(`**, **`[`**, **`{`**, **`<`** | Inserts matching pair with cursor placed inside |
| **`"`**, **`'`**, `` ` `` | Inserts matching quotes with cursor placed inside |
| **`$`** | Inserts `${}` with cursor placed inside |
| **`/`** | Inserts `/**/` with cursor placed inside |

## Suggestions and Shortcut Rules

Suggestions are **tap-to-insert only** (Space never expands text automatically). Suggestions stay hidden in empty password fields for privacy.

| Trigger | Min. Length | What Appears on Top Bar |
| --- | --- | --- |
| Exact manual shortcut | 1 char | Exact match (case-insensitive, supports spaces & symbols) |
| General prefix (`snip`, `mfa` contacts, manual shortcuts) | 3 chars | Exact matches first, then most recently used |
| `em` + letters (e.g. `ema`) | 3 chars | Unique email addresses from `mfa`, sorted A–Z |
| `pwd` + first character (e.g. `pwdg`) | 4 chars | Masked password (last 3 chars visible); tap to insert full value |
| `phrs` + first letter (e.g. `phrsa`) | 5 chars | Phrase title; tap to insert full recovery phrase |
| `mfa` + site name (e.g. `mfanorth`) | 3 chars | 6-digit code refreshing every 30s (add first email letter to narrow) |
| `env` folder | Manual shortcut | First 5 chars as label; tap to insert full secret value |

!!! note "Keeping `env` Private"
    Typing `env` alone does not auto-list secret values. Assign your own manual shortcut to keep entries private.

## Personal Dictionary (6 Folders)

All entries stay stored locally inside the app, organized into **6 primary folders**:

| Folder | Purpose | Minimum Rules & Storage |
| --- | --- | --- |
| `snip` | Quick replies & reusable text | Min. **7 chars**, plaintext, supports custom subfolders |
| `mfa` | 2FA/OTP & Passkey accounts | Seed min. **16 chars**, max. **3 active passkeys**, max. 3 history items |
| `pwd` | Passwords | Min. **7 chars**, encrypted, locked after save; includes built-in `pwd/12` & `pwd/24` generators |
| `env` | Secret values & keys | Min. **7 chars**, encrypted, manual shortcut, max. 3 history items |
| `phrs` | 12+ word recovery phrases | Min. **12 standard English words**, encrypted, 2-column grid view |
| `tmp` | Trash | Excluded from suggestions; auto-deleted after **3 days** |

### Dictionary Search Filters

Search with plain text or combine any of these filters:

| Filter | Example | Meaning |
| --- | --- | --- |
| `folder:` | `folder:snip` | Show entries inside a folder |
| `email:` | `email:maya@northwind.test` | Match email address |
| `domain:` / `site:` | `domain:northwind.test` | Match website domain |
| `user:` / `username:` | `user:maya` | Match username |
| `has:` | `has:totp` or `has:passkey` | Filter accounts with OTP, passkey, password, or note |
| `shortcut:` | `shortcut:hello` | Match shortcut name |
| `note:` | `note:work` | Search inside note text |

## Clipboard History

- Stores up to **25 recent items** in **temporary memory only** for **1 hour** (never written to disk).
- Displayed in a **2-column grid** with up to 200 characters of preview.
- **Tap a card** to paste the full text into the active field.
- **Tap the lightning icon** on a card to move it straight to `snip` (must be at least 7 characters and non-duplicate).

!!! info "Clipboard Privacy"
    Because history lives strictly in memory, all items vanish when the app process stops or after 1 hour passes.

## Text AI (Optional)

1. Open **Settings** → enter your own **Gemini** API key and tap **Save key**.
2. Tap **Test connection** to confirm the key responds.
3. Select text in any app (up to **1,500 characters**). Three AI buttons appear on the keyboard top bar:

| Button | Function |
| --- | --- |
| **Fix** | Corrects spelling, grammar, and punctuation |
| **ID↔EN** | Auto-detects and translates Indonesian ↔ English |
| **Formal** | Rewrites text in a polite, professional tone |

After replacing text, a one-tap **Undo** button appears if you want to restore the original wording.

## Encrypted Backup and Sync

Pick a parent folder on your device (recommended inside `Documents`). The app creates **`keyboard_backup_pgp/`** holding **4 files**:

| File | Contents | Encrypted? |
| --- | --- | --- |
| `keyboard.pgp` | Personal dictionary (`mfa`, `pwd`, `phrs`, `tmp`) and folder list | Yes |
| `env.pgp` | The `env` folder and its secret entries | Yes |
| `passkey.pgp` | Passkey credentials and custom browser allowlist | Yes |
| `snip.json` | Active quick replies inside `snip` | No |

- **Backup password rules:** 1–128 bytes with edge spaces trimmed. It can be remembered locally encrypted for auto-unlock when opening the app.
- **If the password is wrong:** sync stops immediately without altering local data or files, and the remembered password is cleared.
- **If a file is corrupt or invalid:** the bad file is ignored during merge and rewritten from safe local data. An empty local dictionary never overwrites non-empty backups.
- **Merge behavior:** `.pgp` files merge two-way by newest edit time. External `snip.json` updates overwrite only the targeted `snip` scope without touching other folders.

## Passkeys and Allowed Browsers

Available on **Android 14 or newer** protected by biometrics or your device screen lock.

- **Migrate passkeys:** inside **Device Backup**, choose **Migrate passkeys** to import passkeys from another provider and auto-link them to `mfa` entries.
- **4 built-in allowed browsers:** **Chrome**, **Chrome Dev**, **Firefox**, and **Firefox Nightly**.
- **Other browsers:** add them manually in **Settings → Passkey Browser List** (backed up in `passkey.pgp`). Built-in browsers cannot be removed.

## Permissions, Theme, and Language

| Permission / Setting | Purpose | Status |
| --- | --- | --- |
| Internet & Network state | Optional AI text actions and passkey app verification | Optional |
| Biometrics | Secures passkey creation and sign-in | Automatic |
| Light / dark theme | Follows your system theme | Automatic |
| Language | Follows **Indonesian** or **English** automatically (`id-ID` & `en-US` layouts included) | Automatic |

## Troubleshooting

- **Keyboard does not appear:** enable **Keyboard** in system input settings and select it as your default keyboard.
- **Backup password rejected:** check letter case and keep length within 1–128 bytes; local data remains untouched.
- **Backup folder unreadable:** re-select the backup folder in **Device Backup**.
- **AI buttons missing:** confirm an API key is saved, the field is not a password box, and text is selected (max 1,500 chars).
- **Passkey blocked in a browser:** add that browser in **Passkey Browser List**.
