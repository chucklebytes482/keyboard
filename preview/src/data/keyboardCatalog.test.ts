import test from 'node:test';
import assert from 'node:assert/strict';
import { KEYBOARD_FEATURES, REPO_INFO } from './keyboardCatalog.ts';
import { GUIDE_STEPS } from './guideCatalog.ts';
import {
  DEMO_CLIPS,
  DEMO_SUGGESTION_SETS,
  PERIOD_POPUP_DEFAULT_GRID,
  SYMBOLS_PAGES,
  formatSuggestionChipLines,
} from './imeDemoData.ts';

test('REPO_INFO targets valid keyboard commit SHA', () => {
  assert.equal(REPO_INFO.owner, 'chucklebytes482');
  assert.equal(REPO_INFO.repo, 'keyboard');
  assert.match(REPO_INFO.commit, /^[0-9a-f]{7,40}$/);
});

test('KEYBOARD_FEATURES metadata is consistent and excludes removed modules', () => {
  assert.equal(KEYBOARD_FEATURES.length, 16);
  const ids = new Set<string>();
  const removedPattern = /\b(SymbolUsage|SnipUsage|AutoSpacePolicy|Vxenc)\b|BackupCodec/;

  for (const feature of KEYBOARD_FEATURES) {
    assert.ok(!ids.has(feature.id), `Duplicate feature id: ${feature.id}`);
    ids.add(feature.id);
    assert.ok(feature.primaryFunction.length > 0);
    assert.ok(feature.line > 0);
    assert.ok(feature.subComponents.length > 0);

    const blob = JSON.stringify(feature);
    assert.equal(
      removedPattern.test(blob),
      false,
      `Found reference to deleted module in ${feature.id}`
    );
  }
});

test('GUIDE_STEPS stay aligned with current features and avoid emoji-frequency claims', () => {
  const featureIds = new Set(KEYBOARD_FEATURES.map((f) => f.id));
  for (const step of GUIDE_STEPS) {
    assert.ok(featureIds.has(step.featureId), `Unknown featureId in guide: ${step.featureId}`);
  }
  const periodStep = GUIDE_STEPS.find((s) => s.id === 'period-symbols');
  assert.ok(periodStep);
  assert.equal(/emoji/i.test(periodStep.summaryId + periodStep.summaryEn), false);
});

test('dialog-entry documents the env manual shortcut field editable anytime and clear-to-unlock Kata', () => {
  const entryDialog = KEYBOARD_FEATURES.find((f) => f.id === 'dialog-entry');
  assert.ok(entryDialog);
  assert.ok(entryDialog.testTags.includes('dictionary_shortcut_input'));
  const fieldsSub = entryDialog.subComponents.find((s) => s.id === 'entry-fields');
  assert.ok(fieldsSub);
  assert.match(fieldsSub.role, /env.*awal kosong.*diubah kapanpun.*Kata.*entri baru.*terkunci.*ikon kali/i);
  assert.match(fieldsSub.role, /pwd\/phrs\/mfa tidak menampilkan kolom pintasan/i);
});

test('screen-backup documents passkey migration and dialog-entry has history picker without note field', () => {
  const backup = KEYBOARD_FEATURES.find((f) => f.id === 'screen-backup');
  assert.ok(backup);
  assert.ok(backup.testTags.includes('passkey_migrate_button'));
  assert.ok(backup.subComponents.some((sub) => sub.id === 'backup-passkey-migrate'));
  const entryDialog = KEYBOARD_FEATURES.find((f) => f.id === 'dialog-entry');
  assert.ok(entryDialog);
  assert.ok(entryDialog.testTags.includes('a2f_history_dialog'));
  assert.equal(entryDialog.testTags.includes('add_note_button'), false);
});

test('ime-suggestions and ime-a2f document totp+a-z autocomplete and lazy per-page A2F decryption', () => {
  const suggestions = KEYBOARD_FEATURES.find((f) => f.id === 'ime-suggestions');
  assert.ok(suggestions);
  assert.match(suggestions.shortDesc, /totp\+huruf a–z/i);

  const a2f = KEYBOARD_FEATURES.find((f) => f.id === 'ime-a2f');
  assert.ok(a2f);
  assert.match(a2f.shortDesc, /lazy per halaman/i);
  const modelSub = a2f.subComponents.find((s) => s.id === 'a2f-chip-model');
  assert.ok(modelSub);
  assert.match(modelSub.kotlinName, /onA2fPagesVisible/);
});

test('PERIOD_POPUP_DEFAULT_GRID is static 2x6 with comma pinned at (1, 4)', () => {
  assert.equal(PERIOD_POPUP_DEFAULT_GRID.length, 2);
  assert.equal(PERIOD_POPUP_DEFAULT_GRID[0].length, 6);
  assert.equal(PERIOD_POPUP_DEFAULT_GRID[1].length, 6);
  assert.equal(PERIOD_POPUP_DEFAULT_GRID[1][4], ',');
  const flat = PERIOD_POPUP_DEFAULT_GRID.flat();
  assert.equal(new Set(flat).size, 12);
});

test('SYMBOLS_PAGES contains 3 pages and 81 distinct symbols', () => {
  assert.equal(SYMBOLS_PAGES.length, 3);
  const flat = SYMBOLS_PAGES.flat(2);
  assert.equal(flat.length, 81);
  assert.equal(new Set(flat).size, 81);
});

test('DEMO_CLIPS entries are all within 1-hour TTL', () => {
  assert.ok(DEMO_CLIPS.length > 0);
  for (const clip of DEMO_CLIPS) {
    assert.ok(clip.minsAgo < 60, `Clipboard clip ${clip.id} exceeds 60m TTL`);
  }
});

test('DEMO_SUGGESTION_SETS inserts text as-is without trailing spaces and preserves A-Z order', () => {
  for (const [presetKey, preset] of Object.entries(DEMO_SUGGESTION_SETS)) {
    for (const item of preset.items) {
      assert.equal(
        item.insert.endsWith(' '),
        false,
        `Preset ${presetKey} item "${item.insert}" should not have trailing space`
      );
    }
    const labels = preset.items.map((item) => item.insert.toLowerCase());
    const sorted = [...labels].sort((a, b) => a.localeCompare(b));
    assert.deepEqual(labels, sorted, `Preset ${presetKey} should be sorted A-Z`);
  }
  for (const item of DEMO_SUGGESTION_SETS.env.items) {
    assert.equal(Array.from(item.display).length, 5);
  }
});

test('formatSuggestionChipLines wraps short, 2-line, 3-line (~40 char), and >42 char suggestions cleanly', () => {
  assert.deepEqual(formatSuggestionChipLines('runee.fun'), ['runee.fun']);
  assert.equal(formatSuggestionChipLines('halo keyboard').length, 2);
  const fortyChars = 'console.cloud.google.com/run/api-prod-01';
  assert.equal(Array.from(fortyChars).length, 40);
  const threeLines = formatSuggestionChipLines(fortyChars);
  assert.equal(threeLines.length, 3);
  assert.equal(threeLines.some((l) => l.startsWith('…')), false);

  const longUrl = 'https://console.cloud.google.com/run/services/api-prod-01';
  const truncated = formatSuggestionChipLines(longUrl);
  assert.equal(truncated.length, 3);
  assert.ok(truncated[2].startsWith('…'));
});
