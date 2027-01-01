// Pool data publik ringan & 100% offline:
// - Nama & kutipan bergaya @faker-js/faker + fabel domain publik
// - Domain & email reservasi IANA RFC 2606 / RFC 6761 (.test)
// - Nilai env non-acak aman terhadap secret scanner

export function pickOne<T>(items: readonly T[]): T {
  return items[Math.floor(Math.random() * items.length)];
}

export const MFA_ACCOUNTS = [
  { site: 'docs.northwind.test', email: 'siti@northwind.test', shortcut: 'totpnorths', code: '492 817' },
  { site: 'mail.acme.test', email: 'budi@acme.test', shortcut: 'totpacmeb', code: '730 154' },
  { site: 'atlas.harbor.test', email: 'maya@harbor.test', shortcut: 'totpatlasm', code: '618 293' },
  { site: 'board.northwind.test', email: 'alex@northwind.test', shortcut: 'totpboarda', code: '845 062' },
] as const;

export const SNIP_TEXTS = [
  'Terima kasih, catatan sudah saya terima dan segera saya tinjau.',
  'Bagian pertama sudah selesai; lanjutkan ke bab berikutnya besok pagi.',
  'Ringkasan mingguan tersimpan rapi di folder dokumen lokal.',
  'Jadwal diskusi dipindah ke pukul 10.00 WIB di kanal tim.',
] as const;

export const SNIP_URLS = [
  'docs.northwind.test/guide',
  'atlas.harbor.test/notes',
  'status.acme.test/summary',
] as const;

export const ENV_DEMO_VALUES = [
  'API_KEY_PROD=invalid_local_preview_value',
  'SYNC_KEY_STAGE=invalid_stage_preview_value',
  'WEBHOOK_SECRET=invalid_demo_only_value',
] as const;
