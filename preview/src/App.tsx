import React, { useEffect, useMemo, useState } from 'react';
import { BatteryFull, CellSignalFull as Signal, MagnifyingGlass as Search, WifiHigh as Wifi, X } from '@phosphor-icons/react';
import {
  FeatureCategory,
  KEYBOARD_FEATURES,
  KeyboardFeatureSpec,
  REPO_INFO,
  RelatedLogicRef,
  SubComponentRef,
} from './data/keyboardCatalog';
import { AppScreenPreview } from './components/AppScreenPreviews';
import { ImePreview } from './components/ImePreviews';
import { InspectorPanel } from './components/InspectorPanel';
import { GuideView } from './components/GuideView';
import { PreviewLang, getAndroidPalette } from './components/PreviewTheme';
import { copyToClipboard } from './utils/clipboard';

const detectSystemTheme = (): boolean =>
  typeof window !== 'undefined' &&
  Boolean(window.matchMedia?.('(prefers-color-scheme: dark)').matches);

const detectSystemLang = (): PreviewLang => {
  if (typeof navigator === 'undefined') return 'en';
  const raw = (navigator.languages?.[0] ?? navigator.language ?? '').toLowerCase();
  return raw === 'id' ||
    raw.startsWith('id-') ||
    raw === 'in' ||
    raw.startsWith('in-')
    ? 'id'
    : 'en';
};

// Mode dari chip dok Inspect (plan/stddev/06-ui.md §11): sorot dari
// chip, tema & bahasa otomatis diteruskan Inspect dari sistem perangkat.
// Di luar Inspect (browser desktop) semuanya jatuh ke deteksi sistem.
type InspectModes = {
  highlight?: boolean;
  dark?: boolean;
  language?: PreviewLang;
};

const readInspectModes = (): InspectModes => {
  try {
    return JSON.parse(localStorage.getItem('inspect-modes') ?? '{}') as InspectModes;
  } catch {
    return {};
  }
};

