import type { FeatureCategory } from './keyboardCatalog.ts';
import type { PreviewLang } from '../components/PreviewTheme.tsx';

export interface GuideStepSpec {
  id: string;
  featureId: string;
  category: FeatureCategory;
  titleId: string;
  titleEn: string;
  summaryId: string;
  summaryEn: string;
  tipId: string;
  tipEn: string;
}

export const GUIDE_UI_STRINGS: Record<
  PreviewLang,
  {
    interactiveHint: string;
  }
> = {
  id: {
    interactiveHint: 'Ketuk atau ketik langsung di layar ponsel untuk mencoba.',
  },
  en: {
    interactiveHint: 'Tap or type directly on the phone screen to try it out.',
  },
};

export const GUIDE_STEPS: GuideStepSpec[] = [
  {
    id: 'typing-qwerty',
    featureId: 'ime-qwerty',
    category: 'ime',
    titleId: 'Mengetik & Bilah Alat Cepat',
    titleEn: 'Typing & Quick Toolbar',
    summaryId:
      'Susunan huruf datar yang nyaman dengan bilah saran pintar dan akses cepat ke papan klip serta mode melayang.',
    summaryEn:
      'Clean letter layout with a smart suggestion bar and quick access to clipboard history and floating mode.',
    tipId: 'Coba ketuk tombol huruf, ikon papan klip, atau tombol angka ?123.',
    tipEn: 'Try tapping letter keys, the clipboard icon, or the ?123 button.',
  },
  {
    id: 'trackpad-space',
    featureId: 'ime-spacebar',
    category: 'ime',
    titleId: 'Geser Spasi Jadi Trackpad',
    titleEn: 'Slide Spacebar Trackpad',
    summaryId:
      'Geser jari ke kiri atau kanan di atas tombol spasi untuk memindahkan kursor dengan tepat saat mengoreksi teks.',
    summaryEn:
      'Slide your finger left or right across the spacebar to move the cursor smoothly while editing text.',
    tipId: 'Seret tombol spasi ke kiri atau kanan di layar ponsel.',
    tipEn: 'Drag the spacebar left or right on the phone screen.',
  },
  {
    id: 'period-symbols',
    featureId: 'ime-period-popup',
    category: 'ime',
    titleId: 'Tekan Lama Titik untuk Simbol',
    titleEn: 'Long-Press Period Symbols',
    summaryId:
      'Tahan tombol titik untuk membuka kotak 16 tanda baca cepat dengan koma tetap di posisi awal.',
    summaryEn:
      'Hold the period key to open a quick 16-symbol popup grid with the comma fixed in place.',
    tipId: 'Ketuk salah satu tanda baca di popup untuk menyisipkannya.',
    tipEn: 'Tap any punctuation symbol in the popup to insert it.',
  },
  {
    id: 'symbols-pages',
    featureId: 'ime-symbols',
    category: 'ime',
    titleId: 'Simbol & Emoji 7 Halaman',
    titleEn: '7-Page Symbols & Emoji',
    summaryId:
      'Geser naik-turun untuk memilih ratusan simbol matematika, mata uang, panah, hingga emoji tanpa keluar dari papan ketik.',
    summaryEn:
      'Swipe vertically across symbols, math signs, currency, arrows, and emoji without leaving the keyboard.',
    tipId: 'Geser halaman simbol naik atau turun, atau ketuk ABC untuk kembali ke huruf.',
    tipEn: 'Swipe symbol pages up or down, or tap ABC to return to letters.',
  },
  {
    id: 'ctrl-shortcuts',
    featureId: 'ime-ctrl',
    category: 'ime',
    titleId: 'Pintasan Ctrl (A / C / X / V / S)',
    titleEn: 'Ctrl Shortcuts (A / C / X / V / S)',
    summaryId:
      'Gunakan tombol Ctrl untuk memilih semua teks, menyalin, memotong, menempel, atau menyimpan berkas dengan cepat seperti di komputer.',
    summaryEn:
      'Use the Ctrl key to select all, copy, cut, paste, or save files quickly just like on a desktop computer.',
    tipId: 'Ketuk Ctrl lalu pilih huruf A, C, X, V, atau S.',
    tipEn: 'Tap Ctrl then press A, C, X, V, or S.',
  },
  {
    id: 'otp-suggestions',
    featureId: 'ime-a2f',
    category: 'ime',
    titleId: 'Kode OTP Langsung di Saran',
    titleEn: 'Live OTP in Suggestions',
    summaryId:
      'Isi kode verifikasi dua langkah langsung dari bilah saran tanpa perlu membuka aplikasi pengautentikasi lain.',
    summaryEn:
      'Fill 6-digit two-factor verification codes directly from the suggestion bar without switching apps.',
    tipId: 'Ketik kata kunci akun lalu ketuk chip kode OTP 6 digit di bilah atas.',
    tipEn: 'Type an account shortcut then tap the 6-digit OTP chip at the top.',
  },
  {
    id: 'clipboard-snip',
    featureId: 'ime-clipboard',
    category: 'ime',
    titleId: 'Papan Klip & Simpan ke Snip',
    titleEn: 'Clipboard & Save to Snip',
    summaryId:
      'Temukan riwayat teks yang baru disalin dan ubah menjadi pintasan tetap agar siap dipakai ulang kapan saja.',
    summaryEn:
      'Browse recently copied items and convert any entry into a permanent reusable snippet.',
    tipId: 'Ketuk ubin klip untuk menempel, atau ikon petir untuk menyimpan ke snip.',
    tipEn: 'Tap a clip tile to paste it, or the bolt icon to save as a snippet.',
  },
  {
    id: 'dictionary-backup',
    featureId: 'screen-dictionary',
    category: 'screen',
    titleId: 'Kamus Pribadi & Cadangan',
    titleEn: 'Personal Dictionary & Backup',
    summaryId:
      'Atur folder pintasan kata, generator kata sandi massal, dan cadangan terenkripsi yang tersimpan rapi di perangkat Anda.',
    summaryEn:
      'Organize text shortcut folders, bulk password generator, and encrypted local backups right on your device.',
    tipId: 'Telusuri folder kamus, pilih entri, atau buka menu pengaturan dari layar utama.',
    tipEn: 'Browse dictionary folders, select entries, or try the main screens.',
  },
  {
    id: 'ai-text-actions',
    featureId: 'ime-ai-actions',
    titleId: 'Aksi AI Teks pada Sorotan',
    titleEn: 'AI Text Actions on Selection',
    summaryId: 'Sorot teks untuk Fix, ID↔EN, atau Formal bila API key Gemini tersimpan; hasil bisa di-Undo.',
    summaryEn: 'Select text for Fix, ID↔EN, or Formal when a Gemini API key is saved; results can be undone.',
    tipId: 'Atur API key di blok AI Teks pada Setelan.',
    tipEn: 'Set the API key in the AI Text block in Settings.',
  },
];
