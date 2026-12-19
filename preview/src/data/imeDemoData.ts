export const QWERTY_ROW_1 = ['q', 'w', 'e', 'r', 't', 'y', 'u', 'i', 'o', 'p'];
export const QWERTY_ROW_2 = ['a', 's', 'd', 'f', 'g', 'h', 'j', 'k', 'l'];
export const QWERTY_ROW_3 = ['z', 'x', 'c', 'v', 'b', 'n', 'm'];

export const PERIOD_POPUP_DEFAULT_GRID: string[][] = [
  ['&', '%', '+', '"', '-', ':', "'", '@'],
  [';', '/', '(', ')', '#', '!', ',', '?'],
];

export const SYMBOLS_PAGES: string[][][] = [
  [
    ['1', '2', '3', '4', '5', '6', '7', '8', '9', '0'],
    ['@', '#', '$', '_', '&', '-', '+', '(', ')', '/'],
    ['*', '"', "'", ':', ';', '!', '?', ','],
  ],
  [
    ['%', '=', '~', '`', '|', '\\', '√', 'π', '÷', '×'],
    ['Rp', '€', '£', '¥', '¢', '₹', '₩', '₽', '฿', '₱'],
    ['^', '°', '[', ']', '{', '}', '<', '>', '©', '®'],
  ],
  [
    ['±', '≠', '≈', '≤', '≥', '∞', '∑', '∏', '∫', '∂'],
    ['α', 'β', 'γ', 'θ', 'λ', 'µ', 'σ', 'Ω', '‰', '№'],
    ['™', '¶', '•', '∆', '…', '—', '–', '·', '¡', '¿'],
  ],
  [
    ['½', '¼', '¾', '⅓', '⅔', '⅛', '⅜', '⅝', '⅞', '⅕'],
    ['⁰', '¹', '²', '³', '⁴', '⁵', '⁶', '⁷', '⁸', '⁹'],
    ['₀', '₁', '₂', '₃', '₄', '₅', '₆', '₇', '₈', '₉'],
  ],
  [
    ['←', '→', '↑', '↓', '↔', '↕', '↖', '↗', '↘', '↙'],
    ['✓', '✕', '◦', '§', '★', '☆', '◆', '◇', '■', '□'],
    ['▲', '▼', '◀', '▶', '●', '○', '♠', '♥', '♦', '♣'],
  ],
  [
    ['😀', '😂', '🤣', '😊', '😍', '🥰', '😘', '😎', '🤩', '🥳'],
    ['😅', '😉', '😌', '🤔', '🤨', '😐', '🥺', '🙄', '😬', '😮'],
    ['😢', '😭', '😤', '😡', '😱', '😴', '🤗', '🤧', '🥵', '🥶'],
  ],
  [
    ['👍', '👎', '👏', '🙌', '🙏', '🤝', '👌', '✌️', '🤞', '💪'],
    ['❤️', '💛', '💚', '💙', '💯', '👀', '💀', '🤯', '🚀', '☕'],
    ['🔥', '✨', '⭐', '🎉', '🎊', '✅', '❌', '⚠️', '💡', '📌'],
  ],
];

export const DEMO_CLIPS = [
  { id: 'c1', text: 'https://github.com/chucklebytes482/keyboard', chars: 43, minsAgo: 4 },
  { id: 'c2', text: 'Halo, berkas cadangan sudah tersinkron dengan aman.', chars: 51, minsAgo: 18 },
  { id: 'c3', text: 'runee.fun.keyboard', chars: 18, minsAgo: 35 },
  { id: 'c4', text: 'v1.0.48-arm64-v8a-release.apk', chars: 29, minsAgo: 49 },
];

export interface DemoSuggestionItem {
  display: string;
  insert: string;
  isFolder?: boolean;
  activatesA2f?: boolean;
}

export const DEMO_SUGGESTION_SETS: Record<
  string,
  { label: string; items: DemoSuggestionItem[] }