export default function App() {
  const [systemDark, setSystemDark] = useState<boolean>(detectSystemTheme);
  const [systemLang, setSystemLang] = useState<PreviewLang>(detectSystemLang);
  const [inspectModes, setInspectModes] = useState<InspectModes>(readInspectModes);
  const darkTheme = inspectModes.dark ?? systemDark;
  const lang = inspectModes.language ?? systemLang;
  const highlight = inspectModes.highlight !== false;
  const [categoryFilter, setCategoryFilter] = useState<FeatureCategory | 'all'>('all');
  const [searchQuery, setSearchQuery] = useState('');
  const [selectedFeatureId, setSelectedFeatureId] = useState<string>(KEYBOARD_FEATURES[0].id);
  const [selectedSub, setSelectedSub] = useState<SubComponentRef | null>(null);
  const [selectedLogic, setSelectedLogic] = useState<RelatedLogicRef | null>(null);
  const [note, setNote] = useState('');
  const [copiedPrompt, setCopiedPrompt] = useState(false);
  const [manualPromptText, setManualPromptText] = useState<string | null>(null);
  const [mobilePane, setMobilePane] = useState<'catalog' | 'preview' | 'inspector'>('preview');

  // Geser kiri/kanan untuk pindah tab Katalog | Pratinjau | Inspektor
  // di layar sempit; ambang 60px dan dominan horizontal agar tidak
  // bentrok dengan gulir vertikal, ketikan, atau geser elemen dalam.
  const paneOrder = ['catalog', 'preview', 'inspector'] as const;
  const touchStart = React.useRef<{ x: number; y: number } | null>(null);
  const handleTouchStart = (e: React.TouchEvent) => {
    const target = e.target as HTMLElement;
    if (target.closest('input, textarea, select, [data-no-swipe]')) {
      touchStart.current = null;
      return;
    }
    const t = e.touches[0];
    touchStart.current = { x: t.clientX, y: t.clientY };
  };
  const handleTouchEnd = (e: React.TouchEvent) => {
    const start = touchStart.current;
    touchStart.current = null;
    if (!start || window.innerWidth >= 1024) return;
    const t = e.changedTouches[0];
    const dx = t.clientX - start.x;
    const dy = t.clientY - start.y;
    if (Math.abs(dx) < 60 || Math.abs(dx) < Math.abs(dy) * 1.5) return;
    const idx = paneOrder.indexOf(mobilePane);
    const next = paneOrder[idx + (dx < 0 ? 1 : -1)];
    if (next) setMobilePane(next);
  };

  useEffect(() => {
    const mq = window.matchMedia?.('(prefers-color-scheme: dark)');
    if (!mq) return;
    const onThemeChange = (e: MediaQueryListEvent) => setSystemDark(e.matches);
    mq.addEventListener('change', onThemeChange);
    return () => mq.removeEventListener('change', onThemeChange);
  }, []);

  useEffect(() => {
    const onLangChange = () => setSystemLang(detectSystemLang());
    window.addEventListener('languagechange', onLangChange);
    return () => window.removeEventListener('languagechange', onLangChange);
  }, []);

  useEffect(() => {
    document.documentElement.classList.toggle('dark', darkTheme);
  }, [darkTheme]);

  useEffect(() => {
    const onInspectModes = (e: Event) =>
      setInspectModes((e as CustomEvent<InspectModes>).detail ?? {});
    window.addEventListener('inspect-modes', onInspectModes);
    return () => window.removeEventListener('inspect-modes', onInspectModes);
  }, []);

  const filteredFeatures = useMemo(() => {
    const q = searchQuery.trim().toLowerCase();
    return KEYBOARD_FEATURES.filter((f) => {
      if (categoryFilter !== 'all' && f.category !== categoryFilter) return false;
      if (!q) return true;
      const haystack = [
        f.titleId,
        f.titleEn,
        f.primaryFunction,
        f.filePath,
        f.shortDesc,
        ...f.testTags,
        ...f.subComponents.flatMap((s) => [s.label, s.kotlinName, s.testTag ?? '']),
        ...f.relatedLogic.map((l) => l.kotlinName),
      ]
        .join(' ')
        .toLowerCase();
      return haystack.includes(q);
    });
  }, [categoryFilter, searchQuery]);

  const activeFeature: KeyboardFeatureSpec = useMemo(
    () => KEYBOARD_FEATURES.find((f) => f.id === selectedFeatureId) ?? KEYBOARD_FEATURES[0],
    [selectedFeatureId]
  );

  const androidPalette = useMemo(() => getAndroidPalette(darkTheme), [darkTheme]);

  const handleSelectFeature = (id: string) => {
    setSelectedFeatureId(id);
    setSelectedSub(null);
    setSelectedLogic(null);
    setMobilePane('preview');
  };

  const handleSelectSubById = (subId: string) => {
    const found = activeFeature.subComponents.find((s) => s.id === subId) ?? null;
    setSelectedLogic(null);
    setSelectedSub(found);
  };

  const buildPromptText = () => {
    const f = activeFeature;
    const title = lang === 'id' ? f.titleId : f.titleEn;
    const focus = selectedLogic
      ? `\n- Fokus terpilih: \`${selectedLogic.kotlinName}\` (\`${REPO_INFO.sourcePrefix}${selectedLogic.filePath}:${selectedLogic.line}\`)`
      : selectedSub
        ? `\n- Fokus terpilih: **${selectedSub.label}** — \`${selectedSub.kotlinName}\` (\`${REPO_INFO.sourcePrefix}${selectedSub.filePath}:${selectedSub.line}\`)`
        : '';
    const lines = [
      `# Prompt perbaikan UI — ${title}`,
      '',
      '## Target',
      '',
      `- Repo: \`${REPO_INFO.owner}/${REPO_INFO.repo}\``,
      `- Paket aplikasi: \`${REPO_INFO.packageName}\``,
      `- ID katalog: \`${f.id}\``,
      `- Kategori: \`${f.category}\``,
      `- Path utama: \`${REPO_INFO.sourcePrefix}${f.filePath}:${f.line}\``,
      `- Fungsi/composable utama: \`${f.primaryFunction}\`` + focus,
      '',
      '## Keadaan UI saat ini',
      '',
      f.shortDesc,
    ];
    if (f.subComponents.length) {
      lines.push('', '## Subkomponen', '');
      for (const s of f.subComponents) {
        lines.push(`- **${s.label}** — \`${s.kotlinName}\` (\`${REPO_INFO.sourcePrefix}${s.filePath}:${s.line}\`)`);
        lines.push(`  - Peran: ${s.role}`);
        if (s.testTag) lines.push(`  - Test tag: \`${s.testTag}\``);
      }
    }
    if (f.relatedLogic.length) {
      lines.push('', '## Logika terkait', '');
      for (const r of f.relatedLogic) {
        lines.push(`- \`${r.kotlinName}\` (\`${REPO_INFO.sourcePrefix}${r.filePath}:${r.line}\`)`);
        lines.push(`  - Catatan: ${r.note}`);
      }
    }
    if (f.testTags.length) lines.push('', '## Test tag', '', ...f.testTags.map((x) => `- \`${x}\``));
    lines.push(
      '',
      '## Permintaan perbaikan',
      '',
      note.trim() || '[Tulis perubahan UI yang diinginkan di sini.]',
      '',
      '## Batasan pengerjaan',
      '',
      '- Baca kode pada path utama, subkomponen, dan logika terkait sebelum mengubah.',
      '- Pertahankan perilaku yang tidak diminta berubah, tema terang/gelap, teks ID/EN, aksesibilitas, dan test tag.',
      '- Perbarui katalog preview dan panduan bila tampilan berubah; verifikasi dengan uji terkait.',
    );
    return lines.join('\n');
  };

  const handleCopyPrompt = async () => {
    const text = buildPromptText();
    const ok = await copyToClipboard(text);
    if (ok) {
      setCopiedPrompt(true);
      window.setTimeout(() => setCopiedPrompt(false), 1600);
    } else {
      setManualPromptText(text);
    }
  };

  const categories: { id: FeatureCategory | 'all'; label: string }[] = [
    { id: 'all', label: lang === 'id' ? 'Semua' : 'All' },
    { id: 'ime', label: 'IME' },
    { id: 'screen', label: lang === 'id' ? 'Layar' : 'Screens' },
    { id: 'dialog', label: 'Dialog' },
  ];

  const categoryLabel = (cat: FeatureCategory) => {
    if (cat === 'ime') return 'IME';
    if (cat === 'screen') return lang === 'id' ? 'Layar' : 'Screen';
    return 'Dialog';
  };

  const isGuideMode =
    typeof window !== 'undefined' &&
    new URLSearchParams(window.location.search).get('guide') === '1';

  if (isGuideMode) {
    return <GuideView darkTheme={darkTheme} lang={lang} />;
  }

  return (
    <div
      className="h-dvh flex flex-col bg-[var(--studio-bg)] text-[var(--studio-text)] overflow-hidden"
      onTouchStart={handleTouchStart}
      onTouchEnd={handleTouchEnd}
    >
      {/* Mobile Pane Switcher */}
      <div className="lg:hidden grid grid-cols-3 border-b border-[var(--studio-border)] bg-[var(--studio-surface)] shrink-0">
        {(
          [
            { id: 'catalog', label: lang === 'id' ? 'Katalog' : 'Catalog' },
            { id: 'preview', label: lang === 'id' ? 'Pratinjau' : 'Preview' },
            { id: 'inspector', label: lang === 'id' ? 'Inspektor' : 'Inspector' },
          ] as const
        ).map((tab) => (
          <button
            key={tab.id}
            type="button"
            onClick={() => setMobilePane(tab.id)}
            className={`h-10 text-xs font-medium border-b-2 ${
              mobilePane === tab.id
                ? 'border-[var(--studio-accent)] text-[var(--studio-text)]'
                : 'border-transparent text-[var(--studio-text-muted)]'
            }`}
          >
            {tab.label}
          </button>
        ))}
      </div>

      {/* Main 3-Column Studio Grid */}
      <div className="flex-1 min-h-0 grid grid-cols-1 lg:grid-cols-[290px_1fr_370px]">
        {/* Left Catalog Sidebar */}
        <div
          className={`min-h-0 ${mobilePane === 'catalog' ? 'block' : 'hidden'} lg:block`}
        >
          <aside className="flex flex-col h-full bg-[var(--studio-surface)] border-r border-[var(--studio-border)] select-none">
            <div className="p-3 border-b border-[var(--studio-border)] space-y-2">
              <div className="relative">
                <Search
                  className="w-4 h-4 text-[var(--studio-text-muted)] absolute left-3 top-1/2 -translate-y-1/2 pointer-events-none"
                  aria-hidden="true"
                />
                <input
                  type="text"
                  value={searchQuery}
                  onChange={(e) => setSearchQuery(e.target.value)}
                  placeholder={
                    lang === 'id'
                      ? 'Cari fungsi, @Composable, testTag…'
                      : 'Search feature, @Composable, testTag…'
                  }
                  className="w-full h-9 pl-9 pr-8 text-xs rounded-[10px] bg-[var(--studio-surface-muted)] border border-[var(--studio-border)] text-[var(--studio-text)] placeholder:text-[var(--studio-text-muted)] focus:outline-none focus:border-[var(--studio-accent)] transition-colors"
                />
                {searchQuery && (
                  <button
                    type="button"
                    onClick={() => setSearchQuery('')}
                    aria-label={lang === 'id' ? 'Bersihkan pencarian' : 'Clear search'}
                    className="absolute right-2 top-1/2 -translate-y-1/2 p-1 text-[var(--studio-text-muted)] hover:text-[var(--studio-text)]"
                  >
                    <X className="w-3.5 h-3.5" />
                  </button>
                )}
              </div>

              <div className="flex items-center gap-1 p-1 rounded-[10px] bg-[var(--studio-surface-muted)] overflow-x-auto no-scrollbar">
                {categories.map((cat) => {
                  const active = categoryFilter === cat.id;
                  return (
                    <button
                      key={cat.id}
                      type="button"
                      onClick={() => setCategoryFilter(cat.id)}
                      className={`shrink-0 flex-auto h-7 px-2.5 text-xs font-medium rounded-md whitespace-nowrap transition-colors ${
                        active
                          ? 'bg-[var(--studio-surface)] text-[var(--studio-text)] border border-[var(--studio-border)]'
                          : 'text-[var(--studio-text-muted)] hover:text-[var(--studio-text)]'
                      }`}
                    >
                      {cat.label}
                    </button>
                  );
                })}
              </div>
            </div>

            <div className="flex-1 overflow-y-auto studio-scroll divide-y divide-[var(--studio-border)]">
              {filteredFeatures.length === 0 ? (
                <div className="px-3 py-8 text-center text-xs text-[var(--studio-text-muted)]">
                  {lang === 'id'
                    ? 'Tidak ada fungsi yang cocok dengan filter.'
                    : 'No features match the current filter.'}
                </div>
              ) : (
                filteredFeatures.map((feat) => {
                  const isSelected = feat.id === activeFeature.id;
                  return (
                    <button
                      key={feat.id}
                      type="button"
                      onClick={() => handleSelectFeature(feat.id)}
                      className={`w-full text-left px-3 py-2.5 border-l-2 transition-colors ${
                        isSelected
                          ? 'bg-[var(--studio-surface-muted)] border-l-[var(--studio-accent)]'
                          : 'bg-transparent border-l-transparent hover:bg-[var(--studio-surface-muted)]/60'
                      }`}
                    >
                      <div className="flex items-center justify-between gap-2">
                        <span className="text-[13px] font-medium leading-snug text-[var(--studio-text)] line-clamp-1">
                          {lang === 'id' ? feat.titleId : feat.titleEn}
                        </span>
                      </div>
                      <div className="mt-0.5 font-mono text-[11px] text-[var(--studio-text-muted)] truncate">
                        {feat.primaryFunction}
                      </div>
                      <div className="mt-0.5 flex items-center gap-1.5 text-[11px] text-[var(--studio-text-muted)] tabular-nums">
                        <span>{categoryLabel(feat.category)}</span>
                        <span aria-hidden="true">·</span>
                        <span>
                          {feat.subComponents.length}{' '}
                          {lang === 'id' ? 'bagian' : 'parts'}
                        </span>
                        <span aria-hidden="true">·</span>
                        <span>{feat.testTags.length} testTag</span>
                      </div>
                    </button>
                  );
                })
              )}
            </div>
          </aside>
        </div>

        {/* Center Phone Stage */}
        <main
          className={`min-h-0 flex flex-col overflow-hidden ${
            mobilePane === 'preview' ? 'flex' : 'hidden'
          } lg:flex`}
        >
          <div className="flex-1 min-h-0 overflow-y-auto studio-scroll p-2.5 sm:p-4 flex flex-col items-center">
            <div
              className="w-full max-w-[336px] h-[min(100%,540px)] min-h-[380px] rounded-[30px] p-2 my-auto shadow-xl border select-none flex flex-col shrink-0"
              style={{
                backgroundColor: darkTheme ? '#090B0E' : '#181B20',
                borderColor: '#272A30',
              }}
            >
              <div
                className="flex-1 min-h-0 rounded-[22px] overflow-hidden flex flex-col relative"
                style={{
                  backgroundColor: androidPalette.background,
                  color: androidPalette.onBackground,
                }}
              >
                {/* Android Status Bar */}
                <div
                  className="h-7 px-5 flex items-center justify-between text-[11px] font-medium shrink-0"
                  style={{
                    backgroundColor: androidPalette.background,
                    color: androidPalette.onBackground,
                  }}
                >
                  <span className="tabular-nums">9:41</span>
                  <div className="w-16 h-3.5 rounded-full bg-black/85" aria-hidden="true" />
                  <div className="flex items-center gap-1.5">
                    <Signal className="w-3 h-3" />
                    <Wifi className="w-3 h-3" />
                    <BatteryFull className="w-3.5 h-3.5" />
                  </div>
                </div>

                {/* Live Rendered Feature Screen */}
                <div className="flex-1 min-h-0 overflow-hidden">
                  {activeFeature.category === 'ime' ? (
                    <ImePreview
                      featureId={activeFeature.id}
                      palette={androidPalette}
                      lang={lang}
                      showHotspots={highlight}
                      selectedSubId={selectedSub?.id ?? null}
                      onSelectSub={highlight ? handleSelectSubById : () => {}}
                    />
                  ) : (
                    <AppScreenPreview
                      featureId={activeFeature.id}
                      palette={androidPalette}
                      lang={lang}
                      showHotspots={highlight}
                      selectedSubId={selectedSub?.id ?? null}
                      onSelectSub={highlight ? handleSelectSubById : () => {}}
                      onJumpToFeature={handleSelectFeature}
                    />
                  )}
                </div>

                {/* Android Gesture Navigation Pill */}
                <div
                  className="h-5 flex items-center justify-center shrink-0"
                  style={{ backgroundColor: androidPalette.boardBg }}
                >
                  <div
                    className="w-24 h-1 rounded-full opacity-35"
                    style={{ backgroundColor: androidPalette.onSurfaceVariant }}
                  />
                </div>
              </div>
            </div>
          </div>
        </main>

        {/* Right Inspector */}
        <div
          className={`min-h-0 ${mobilePane === 'inspector' ? 'block' : 'hidden'} lg:block`}
        >
          <InspectorPanel
            feature={activeFeature}
            selectedSub={selectedSub}
            selectedLogic={selectedLogic}
            onSelectSub={setSelectedSub}
            onSelectLogic={setSelectedLogic}
            note={note}
            onNoteChange={setNote}
            onCopyPrompt={handleCopyPrompt}
            copiedPrompt={copiedPrompt}
            lang={lang}
          />
        </div>
      </div>

      {manualPromptText !== null && (
        <div
          className="fixed inset-0 z-50 bg-black/50 flex items-center justify-center p-4"
          onClick={() => setManualPromptText(null)}
        >
          <div
            className="w-full max-w-lg rounded-[24px] border border-[var(--studio-border)] bg-[var(--studio-surface)] p-4 space-y-3 shadow-xl"
            onClick={(e) => e.stopPropagation()}
          >
            <div className="flex items-center justify-between gap-2">
              <h3 className="text-sm font-semibold text-[var(--studio-text)]">
                {lang === 'id' ? 'Salin Perintah' : 'Copy Prompt'}
              </h3>
              <button
                type="button"
                onClick={() => setManualPromptText(null)}
                className="p-1 text-[var(--studio-text-muted)] hover:text-[var(--studio-text)]"
                aria-label={lang === 'id' ? 'Tutup' : 'Close'}
              >
                <X className="w-4 h-4" />
              </button>
            </div>
            <p className="text-xs text-[var(--studio-text-muted)]">
              {lang === 'id'
                ? 'Akses clipboard otomatis dibatasi browser; pilih lalu salin teks di bawah ini.'
                : 'Automatic clipboard access is restricted; copy the selected prompt below.'}
            </p>
            <textarea
              readOnly
              rows={8}
              value={manualPromptText}
              onFocus={(e) => e.currentTarget.select()}
              autoFocus
              className="w-full p-3 rounded-[10px] border border-[var(--studio-border)] bg-[var(--studio-surface-muted)] font-mono text-xs text-[var(--studio-text)] focus:outline-none"
            />
          </div>
        </div>
      )}
    </div>
  );
}
