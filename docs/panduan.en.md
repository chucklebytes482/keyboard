---
nama: Keyboard
ringkas: A light Android keyboard with a Ctrl key, clipboard history, a personal dictionary, and backup to a folder you choose.
ikon: ikon.png
urutan: 1
---

# Keyboard Guide

Keyboard is a light, fast Android keyboard. It has a Ctrl key on the bottom row, clipboard history, a personal dictionary, and a backup of your dictionary to your device.

## Turn on Keyboard

1. Open the Keyboard app and go to Settings.
2. Enable Keyboard in your Android language and input settings, then switch it on.
3. Go back to the app and choose Keyboard as your default keyboard.
4. Try typing in the test field in Settings.

## Personal dictionary

- Seven main folders always appear at the top: snip, pwd, phrs, num, totp, env, and tmp. Main folders cannot be renamed or deleted.
- The pwd and snip folders can have subfolders. Open pwd or snip, tap Subfolder, then enter a name. Long-press entries to select them, tap the move icon, then pick a target folder: another subfolder or back to the main folder. Entries in a subfolder show when that subfolder is open and during search.
- Subfolders can be renamed from the menu on their card. Deleting a subfolder moves its entries to tmp, where the subfolder appears as a card. Tap the card to see its entries. When restored, entries return to the same subfolder in their main folder (pwd or snip), and the subfolder is recreated.
- The buttons on the folder row are icon-only. The open-folder icon creates a subfolder (in pwd and snip), the + icon adds a word, and the shuffle icon (pwd only) opens the password generator.
- Password generator: open pwd, tap the shuffle icon, then pick a length from 10 to 15 and a target folder. The target can only be a subfolder of pwd. If you have no pwd subfolder yet, the dialog asks you to create one first. Save becomes available once a target folder is picked. Each batch makes 26 passwords: first letter A to Z, random lowercase letters, one random digit, and one symbol from ! - _. Passwords that already exist in the target folder are skipped, and the result shows how many were saved and skipped.
- Deleting an entry moves it to tmp. You can restore it from there. Entries in tmp are deleted automatically 7 days after they arrive.
- Word suggestions appear after you type at least 3 characters.
- Suggestions up to 15 characters show on one line. Suggestions longer than 20 characters show the first 10 characters on the first line, then … and the last 8 characters on the second line. The inserted text is always complete.

**Shortcuts** are short typed prefixes that bring up an entry in the suggestion bar:

- Passwords in the pwd folder: type pwd, then the first letter of the entry. Entries that start with the same letter share the shortcut.
- Numbers in the num folder: type num to see all numbers. Type num and the last digit of a number (e.g. num6) to filter numbers ending in 6. New numbers need at least 10 digits.
- Credentials in the env folder: type env, then the site's main domain, then the first letter of the email. Example: envgithubb for an email starting with b on github.com. Type env alone to see all credentials.
- Accounts in the totp folder: the same pattern, starting with totp. Type totp and the domain (e.g. totpgoogle) for all accounts on that domain. Add the first letter of the email (e.g. totpgooglea) for one account.

Shortcuts do not replace text automatically. The entry appears in the suggestion bar, and you tap it to insert it. Passwords and credentials do not show up when the field is empty.

## Clipboard

Text you copy is kept in the Clipboard panel. The history lives in memory only. It is not cleared when the app closes, and it is removed automatically 2 hours after the text was copied. It is lost if Android stops the keyboard's process, for example when the phone is low on memory.

## Ctrl key

1. Tap Ctrl once. Ctrl is active for one key combination.
2. Tap one letter:
   - A: select all
   - C: copy
   - X: cut
   - V: paste
3. Ctrl turns off automatically after one letter, Delete, Space, or Enter. Tap Ctrl again to turn it off right away.

## Symbols

Tap ?123 to open the symbol panel. It has numbers and symbols.

By default, tapping a symbol keeps the symbol panel open, so you can type several symbols in a row. The keyboard returns to letters when you press Space. Tap ABC to go back to letters at any time. The lock key at the start of the third row of the symbol panel keeps the panel open when Space is pressed. Tap the lock again to unlock it.

Slide the Space key left or right to move the cursor. Tap Space twice after a word to insert a period and a space (". "). The bottom-row key is a comma. Hold Delete to keep deleting.

## Floating mode

Tap the floating mode icon in the top bar. The keyboard gets smaller and can be moved anywhere on the screen. Drag its handle to change its position.

## Device backup

The backup stores your personal dictionary and A2F accounts in one encrypted file. The backup works entirely on your device.

1. Open Settings, then Device backup.
2. Choose a folder in your device storage. Keyboard creates a subfolder named keyboard_backup_vxenc inside it.
3. Enter your backup password, then tap Open and sync.

The backup file is named keyboard.vxenc. To restore on another device, put that file in the same folder, choose that folder, and enter the same password.

- Entries on the device are merged with the file. Local entries that are not in the file are kept.
- Automatic sync runs while the backup is open. Tap Lock backup to stop it.
- Spaces at the start and end of the password are ignored. Spaces in the middle are kept.
- Store your backup password somewhere safe. Without it, the backup file cannot be opened.

## Backup file format

The file keyboard.vxenc uses the VXENC format. Inside it is your dictionary and A2F account data in JSON format, and all of it is encrypted with your backup password.

After opening, Keyboard checks the data structure: the format name, the folder list, and the rules for each entry, including that no entry may appear twice. A file that does not match is rejected, even when the password is correct. The VXENC format itself only confirms that the password is correct and the file is intact.

## VXENC file

The VXENC file menu in Settings can encrypt, decrypt, and change the password of a VXENC file on your device. Files are not sent anywhere.

1. Open Settings, then tap VXENC file.
2. Choose a mode at the top: Encrypt, Decrypt, or Change password.
3. Tap Choose file, then enter the password for that mode.
4. Tap the button at the bottom, then choose where to save the result.

- Encrypt: a plain file becomes a VXENC file. A new password needs at least 8 characters.
- Decrypt: a VXENC file becomes a plain file. The password must match the one used to encrypt it.
- Change password: the VXENC file is opened with the current password, then saved as a new file with the new password. The original file is not changed.
- The result is checked again after saving. If it does not match, Keyboard shows an error and the file is not treated as saved.
- Files are limited to 16 MiB. The password and file contents are not kept after the screen is closed.

## If something goes wrong

- **"Wrong password or damaged file"**: check the password again, including uppercase and lowercase letters.
- **"Folder cannot be read"**: choose the backup folder again in Settings.
- **Keyboard does not appear**: make sure Keyboard is enabled and selected as your default keyboard.