> = {
  kata: {
    label: 'Ketik ≥3 huruf ("key", A–Z)',
    items: [
      {
        display: 'console.cloud.google.com/run/services/api-prod-01',
        insert: 'console.cloud.google.com/run/services/api-prod-01',
      },
      {
        display: 'https://www.dc.console.alibabacloud.com',
        insert: 'https://www.dc.console.alibabacloud.com',
      },
      {
        display: 'Kamus pribadi aktif di perangkat',
        insert: 'Kamus pribadi aktif di perangkat',
      },
      {
        display: 'Keyboard ringkas dengan tombol Ctrl',
        insert: 'Keyboard ringkas dengan tombol Ctrl',
      },
      {
        display: 'Kota Jakarta Selatan 12190',
        insert: 'Kota Jakarta Selatan 12190',
      },
      {
        display: 'Selamat pagi, semoga harimu menyenangkan!',
        insert: 'Selamat pagi, semoga harimu menyenangkan!',
      },
    ],
  },
  pwd: {
    label: 'Pintasan pwd ("pwda")',
    items: [
      { display: '…94!', insert: 'Akrt728194!', isFolder: true },
      { display: '…80!', insert: 'Amns294680!', isFolder: true },
      { display: '…12!', insert: 'Apln503812!', isFolder: true },
    ],
  },
  num: {
    label: 'Pintasan num ("num6")',
    items: [
      { display: '0812…8426', insert: '081234568426', isFolder: true },
      { display: '0857…0196', insert: '085711220196', isFolder: true },
      { display: '0896…7706', insert: '089644107706', isFolder: true },
    ],
  },
  env: {
    label: 'Pintasan env ("enva")',
    items: [
      { display: 'API_K', insert: 'API_KEY_PROD=demo-secret-01', isFolder: true },
      { display: 'APP_U', insert: 'APP_URL=https://runee.fun/keyboard/', isFolder: true },
      { display: 'AUTH_', insert: 'AUTH_TOKEN_DEV=local-token', isFolder: true },
    ],
  },
  totp: {
    label: 'Pelengkapan totp ("totpg", totp+a–z)',
    items: [
      { display: 'totpgemini', insert: 'totpgemini', activatesA2f: true },
      { display: 'totpgithub', insert: 'totpgithub', activatesA2f: true },
      { display: 'totpgitlab', insert: 'totpgitlab', activatesA2f: true },
      { display: 'totpgoogle', insert: 'totpgoogle', activatesA2f: true },
    ],
  },
};

export function splitTwoSuggestionLines(text: string, lineLimit: number): string[] {
  const chars = Array.from(text);
  const length = chars.length;
  if (length <= 1) return [text];
  const mid = length / 2;
  let bestSpaceIdx = -1;
  let bestSpaceDist = Infinity;
  for (let i = 0; i < length; i++) {
    if (/\s/.test(chars[i])) {
      const leftLen = i;
      const rightLen = length - i - 1;
      if (leftLen >= 1 && leftLen <= lineLimit && rightLen >= 1 && rightLen <= lineLimit) {
        const dist = Math.abs(leftLen - mid);
        if (dist < bestSpaceDist) {
          bestSpaceDist = dist;
          bestSpaceIdx = i;
        }
      }
    }
  }
  if (bestSpaceIdx > 0) {
    const l1 = chars.slice(0, bestSpaceIdx).join('').trimEnd();
    const l2 = chars.slice(bestSpaceIdx + 1).join('').trimStart();
    if (l1 && l2) return [l1, l2];
  }
  const minSplit = Math.max(1, length - lineLimit);
  const maxSplit = Math.min(lineLimit, length - 1);
  let bestSep = -1;
  let bestScore = Infinity;
  for (let i = 0; i < length; i++) {
    const ch = chars[i];
    const cand = ch === '@' || ch === '/' || ch === '.' ? i : ch === '-' || ch === '_' || ch === ':' ? i + 1 : -1;
    if (cand >= minSplit && cand <= maxSplit && cand >= 1 && cand < length) {
      const pen = ch === '@' || ch === '/' ? 0 : ch === '.' ? 0.75 : 1.25;
      const score = Math.abs(cand - mid) + pen;
      if (score < bestScore) {
        bestScore = score;
        bestSep = cand;
      }
    }
  }
  const splitAt = bestSep >= minSplit && bestSep <= maxSplit ? bestSep : Math.floor((length + 1) / 2);
  const l1 = chars.slice(0, splitAt).join('').trimEnd() || chars.slice(0, splitAt).join('');
  const l2 = chars.slice(splitAt).join('').trimStart() || chars.slice(splitAt).join('');
  return [l1, l2];
}

