---
nama: Keyboard
ringkas: A light Android keyboard with a Ctrl key, clipboard history, a personal dictionary, OTP codes, and encrypted local backup.
ikon: ikon.png
urutan: 1
---

# Keyboard Guide

Personal text shortcuts, passwords, and two-factor codes straight from the suggestion bar, plus offline encrypted backup.

## Turn it on

1. Open the **Keyboard** app and go to **Settings**.
2. Enable **Keyboard** in Android *Language & input*, then select it as the default keyboard.
3. Test it in the test box on the Settings screen.

## Personal dictionary

- Six main folders: `snip` (text shortcuts), `pwd` (passwords), `mfa` (two-factor codes), `env` (secret values), `phrs` (phrases), `tmp` (trash, auto-deleted after 3 days).
- Suggestions appear after typing 3 characters; tap one to insert the full text. `env` only shows via its manual shortcut.
- Search entries with free text or shortcuts such as `folder:mfa domain:google`.
- In `pwd`, the shuffle icon generates ready-made passwords in the `12` and `24` subfolders.
- Copied text stays in the clipboard for 1 hour; tap a card to paste, the bolt icon to save it to `snip`.

## Quick keys

- Tap **Ctrl** once: A select all, C copy, X cut, V paste, S save.
- `?123` opens the symbol panel; slide **Space** to move the cursor; hold **Delete** to delete repeatedly.
- Selected text can be fixed/translated via **Fix**, **ID↔EN**, **Formal** once a Gemini key is set in Settings.

## Device backup

1. **Settings → Device Backup**, pick a folder, enter the backup password, tap **Open & sync**.
2. The four backup files (`keyboard.pgp`, `env.pgp`, `passkey.pgp`, `snip.json`) sync automatically whenever the app opens.
3. Restore elsewhere: copy the four files into the chosen folder and enter the same password.

## Troubleshooting

- Wrong password: check letter case; local data is kept.
- Folder unreadable: pick the backup folder again in Settings.
- Keyboard missing: make sure it is enabled and selected as the default keyboard.