export function formatSuggestionChipLines(text: string, maxCharsPerLine = 14, singleLineMax = 10): string[] {
  const chars = Array.from(text);
  const length = chars.length;
  if (length <= singleLineMax) return [text];
  if (length <= maxCharsPerLine * 2) return splitTwoSuggestionLines(text, maxCharsPerLine);
  if (length <= maxCharsPerLine * 3) {
    const spaces: number[] = [];
    for (let i = 0; i < length; i++) if (/\s/.test(chars[i])) spaces.push(i);
    if (spaces.length >= 2) {
      const target = (length - 2) / 3;
      let bestTriple: string[] | null = null;
      let bestScore = Infinity;
      for (let i = 0; i < spaces.length - 1; i++) {
        const s1 = spaces[i];
        if (s1 < 1 || s1 > maxCharsPerLine) continue;
        for (let j = i + 1; j < spaces.length; j++) {
          const s2 = spaces[j];
          const len2 = s2 - s1 - 1;
          const len3 = length - s2 - 1;
          if (len2 < 1 || len2 > maxCharsPerLine || len3 < 1 || len3 > maxCharsPerLine) continue;
          const l1 = chars.slice(0, s1).join('').trimEnd();
          const l2 = chars.slice(s1 + 1, s2).join('').trim();
          const l3 = chars.slice(s2 + 1).join('').trimStart();
          if (!l1 || !l2 || !l3) continue;
          const c1 = Array.from(l1).length;
          const c2 = Array.from(l2).length;
          const c3 = Array.from(l3).length;
          if (c1 > maxCharsPerLine || c2 > maxCharsPerLine || c3 > maxCharsPerLine) continue;
          const score = Math.abs(c1 - target) + Math.abs(c2 - target) + Math.abs(c3 - target);
          if (score < bestScore) {
            bestScore = score;
            bestTriple = [l1, l2, l3];
          }
        }
      }
      if (bestTriple) return bestTriple;
    }
    const minFirst = Math.max(1, length - maxCharsPerLine * 2);
    const maxFirst = Math.min(maxCharsPerLine, length - 2);
    const targetFirst = length / 3;
    let bestSplit = -1;
    let bestConsume = false;
    let bestScore = Infinity;
    for (let i = 0; i < length; i++) {
      const ch = chars[i];
      if (/\s/.test(ch)) {
        const restLen = length - i - 1;
        if (i >= 1 && i <= maxCharsPerLine && restLen >= 2 && restLen <= maxCharsPerLine * 2) {
          const score = Math.abs(i - targetFirst);
          if (score < bestScore) {
            bestScore = score;
            bestSplit = i;
            bestConsume = true;
          }
        }
      } else {
        const cand = ch === '@' || ch === '/' || ch === '.' ? i : ch === '-' || ch === '_' || ch === ':' ? i + 1 : -1;
        if (cand >= minFirst && cand <= maxFirst && cand >= 1 && cand < length - 1) {
          const pen = ch === '@' || ch === '/' ? 0.25 : ch === '.' ? 0.75 : 1.25;
          const score = Math.abs(cand - targetFirst) + pen;
          if (score < bestScore) {
            bestScore = score;
            bestSplit = cand;
            bestConsume = false;
          }
        }
      }
    }
    if (bestSplit > 0) {
      const l1 = chars.slice(0, bestSplit).join('').trimEnd();
      const rest = chars.slice(bestSplit + (bestConsume ? 1 : 0)).join('').trimStart();
      if (l1 && rest) {
        if (Array.from(rest).length <= maxCharsPerLine) return [l1, rest];
        if (Array.from(rest).length <= maxCharsPerLine * 2) return [l1, ...splitTwoSuggestionLines(rest, maxCharsPerLine)];
      }
    }
    const firstLen = Math.floor((length + 2) / 3);
    const l1 = chars.slice(0, firstLen).join('').trimEnd() || chars.slice(0, firstLen).join('');
    const rest = chars.slice(firstLen).join('').trimStart() || chars.slice(firstLen).join('');
    return Array.from(rest).length <= maxCharsPerLine ? [l1, rest] : [l1, ...splitTwoSuggestionLines(rest, maxCharsPerLine)];
  }
  const h1 = chars.slice(0, maxCharsPerLine).join('').trimEnd() || chars.slice(0, maxCharsPerLine).join('');
  const after1 = Array.from(chars.slice(maxCharsPerLine).join('').trimStart() || chars.slice(maxCharsPerLine).join(''));
  const h2 = after1.slice(0, maxCharsPerLine).join('').trimEnd() || after1.slice(0, maxCharsPerLine).join('');
  const tailCount = Math.max(3, maxCharsPerLine - 1);
  const last = chars.slice(-tailCount).join('').trimStart() || chars.slice(-tailCount).join('');
  return [h1, h2, `…${last}`];
}
