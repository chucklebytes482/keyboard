import React, { useEffect, useMemo, useRef, useState } from 'react';
import {
  ArrowElbowDownLeft as CornerDownLeft,
  ArrowLineUp as ArrowUpToLine,
  ArrowUp,
  CaretLeft,
  CaretRight,
  Backspace as Delete,
  Clipboard,
  DotsSix as GripHorizontal,
  Gear as Settings,
  Lightning as Bolt,
  PictureInPicture as PictureInPicture2,
} from '@phosphor-icons/react';
import { AndroidPalette, HotspotZone, PreviewLang } from './PreviewTheme';
import {
  DEMO_CLIPS,
  DEMO_SUGGESTION_SETS,
  PERIOD_POPUP_DEFAULT_GRID,
  QWERTY_ROW_1,
  QWERTY_ROW_2,
  QWERTY_ROW_3,
  SYMBOLS_PAGES,
  SYMBOL_LONG_PRESS_ACTIONS,
  SYMBOL_TOOL_TOKENS,
  formatSuggestionChipLines,
} from '../data/imeDemoData';

interface ImePreviewProps {
  featureId: string;
  palette: AndroidPalette;
  lang: PreviewLang;
  showHotspots: boolean;
  selectedSubId: string | null;
  onSelectSub: (id: string) => void;
}

/**
 * SuggestionPagerEdgeHint: chevron tepi transparan beranimasi (nudge 2.5dp,
 * alpha 0.55-0.95, 1 dtk bolak-balik) saat pager saran >1 halaman (>3 item);
 * kiri hanya bila ada halaman sebelumnya, kanan hanya bila ada berikutnya.
 */
function PagerEdgeHint({
  page,
  pageCount,
  color,
}: {
  page: number;
  pageCount: number;
  color: string;
}) {
  if (pageCount <= 1) return null;
  return (
    <>
      {page > 0 && (
        <span
          data-testid="suggestion_pager_hint_prev"
          style={{ color }}
          className="pager-hint-prev pointer-events-none absolute left-0.5 top-1/2 -translate-y-1/2 z-10"
        >
          <CaretLeft className="w-2.5 h-3.5" weight="bold" />
        </span>
      )}
      {page < pageCount - 1 && (
        <span
          data-testid="suggestion_pager_hint_next"
          style={{ color }}
          className="pager-hint-next pointer-events-none absolute right-0.5 top-1/2 -translate-y-1/2 z-10"
        >
          <CaretRight className="w-2.5 h-3.5" weight="bold" />
        </span>
      )}
    </>
  );
}

export function ImePreview({
  featureId,
  palette,
  lang,
  showHotspots,
  selectedSubId,
  onSelectSub,
}: ImePreviewProps) {
  const [text, setText] = useState('Halo keyboard ');
  const [cursor, setCursor] = useState(14);
  const [selectedAll, setSelectedAll] = useState(false);
  const [page, setPage] = useState<'qwerty' | 'symbols'>(
    featureId === 'ime-symbols' ? 'symbols' : 'qwerty'
  );
  const [shift, setShift] = useState<'off' | 'once' | 'caps'>('off');
  const [ctrlArmed, setCtrlArmed] = useState(featureId === 'ime-ctrl');
  const [utilityPanel, setUtilityPanel] = useState<'none' | 'clipboard'>(
    featureId === 'ime-clipboard' ? 'clipboard' : 'none'
  );
  const [isFloating, setIsFloating] = useState(featureId === 'ime-floating');
  const [floatingOffset, setFloatingOffset] = useState({ x: 10, y: 12 });
  const [statusBanner, setStatusBanner] = useState<string | null>(
    featureId === 'ime-ctrl'
      ? lang === 'id'
        ? 'Ctrl aktif — ketuk A, C, X, V, atau S'
        : 'Ctrl armed — tap A, C, X, V, or S'
      : null
  );
  const [suggestionPreset, setSuggestionPreset] = useState<keyof typeof DEMO_SUGGESTION_SETS>('kata');
  const [pressedKey, setPressedKey] = useState<string | null>(null);
  const [symbolPage, setSymbolPage] = useState(0);
  const [periodPopupOpen, setPeriodPopupOpen] = useState(featureId === 'ime-period-popup');
  const [periodSelectedCell, setPeriodSelectedCell] = useState<[number, number]>([1, 4]);
  const [a2fFromAutocomplete, setA2fFromAutocomplete] = useState(false);
  const [a2fPage, setA2fPage] = useState(0);
  const [loadedA2fPages, setLoadedA2fPages] = useState<number[]>([0]);
  const [suggestionPage, setSuggestionPage] = useState(0);
  const [totpSeconds, setTotpSeconds] = useState(() => 30 - (Math.floor(Date.now() / 1000) % 30));

  const a2fPagerRef = useRef<HTMLDivElement | null>(null);
  const suggestionPagerRef = useRef<HTMLDivElement | null>(null);
  const periodLongPressTimer = useRef<number | null>(null);
  const periodOpenedByHold = useRef(false);

  const activePeriodPopupGrid = PERIOD_POPUP_DEFAULT_GRID;

  const pressHandlers = (id: string) => ({
    onPointerDown: () => setPressedKey(id),
    onPointerUp: () => setPressedKey((cur) => (cur === id ? null : cur)),
    onPointerLeave: () => setPressedKey((cur) => (cur === id ? null : cur)),
    onPointerCancel: () => setPressedKey((cur) => (cur === id ? null : cur)),
  });

  const handleSymbolsButtonTap = () => {
    setPeriodPopupOpen(false);
    if (page !== 'symbols') {
      setPage('symbols');
      setSymbolPage(0);
    } else {
      setPage('qwerty');
      setSymbolPage(0);
    }
  };

  const dragStartRef = useRef<{ x: number; y: number; origX: number; origY: number } | null>(null);
  const trackpadStartX = useRef<number | null>(null);

  // Sync defaults cleanly whenever featureId changes
  useEffect(() => {
    setPage(featureId === 'ime-symbols' ? 'symbols' : 'qwerty');
    setCtrlArmed(featureId === 'ime-ctrl');
    setUtilityPanel(featureId === 'ime-clipboard' ? 'clipboard' : 'none');
    setIsFloating(featureId === 'ime-floating');
    setPeriodPopupOpen(featureId === 'ime-period-popup');
    setPeriodSelectedCell([1, 6]);
    setA2fFromAutocomplete(false);
    setA2fPage(0);
    setLoadedA2fPages([0]);
    setSuggestionPage(0);
    if (a2fPagerRef.current) a2fPagerRef.current.scrollLeft = 0;
    if (suggestionPagerRef.current) suggestionPagerRef.current.scrollLeft = 0;
    setSelectedAll(false);
    if (featureId === 'ime-ctrl') {
      setText('Pilih atau salin kalimat ini dengan Ctrl.');
      setCursor(41);
      setStatusBanner(lang === 'id' ? 'Ctrl aktif — ketuk A, C, X, V, atau S' : 'Ctrl armed — tap A, C, X, V, or S');
    } else if (featureId === 'ime-period-popup') {
      setText('Halo dunia');
      setCursor(10);
      setStatusBanner(null);
    } else if (featureId === 'ime-spacebar') {
      setText('Geser spasi untuk pindah kursor');
      setCursor(16);
      setStatusBanner(null);
    } else if (featureId === 'ime-a2f') {
      setText('totpgooglea');
      setCursor(11);
      setStatusBanner(null);
    } else if (featureId === 'ime-suggestions') {
      setText('key');
      setCursor(3);
      setSuggestionPreset('kata');
      setStatusBanner(null);
    } else {
      setText('Halo keyboard ');
      setCursor(14);
      setStatusBanner(null);
    }
  }, [featureId, lang]);

  // Live 1-second TOTP countdown
  useEffect(() => {
    const timer = window.setInterval(() => {
      setTotpSeconds(30 - (Math.floor(Date.now() / 1000) % 30));
    }, 1000);
    return () => window.clearInterval(timer);
  }, []);

  const totpCodes = useMemo(() => {
    const bucket = Math.floor(Date.now() / 30000);
    const makeCode = (seed: number) => String(((bucket * 1103515245 + seed) >>> 0) % 1000000).padStart(6, '0');
    return [
      { id: 'a1', email: 'admin@domain.id', code: makeCode(9137) },
      { id: 'a2', email: 'andi@gmail.com', code: makeCode(4821) },
      { id: 'a3', email: 'budi@work.id', code: makeCode(6319) },
      { id: 'a4', email: 'citra@mail.id', code: makeCode(7543) },
      { id: 'a5', email: 'ops@company.co', code: makeCode(2468) },
      { id: 'a6', email: 'zaki@dev.id', code: makeCode(5192) },
    ];
  }, [Math.floor(Date.now() / 30000)]);

  const totpPages = useMemo(
    () => [totpCodes.slice(0, 3), totpCodes.slice(3, 6)],
    [totpCodes]
  );

  const activateA2fPage = (nextPage: number, scrollSmooth = false) => {
    const clamped = Math.max(0, Math.min(totpPages.length - 1, nextPage));
    setA2fPage(clamped);
    setLoadedA2fPages((prev) => (prev.includes(clamped) ? prev : [...prev, clamped]));
    if (scrollSmooth && a2fPagerRef.current) {
      a2fPagerRef.current.scrollTo({
        left: clamped * a2fPagerRef.current.clientWidth,
        behavior: 'smooth',
      });
    }
  };

  const insertAtCursor = (str: string) => {
    const base = selectedAll ? '' : text;
    const pos = selectedAll ? 0 : Math.min(cursor, base.length);
    const next = base.slice(0, pos) + str + base.slice(pos);
    setText(next);
    setCursor(pos + str.length);
    setSelectedAll(false);
  };

  const handleCharTap = (rawChar: string) => {
    if (ctrlArmed) {
      const lower = rawChar.toLowerCase();
      if (lower === 'a') {
        setSelectedAll(true);
        setStatusBanner(lang === 'id' ? 'Ctrl+A: Semua teks dipilih' : 'Ctrl+A: Selected all');
      } else if (lower === 'c') {
        setStatusBanner(lang === 'id' ? 'Ctrl+C: Disalin ke papan klip' : 'Ctrl+C: Copied to clipboard');
      } else if (lower === 'x') {
        if (selectedAll) {
          setText('');
          setCursor(0);
          setSelectedAll(false);
        }
        setStatusBanner(lang === 'id' ? 'Ctrl+X: Teks dipotong' : 'Ctrl+X: Cut selection');
      } else if (lower === 'v') {
        insertAtCursor(DEMO_CLIPS[0].text);
        setStatusBanner(lang === 'id' ? 'Ctrl+V: Ditempel dari papan klip' : 'Ctrl+V: Pasted from clipboard');
      } else if (lower === 's') {
        setStatusBanner(lang === 'id' ? 'Ctrl+S: Perintah simpan dikirim' : 'Ctrl+S: Save shortcut sent');
      } else {
        insertAtCursor(shift !== 'off' ? rawChar.toUpperCase() : rawChar);
        setStatusBanner(null);
      }
      setCtrlArmed(false);
      return;
    }

    const out = shift !== 'off' ? rawChar.toUpperCase() : rawChar;
    insertAtCursor(out);
    if (shift === 'once') setShift('off');
  };

  const handleBackspace = () => {
    setCtrlArmed(false);
    if (selectedAll) {
      setText('');
      setCursor(0);
      setSelectedAll(false);
      return;
    }
    if (cursor <= 0) return;
    const next = text.slice(0, cursor - 1) + text.slice(cursor);
    setText(next);
    setCursor(cursor - 1);
  };

  const handleSpace = () => {
    setCtrlArmed(false);
    insertAtCursor(' ');
  };

  const handleSpacePointerDown = (e: React.PointerEvent) => {
    trackpadStartX.current = e.clientX;
  };

  const handleSpacePointerMove = (e: React.PointerEvent) => {
    if (trackpadStartX.current === null || e.buttons !== 1) return;
    const dx = e.clientX - trackpadStartX.current;
    if (Math.abs(dx) >= 14) {
      const step = dx > 0 ? 1 : -1;
      setCursor((c) => Math.max(0, Math.min(text.length, c + step)));
      trackpadStartX.current = e.clientX;
      setStatusBanner(
        lang === 'id'
          ? `SpacebarTrackpadKey: kursor geser ${step > 0 ? 'kanan' : 'kiri'}`
          : `SpacebarTrackpadKey: cursor moved ${step > 0 ? 'right' : 'left'}`
      );
    }
  };

  const handleSpacePointerUp = () => {
    trackpadStartX.current = null;
  };

  const showA2f = (featureId === 'ime-a2f' || a2fFromAutocomplete) && utilityPanel === 'none';
  const activeSuggestions = DEMO_SUGGESTION_SETS[suggestionPreset];
  const suggestionPages = useMemo(() => {
    const pages: typeof activeSuggestions.items[] = [];
    for (let i = 0; i < activeSuggestions.items.length; i += 3) {
      pages.push(activeSuggestions.items.slice(i, i + 3));
    }
    return pages.length > 0 ? pages : [[]];
  }, [activeSuggestions]);

  const jumpToSuggestionPage = (nextPage: number) => {
    const clamped = Math.max(0, Math.min(suggestionPages.length - 1, nextPage));
    setSuggestionPage(clamped);
    if (suggestionPagerRef.current) {
      suggestionPagerRef.current.scrollTo({
        left: clamped * suggestionPagerRef.current.clientWidth,
        behavior: 'smooth',
      });
    }
  };

  const renderKeyboardShell = (floatingMode: boolean) => (
    <div
      style={{
        backgroundColor: palette.boardBg,
        borderColor: palette.borderColor,
        width: floatingMode ? '84%' : '100%',
        transform: floatingMode ? `translate(${floatingOffset.x}px, ${floatingOffset.y}px)` : undefined,
      }}
      className={`select-none transition-shadow ${
        floatingMode ? 'rounded-2xl border shadow-xl overflow-hidden' : 'border-t'
      }`}
    >
      {/* TopUtilityAndSuggestionBar */}
      <HotspotZone
        id={
          featureId === 'ime-a2f'
            ? 'a2f-chip-row'
            : featureId === 'ime-suggestions'
              ? 'suggestion-pager'
              : featureId === 'ime-ctrl'
                ? 'ctrl-status-banner'
                : 'top-bar'
        }
        tagLabel={
          featureId === 'ime-a2f'
            ? 'A2fChipsRow'
            : featureId === 'ime-suggestions'
              ? 'ThreeColumnSuggestionPager'
              : 'TopUtilityAndSuggestionBar'
        }
        showHotspots={showHotspots}
        selectedSubId={selectedSubId}
        onSelectSub={onSelectSub}
      >
        <div
          style={{
            backgroundColor: palette.stripBg,
            borderColor: palette.borderColor,
          }}
          className="flex items-center h-10 border-b px-1.5 gap-1"
        >
          {/* Left slot: Suggestions / A2F / Status */}
          <div className="flex-1 min-w-0 flex items-center h-full overflow-hidden">
            {statusBanner ? (
              <div
                style={{ color: palette.primary }}
                className="text-[11px] font-medium truncate px-1.5"
              >
                {statusBanner}
              </div>
            ) : showA2f ? (
              <div className="relative w-full h-full">
              <div
                ref={a2fPagerRef}
                onScroll={(e) => {
                  const el = e.currentTarget;
                  const w = el.clientWidth || 1;
                  const idx = Math.max(0, Math.min(totpPages.length - 1, Math.round(el.scrollLeft / w)));
                  if (idx !== a2fPage) {
                    setA2fPage(idx);
                    setLoadedA2fPages((prev) => (prev.includes(idx) ? prev : [...prev, idx]));
                  }
                }}
                className="flex w-full h-full overflow-x-auto snap-x snap-mandatory [scrollbar-width:none] [&::-webkit-scrollbar]:hidden"
              >
                {totpPages.map((pageChips, pageIdx) => {
                  const isPageLoaded = loadedA2fPages.includes(pageIdx);
                  return (
                    <div
                      key={pageIdx}
                      className="w-full shrink-0 snap-start snap-always grid grid-cols-3 divide-x h-full items-center"
                      style={{ borderColor: palette.borderColor }}
                    >
                      {pageChips.map((chip) => {
                        const displayCode = isPageLoaded ? chip.code : '••••••';
                        return (
                          <button
                            key={chip.id}
                            type="button"
                            onClick={() => {
                              if (!isPageLoaded) {
                                activateA2fPage(pageIdx);
                                return;
                              }
                              setText(chip.code);
                              setCursor(chip.code.length);
                              setA2fFromAutocomplete(false);
                              setStatusBanner(
                                lang === 'id'
                                  ? `A2F disisipkan: ${chip.code} (${totpSeconds}d)`
                                  : `A2F inserted: ${chip.code} (${totpSeconds}s)`
                              );
                            }}
                            style={{
                              color: palette.keyText,
                              borderColor: palette.borderColor,
                            }}
                            className="h-full px-1 flex flex-col items-center justify-center leading-tight hover:opacity-80 active:scale-95 transition-transform overflow-hidden"
                          >
                            <span
                              style={{
                                color: isPageLoaded ? palette.accentBg : palette.keyText,
                                opacity: isPageLoaded ? 1 : 0.45,
                              }}
                              className="font-mono text-[11.5px] font-semibold tabular-nums tracking-wide truncate max-w-full"
                            >
                              {displayCode}
                            </span>
                            <span className="text-[8.5px] leading-[1.08] line-clamp-2 break-all max-w-full opacity-90">
                              {chip.email}
                            </span>
                          </button>
                        );
                      })}
                    </div>
                  );
                })}
              </div>
              <PagerEdgeHint page={a2fPage} pageCount={totpPages.length} color={palette.keyHintText} />
              </div>
            ) : utilityPanel === 'none' ? (
              suggestionPages.length > 1 ? (
                <div className="relative w-full h-full">
                <div
                  ref={suggestionPagerRef}
                  onScroll={(e) => {
                    const el = e.currentTarget;
                    const w = el.clientWidth || 1;
                    const idx = Math.max(
                      0,
                      Math.min(suggestionPages.length - 1, Math.round(el.scrollLeft / w))
                    );
                    if (idx !== suggestionPage) setSuggestionPage(idx);
                  }}
                  className="flex w-full h-full overflow-x-auto snap-x snap-mandatory [scrollbar-width:none] [&::-webkit-scrollbar]:hidden"
                >
                  {suggestionPages.map((pageItems, pageIdx) => (
                    <div
                      key={pageIdx}
                      className="w-full shrink-0 snap-start snap-always grid grid-cols-3 divide-x h-full items-center"
                      style={{ borderColor: palette.borderColor }}
                    >
                      {[0, 1, 2].map((colIdx) => {
                        const item = pageItems[colIdx];
                        if (!item) {
                          return (
                            <div
                              key={colIdx}
                              style={{ borderColor: palette.borderColor }}
                              className="h-full"
                            />
                          );
                        }
                        const lines = formatSuggestionChipLines(item.display);
                        const isThreeLines = lines.length >= 3;
                        return (
                          <button
                            key={colIdx}
                            type="button"
                            data-testid={item.isFolder ? 'folder_word_chip' : 'suggestion_chip'}
                            onClick={() => {
                              setText(item.insert);
                              setCursor(item.insert.length);
                              setStatusBanner(null);
                              if (item.activatesA2f) {
                                setA2fPage(0);
                                setLoadedA2fPages([0]);
                                setA2fFromAutocomplete(true);
                              } else {
                                setA2fFromAutocomplete(false);
                              }
                              if (showHotspots && featureId === 'ime-suggestions') {
                                onSelectSub(item.isFolder ? 'folder-words-row' : 'suggestion-chip');
                              }
                            }}
                            style={{
                              color: palette.keyText,
                              borderColor: palette.borderColor,
                            }}
                            className="h-full px-1 flex flex-col items-center justify-center leading-[1.08] hover:opacity-80 active:scale-95 transition-transform overflow-hidden"
                          >
                            {lines.map((line, lineIdx) => (
                              <span
                                key={lineIdx}
                                className={
                                  isThreeLines
                                    ? `${lineIdx === 0 ? 'text-[9.5px] font-semibold' : 'text-[9px] opacity-85'} truncate max-w-full tracking-tight`
                                    : `${lineIdx === 0 ? 'text-[11px] font-medium' : 'text-[10px] opacity-80'} truncate max-w-full`
                                }
                              >
                                {line}
                              </span>
                            ))}
                          </button>
                        );
                      })}
                    </div>
                  ))}
                </div>
                <PagerEdgeHint
                  page={suggestionPage}
                  pageCount={suggestionPages.length}
                  color={palette.keyHintText}
                />
                </div>
              ) : (
                <div
                  className="grid grid-cols-3 divide-x w-full h-full items-center"
                  style={{ borderColor: palette.borderColor }}
                >
                  {activeSuggestions.items.map((item, idx) => {
                    const lines = formatSuggestionChipLines(item.display);
                    const isThreeLines = lines.length >= 3;
                    return (
                      <button
                        key={idx}
                        type="button"
                        data-testid={item.isFolder ? 'folder_word_chip' : 'suggestion_chip'}
                        onClick={() => {
                          setText(item.insert);
                          setCursor(item.insert.length);
                          setStatusBanner(null);
                          if (item.activatesA2f) {
                            setA2fPage(0);
                            setLoadedA2fPages([0]);
                            setA2fFromAutocomplete(true);
                          } else {
                            setA2fFromAutocomplete(false);
                          }
                          if (showHotspots && featureId === 'ime-suggestions') {
                            onSelectSub(item.isFolder ? 'folder-words-row' : 'suggestion-chip');
                          }
                        }}
                        style={{
                          color: palette.keyText,
                          borderColor: palette.borderColor,
                        }}
                        className="h-full px-1 flex flex-col items-center justify-center leading-[1.08] hover:opacity-80 active:scale-95 transition-transform overflow-hidden"
                      >
                        {lines.map((line, lineIdx) => (
                          <span
                            key={lineIdx}
                            className={
                              isThreeLines
                                ? `${lineIdx === 0 ? 'text-[9.5px] font-semibold' : 'text-[9px] opacity-85'} truncate max-w-full tracking-tight`
                                : `${lineIdx === 0 ? 'text-[11px] font-medium' : 'text-[10px] opacity-80'} truncate max-w-full`
                            }
                          >
                            {line}
                          </span>
                        ))}
                      </button>
                    );
                  })}
                </div>
              )
            ) : (
              <span
                style={{ color: palette.keyHintText }}
                className="text-[11px] font-medium px-2 truncate"
              >
                {lang === 'id' ? 'Papan Klip (memori 1 jam)' : 'Clipboard (1h RAM)'}
              </span>
            )}
          </div>

          {/* Vertical divider */}
          <div style={{ backgroundColor: palette.borderColor }} className="w-px h-6 shrink-0" />

          {/* FixedToolbarIconRow */}
          <HotspotZone
            id={
              featureId === 'ime-clipboard'
                ? 'clipboard-toggle'
                : featureId === 'ime-floating'
                  ? 'floating-toggle'
                  : 'fixed-toolbar'
            }
            tagLabel="FixedToolbarIconRow"
            showHotspots={showHotspots}
            selectedSubId={selectedSubId}
            onSelectSub={onSelectSub}
          >
            <div className="flex items-center gap-0.5 shrink-0">
              <button
                type="button"
                title="ime_settings_button"
                onClick={() =>
                  setStatusBanner(
                    lang === 'id' ? 'Membuka Pengaturan Keyboard…' : 'Opening Keyboard Settings…'
                  )
                }
                style={{
                  backgroundColor: 'transparent',
                  color: palette.keyText,
                }}
                className="w-8 h-8 rounded-lg flex items-center justify-center transition-colors"
              >
                <Settings className="w-4 h-4" />
              </button>
              <button
                type="button"
                title="ime_clipboard_button"
                onClick={() => setUtilityPanel((p) => (p === 'clipboard' ? 'none' : 'clipboard'))}
                style={{
                  backgroundColor: utilityPanel === 'clipboard' ? palette.chipHighlightBg : 'transparent',
                  color: utilityPanel === 'clipboard' ? palette.primary : palette.keyText,
                }}
                className="w-8 h-8 rounded-lg flex items-center justify-center transition-colors"
              >
                <Clipboard className="w-4 h-4" />
              </button>
              <button
                type="button"
                title="ime_floating_mode_toggle"
                onClick={() => setIsFloating((f) => !f)}
                style={{
                  backgroundColor: isFloating ? palette.chipHighlightBg : 'transparent',
                  color: isFloating ? palette.primary : palette.keyText,
                }}
                className="w-8 h-8 rounded-lg flex items-center justify-center transition-colors"
              >
                <PictureInPicture2 className="w-4 h-4" />
              </button>
            </div>
          </HotspotZone>
        </div>
      </HotspotZone>

      {/* KeyboardBodyContent */}
      <div className={`relative ${floatingMode ? 'p-1.5 space-y-1' : 'p-1.5 space-y-1'}`}>
        {utilityPanel === 'clipboard' ? (
          <HotspotZone
            id="clipboard-grid"
            tagLabel="ClipboardPanel"
            showHotspots={showHotspots}
            selectedSubId={selectedSubId}
            onSelectSub={onSelectSub}
          >
            <div className="h-[152px] overflow-y-auto grid grid-cols-2 gap-1.5 content-start">
              {DEMO_CLIPS.map((clip) => (
                <div
                  key={clip.id}
                  style={{
                    backgroundColor: palette.keyBg,
                    color: palette.keyText,
                  }}
                  className="relative text-left p-2 pr-7 rounded-[10px] flex flex-col justify-between min-h-[64px]"
                >
                  <button
                    type="button"
                    onClick={() => {
                      insertAtCursor(clip.text);
                      setUtilityPanel('none');
                    }}
                    className="text-left flex-1 flex flex-col justify-between active:scale-[0.98] transition-transform"
                  >
                    <span className="text-[10px] leading-snug line-clamp-2 break-all">
                      {clip.text}
                    </span>
                    <span
                      style={{ color: palette.keyHintText }}
                      className="text-[9px] font-mono tabular-nums mt-1"
                    >
                      {clip.chars} {lang === 'id' ? 'karakter' : 'chars'} · {clip.minsAgo}m
                    </span>
                  </button>
                  <button
                    type="button"
                    title={`clipboard_move_to_snip_${clip.id}`}
                    onClick={(e) => {
                      e.stopPropagation();
                      if (showHotspots && featureId === 'ime-clipboard') {
                        onSelectSub('clipboard-move-snip');
                      }
                      setStatusBanner(
                        lang === 'id' ? 'Dipindahkan ke snip' : 'Moved to snip'
                      );
                    }}
                    style={{
                      backgroundColor: palette.chipHighlightBg,
                      color: palette.accentBg,
                    }}
                    className="absolute right-1 bottom-1 w-6 h-6 rounded-md flex items-center justify-center active:scale-90 transition-transform"
                  >
                    <Bolt className="w-3.5 h-3.5" />
                  </button>
                </div>
              ))}
            </div>
          </HotspotZone>
        ) : page === 'symbols' ? (
          <HotspotZone
            id="symbols-pager"
            tagLabel="SymbolsPagerPanel (81)"
            showHotspots={showHotspots}
            selectedSubId={selectedSubId}
            onSelectSub={onSelectSub}
          >
            <div className={`flex flex-col justify-between ${floatingMode ? 'h-[104px]' : 'h-[116px]'}`}>
              {SYMBOLS_PAGES[symbolPage].map((rowSymbols, rowIdx) => {
                const isRow3 = rowIdx === 2;
                return (
                  <div
                    key={rowIdx}
                    className={isRow3 ? 'flex items-center gap-0.5' : 'grid grid-cols-10 gap-0.5'}
                  >
                    {isRow3 && (
                      <button
                        type="button"
                        title="symbol_page_switch"
                        onClick={() => setSymbolPage((p) => (p + 1) % SYMBOLS_PAGES.length)}
                        {...pressHandlers('sym_switch')}
                        style={{
                          backgroundColor: pressedKey === 'sym_switch' ? palette.keyPressedBg : palette.chipHighlightBg,
                          color: palette.keyText,
                        }}
                        className={`w-[14.65%] shrink-0 ${floatingMode ? 'h-8' : 'h-9'} rounded-lg flex flex-col items-center justify-center leading-none transition-colors`}
                      >
                        <span className={`${floatingMode ? 'text-[10px]' : 'text-[11px]'} font-semibold`}>=\&lt;</span>
                        <span style={{ color: palette.keyHintText }} className="text-[8px] font-medium mt-0.5">
                          {symbolPage + 1}/{SYMBOLS_PAGES.length}
                        </span>
                      </button>
                    )}
                    {rowSymbols.map((sym) => {
                      const kId = `sym_${symbolPage}_${sym}`;
                      const label = SYMBOL_TOOL_TOKENS[sym] ?? sym;
                      const isTool = sym in SYMBOL_TOOL_TOKENS;
                      const hasLongPress = sym in SYMBOL_LONG_PRESS_ACTIONS;
                      const isMultiAscii = label.length > 1;
                      const sizeClass = isTool && label.length >= 4
                        ? floatingMode ? 'text-[9px]' : 'text-[10px]'
                        : isMultiAscii
                          ? floatingMode ? 'text-[10px]' : 'text-[12px]'
                          : floatingMode ? 'text-[16px]' : 'text-[20px]';
                      return (
                        <button
                          key={sym}
                          type="button"
                          title={hasLongPress ? `Tahan: ${SYMBOL_LONG_PRESS_ACTIONS[sym].text}` : label}
                          onClick={() => {
                            if (!isTool) handleCharTap(sym);
                          }}
                          {...pressHandlers(kId)}
                          style={{
                            backgroundColor: pressedKey === kId
                              ? palette.keyPressedBg
                              : isTool
                                ? palette.chipHighlightBg
                                : 'transparent',
                            color: palette.keyText,
                          }}
                          className={`relative ${isRow3 ? 'flex-1 min-w-0' : ''} ${floatingMode ? 'h-8' : 'h-9'} ${sizeClass} rounded-lg font-medium leading-none transition-colors`}
                        >
                          {label}
                          {hasLongPress && (
                            <span
                              style={{ backgroundColor: palette.keyHintText }}
                              className="absolute top-1 right-1 w-1 h-1 rounded-full opacity-60"
                            />
                          )}
                        </button>
                      );
                    })}
                    {isRow3 && (
                      <button
                        type="button"
                        title="key_backspace"
                        onClick={handleBackspace}
                        {...pressHandlers('sym_bs')}
                        style={{
                          backgroundColor: pressedKey === 'sym_bs' ? palette.keyPressedBg : palette.chipHighlightBg,
                          color: palette.keyText,
                        }}
                        className={`w-[14.65%] shrink-0 ${floatingMode ? 'h-8' : 'h-9'} rounded-lg flex items-center justify-center transition-colors`}
                      >
                        <Delete className={floatingMode ? 'w-4 h-4' : 'w-5 h-5'} weight="bold" />
                      </button>
                    )}
                  </div>
                );
              })}
            </div>
          </HotspotZone>
        ) : (
          <HotspotZone
            id={
              featureId === 'ime-ctrl'
                ? 'ctrl-combo-keys'
                : featureId === 'ime-period-popup'
                  ? 'period-body-lock'
                  : 'qwerty-grid'
            }
            tagLabel={
              featureId === 'ime-ctrl'
                ? 'onCharacterTap (A/C/X/V/S)'
                : featureId === 'ime-period-popup'
                  ? 'KeyboardBodyContent'
                  : 'QwertyLetterRows'
            }
            showHotspots={showHotspots}
            selectedSubId={selectedSubId}
            onSelectSub={onSelectSub}
          >
            <div className="space-y-1">
              {/* Row 1 */}
              <div className="grid grid-cols-10 gap-0.5">
                {QWERTY_ROW_1.map((ch) => {
                  const kId = `q_${ch}`;
                  return (
                    <button
                      key={ch}
                      type="button"
                      onClick={() => handleCharTap(ch)}
                      {...pressHandlers(kId)}
                      style={{
                        backgroundColor: pressedKey === kId ? palette.keyPressedBg : 'transparent',
                        color: palette.keyText,
                      }}
                      className={`${floatingMode ? 'h-8 text-[18px]' : 'h-9 text-[24px]'} rounded-lg font-medium leading-none transition-colors`}
                    >
                      {shift !== 'off' ? ch.toUpperCase() : ch}
                    </button>
                  );
                })}
              </div>
              {/* Row 2 */}
              <div className="grid grid-cols-9 gap-0.5 px-3">
                {QWERTY_ROW_2.map((ch) => {
                  const kId = `q_${ch}`;
                  const isCtrlHighlight = ctrlArmed && (ch === 'a' || ch === 's');
                  return (
                    <button
                      key={ch}
                      type="button"
                      onClick={() => handleCharTap(ch)}
                      {...pressHandlers(kId)}
                      style={{
                        backgroundColor:
                          pressedKey === kId
                            ? palette.keyPressedBg
                            : isCtrlHighlight
                              ? palette.chipHighlightBg
                              : 'transparent',
                        color: isCtrlHighlight ? palette.accentBg : palette.keyText,
                      }}
                      className={`${floatingMode ? 'h-8 text-[18px]' : 'h-9 text-[24px]'} rounded-lg font-medium leading-none transition-colors`}
                    >
                      {shift !== 'off' ? ch.toUpperCase() : ch}
                    </button>
                  );
                })}
              </div>
              {/* Row 3 */}
              <div className="flex items-center gap-0.5">
                <button
                  type="button"
                  onClick={() => setShift((s) => (s === 'off' ? 'once' : s === 'once' ? 'caps' : 'off'))}
                  {...pressHandlers('q_shift')}
                  style={{
                    backgroundColor:
                      pressedKey === 'q_shift'
                        ? palette.keyPressedBg
                        : shift !== 'off'
                          ? palette.chipHighlightBg
                          : 'transparent',
                    color: shift !== 'off' ? palette.accentBg : palette.keyText,
                  }}
                  className={`flex-[1.45] ${floatingMode ? 'h-8' : 'h-9'} rounded-lg flex items-center justify-center transition-colors`}
                >
                  {shift === 'caps' ? (
                    <ArrowUpToLine className={floatingMode ? 'w-4 h-4' : 'w-5 h-5'} weight="bold" />
                  ) : (
                    <ArrowUp className={floatingMode ? 'w-4 h-4' : 'w-5 h-5'} weight="bold" />
                  )}
                </button>
                {QWERTY_ROW_3.map((ch) => {
                  const kId = `q_${ch}`;
                  const isCtrlHighlight = ctrlArmed && ['c', 'x', 'v'].includes(ch);
                  return (
                    <button
                      key={ch}
                      type="button"
                      onClick={() => handleCharTap(ch)}
                      {...pressHandlers(kId)}
                      style={{
                        backgroundColor:
                          pressedKey === kId
                            ? palette.keyPressedBg
                            : isCtrlHighlight
                              ? palette.chipHighlightBg
                              : 'transparent',
                        color: isCtrlHighlight ? palette.accentBg : palette.keyText,
                      }}
                      className={`flex-[1] ${floatingMode ? 'h-8 text-[18px]' : 'h-9 text-[24px]'} rounded-lg font-medium leading-none transition-colors`}
                    >
                      {shift !== 'off' ? ch.toUpperCase() : ch}
                    </button>
                  );
                })}
                <HotspotZone
                  id="backspace-key"
                  tagLabel="BackspaceKey"
                  showHotspots={showHotspots && featureId === 'ime-qwerty'}
                  selectedSubId={selectedSubId}
                  onSelectSub={onSelectSub}
                  className="flex-[1.45]"
                >
                  <button
                    type="button"
                    onClick={handleBackspace}
                    {...pressHandlers('q_bs')}
                    style={{
                      backgroundColor: pressedKey === 'q_bs' ? palette.keyPressedBg : 'transparent',
                      color: palette.keyText,
                    }}
                    className={`w-full ${floatingMode ? 'h-8' : 'h-9'} rounded-lg flex items-center justify-center transition-colors`}
                  >
                    <Delete className={floatingMode ? 'w-4 h-4' : 'w-5 h-5'} weight="bold" />
                  </button>
                </HotspotZone>
              </div>
            </div>
          </HotspotZone>
        )}

        {/* BottomNavigationRow (Exact weights: 1.5642 / 1.18665 / 4.4725 / 1.18665 / 1.44, compact Gboard height) */}
        {utilityPanel === 'none' && (
          <HotspotZone
            id={
              featureId === 'ime-symbols'
                ? 'symbols-abc'
                : featureId === 'ime-ctrl'
                  ? 'ctrl-button'
                  : featureId === 'ime-spacebar'
                    ? 'spacebar-key'
                    : featureId === 'ime-period-popup'
                      ? 'period-key'
                      : 'bottom-row'
            }
            tagLabel={
              featureId === 'ime-ctrl'
                ? 'CtrlKey'
                : featureId === 'ime-spacebar'
                  ? 'SpacebarTrackpadKey'
                  : featureId === 'ime-period-popup'
                    ? 'PeriodPopupKey (key_.)'
                    : 'BottomNavigationRow'
            }
            showHotspots={showHotspots}
            selectedSubId={selectedSubId}
            onSelectSub={onSelectSub}
          >
            <div className="flex items-center gap-1">
              <button
                type="button"
                onClick={handleSymbolsButtonTap}
                {...pressHandlers('b_sym')}
                style={{
                  flex: 1.5642,
                  backgroundColor:
                    pressedKey === 'b_sym'
                      ? palette.keyPressedBg
                      : page === 'symbols'
                        ? palette.chipHighlightBg
                        : 'transparent',
                  color: palette.keyText,
                }}
                className={`${floatingMode ? 'h-7 text-[11px]' : 'h-8 text-[13px]'} rounded-lg flex items-center justify-center font-semibold transition-colors`}
              >
                {page === 'symbols' ? 'ABC' : '?123'}
              </button>

              <button
                type="button"
                onClick={() => {
                  setCtrlArmed((v) => {
                    const next = !v;
                    setStatusBanner(
                      next
                        ? lang === 'id'
                          ? 'Ctrl aktif — ketuk A, C, X, V, atau S'
                          : 'Ctrl armed — tap A, C, X, V, or S'
                        : null
                    );
                    return next;
                  });
                }}
                {...pressHandlers('b_ctrl')}
                style={{
                  flex: 1.18665,
                  backgroundColor:
                    pressedKey === 'b_ctrl' && !ctrlArmed
                      ? palette.keyPressedBg
                      : ctrlArmed
                        ? palette.chipHighlightBg
                        : 'transparent',
                  color: ctrlArmed ? palette.accentBg : palette.keyText,
                }}
                className={`${floatingMode ? 'h-7 text-[11px]' : 'h-8 text-[13px]'} rounded-lg transition-colors font-semibold`}
              >
                Ctrl
              </button>

              <button
                type="button"
                onClick={handleSpace}
                onPointerDown={(e) => {
                  setPressedKey('b_space');
                  handleSpacePointerDown(e);
                }}
                onPointerMove={handleSpacePointerMove}
                onPointerUp={() => {
                  setPressedKey((cur) => (cur === 'b_space' ? null : cur));
                  handleSpacePointerUp();
                }}
                onPointerLeave={() => setPressedKey((cur) => (cur === 'b_space' ? null : cur))}
                onPointerCancel={() => setPressedKey((cur) => (cur === 'b_space' ? null : cur))}
                style={{
                  flex: 4.4725,
                  backgroundColor: pressedKey === 'b_space' ? palette.keyPressedBg : palette.keyBg,
                  borderColor: palette.borderColor,
                  color: palette.keyHintText,
                }}
                className={`${floatingMode ? 'h-6 my-0.5' : 'h-7 my-0.5'} mx-0.5 rounded-full border text-[11px] font-medium transition-colors cursor-ew-resize`}
              >
                {featureId === 'ime-spacebar' ? '◄  Spasi / Trackpad  ►' : ''}
              </button>

              <button
                type="button"
                title="key_. (tahan lama untuk popup 2×6)"
                onPointerDown={() => {
                  setPressedKey('b_period');
                  periodOpenedByHold.current = false;
                  if (periodLongPressTimer.current) {
                    window.clearTimeout(periodLongPressTimer.current);
                  }
                  periodLongPressTimer.current = window.setTimeout(() => {
                    periodOpenedByHold.current = true;
                    setPeriodSelectedCell([1, 6]);
                    setPeriodPopupOpen(true);
                  }, 300);
                }}
                onPointerUp={() => {
                  setPressedKey((cur) => (cur === 'b_period' ? null : cur));
                  if (periodLongPressTimer.current) {
                    window.clearTimeout(periodLongPressTimer.current);
                    periodLongPressTimer.current = null;
                  }
                }}
                onPointerLeave={() => {
                  setPressedKey((cur) => (cur === 'b_period' ? null : cur));
                  if (periodLongPressTimer.current) {
                    window.clearTimeout(periodLongPressTimer.current);
                    periodLongPressTimer.current = null;
                  }
                }}
                onClick={() => {
                  if (periodOpenedByHold.current) {
                    periodOpenedByHold.current = false;
                    return;
                  }
                  if (featureId === 'ime-period-popup') {
                    setPeriodPopupOpen((v) => !v);
                    setPeriodSelectedCell([1, 6]);
                    return;
                  }
                  handleCharTap('.');
                }}
                style={{
                  flex: 1.18665,
                  backgroundColor:
                    pressedKey === 'b_period' || periodPopupOpen
                      ? palette.keyPressedBg
                      : 'transparent',
                  color: palette.keyText,
                }}
                className={`${floatingMode ? 'h-7 text-[18px]' : 'h-8 text-[24px]'} rounded-lg font-medium leading-none transition-colors`}
              >
                .
              </button>

              <button
                type="button"
                onClick={() => insertAtCursor('\n')}
                {...pressHandlers('b_enter')}
                style={{
                  flex: 1.44,
                  backgroundColor: pressedKey === 'b_enter' ? palette.keyPressedBg : 'transparent',
                  color: palette.accentBg,
                }}
                className={`${floatingMode ? 'h-7' : 'h-8'} rounded-lg flex items-center justify-center transition-opacity`}
              >
                <CornerDownLeft className={floatingMode ? 'w-4 h-4' : 'w-4 h-4'} weight="bold" />
              </button>
            </div>
          </HotspotZone>
        )}

        {/* Gboard-style PeriodLongPressPopupOverlay inside keyboard_body_container (0 px height change) */}
        {utilityPanel === 'none' && periodPopupOpen && (
          <>
            <div
              onClick={() => setPeriodPopupOpen(false)}
              style={{
                backgroundColor: palette.dark ? 'rgba(0,0,0,0.42)' : 'rgba(17,24,39,0.22)',
              }}
              className="absolute inset-0 z-10"
            />
            <div
              className="absolute z-20"
              style={{
                left: floatingMode ? '22%' : '36%',
                right: floatingMode ? '6px' : '12px',
                bottom: floatingMode ? '36px' : '40px',
              }}
            >
              <HotspotZone
                id="period-popup-overlay"
                tagLabel="PeriodLongPressPopupOverlay"
                showHotspots={showHotspots && featureId === 'ime-period-popup'}
                selectedSubId={selectedSubId}
                onSelectSub={onSelectSub}
              >
                <div
                  style={{
                    backgroundColor: palette.stripBg,
                    borderColor: palette.borderColor,
                  }}
                  className="rounded-[22px] border shadow-xl px-2 py-1.5 space-y-0.5"
                >
                  {activePeriodPopupGrid.map((rowSymbols, rIdx) => (
                    <div key={rIdx} className="grid grid-cols-6 items-center">
                      {rowSymbols.map((sym, cIdx) => {
                        const isSelected =
                          periodSelectedCell[0] === rIdx && periodSelectedCell[1] === cIdx;
                        const isPinnedComma = rIdx === 1 && cIdx === 4;
                        const isPair = sym === '()' || sym === '""' || sym === '<>';
                        return (
                          <button
                            key={`${rIdx}-${cIdx}`}
                            type="button"
                            title={`period_popup_cell_${rIdx}_${cIdx}${isPinnedComma ? ' (koma terkunci)' : ''}`}
                            onMouseEnter={() => setPeriodSelectedCell([rIdx, cIdx])}
                            onClick={() => {
                              insertAtCursor(sym);
                              setPeriodPopupOpen(false);
                              setStatusBanner(
                                lang === 'id'
                                  ? `PeriodPopup: "${sym}" disisipkan${isPinnedComma ? ' (jangkar koma 1,4)' : isPair ? ' (kursor tengah)' : ''}`
                                  : `PeriodPopup: inserted "${sym}"${isPinnedComma ? ' (pinned comma 1,4)' : isPair ? ' (cursor centered)' : ''}`
                              );
                            }}
                            className="h-8 flex items-center justify-center"
                          >
                            <span
                              style={{
                                backgroundColor: isSelected ? palette.accentBg : 'transparent',
                                color: isSelected ? palette.accentContent : palette.keyText,
                              }}
                              className={`w-7 h-7 rounded-full flex items-center justify-center ${isPair ? 'text-[12px]' : 'text-[15px]'} font-medium leading-none transition-colors`}
                            >
                              {sym}
                            </span>
                          </button>
                        );
                      })}
                    </div>
                  ))}
                </div>
              </HotspotZone>
            </div>
          </>
        )}
      </div>

      {/* Floating drag handle */}
      {floatingMode && (
        <HotspotZone
          id="floating-drag-handle"
          tagLabel="floating_drag_handle"
          showHotspots={showHotspots}
          selectedSubId={selectedSubId}
          onSelectSub={onSelectSub}
        >
          <div
            onPointerDown={(e) => {
              e.currentTarget.setPointerCapture(e.pointerId);
              dragStartRef.current = {
                x: e.clientX,
                y: e.clientY,
                origX: floatingOffset.x,
                origY: floatingOffset.y,
              };
            }}
            onPointerMove={(e) => {
              if (!dragStartRef.current) return;
              const dx = e.clientX - dragStartRef.current.x;
              const dy = e.clientY - dragStartRef.current.y;
              setFloatingOffset({
                x: Math.max(-24, Math.min(48, dragStartRef.current.origX + dx)),
                y: Math.max(-70, Math.min(24, dragStartRef.current.origY + dy)),
              });
            }}
            onPointerUp={() => {
              dragStartRef.current = null;
            }}
            style={{
              backgroundColor: palette.stripBg,
              borderColor: palette.borderColor,
              color: palette.keyHintText,
            }}
            className="h-7 border-t flex items-center justify-center gap-1.5 cursor-grab active:cursor-grabbing"
          >
            <GripHorizontal className="w-4 h-4" />
            <span className="text-[10px] font-medium">
              {lang === 'id' ? 'Geser keyboard' : 'Drag keyboard'}
            </span>
          </div>
        </HotspotZone>
      )}
    </div>
  );

  return (
    <div
      style={{ backgroundColor: palette.background, color: palette.onBackground }}
      className="h-full flex flex-col justify-between"
    >
      {/* Top Simulated Editor Area */}
      <div className="p-2.5 space-y-1.5 flex-1 min-h-0 flex flex-col">
        <div className="flex items-center justify-between">
          <span style={{ color: palette.onSurfaceVariant }} className="text-[11px] font-medium">
            {lang === 'id' ? 'Kolom uji ketik aktif' : 'Active editor target'}
          </span>
          <span
            style={{ color: palette.onSurfaceVariant }}
            className="text-[10px] font-mono tabular-nums"
          >
            pos {cursor}/{text.length}
          </span>
        </div>

        <div
          style={{
            backgroundColor: palette.surfaceVariant,
            borderColor: palette.outline,
          }}
          className="rounded-t-md border-b p-2.5 min-h-[64px] text-xs leading-relaxed break-words relative"
        >
          {selectedAll ? (
            <span
              style={{
                backgroundColor: palette.primaryContainer,
                color: palette.onPrimaryContainer,
              }}
              className="rounded px-0.5"
            >
              {text}
            </span>
          ) : (
            <>
              <span>{text.slice(0, cursor)}</span>
              <span
                style={{ backgroundColor: palette.primary }}
                className="inline-block w-0.5 h-4 align-middle mx-0.5 animate-pulse"
              />
              <span>{text.slice(cursor)}</span>
            </>
          )}
        </div>

        {/* Interactive Feature-Specific Scenario Switcher */}
        {featureId === 'ime-suggestions' && (
          <div className="space-y-1.5 pt-1">
            <div style={{ color: palette.onSurfaceVariant }} className="text-[11px] font-medium">
              {lang === 'id' ? 'Simulasi pemicu pintasan:' : 'Shortcut trigger presets:'}
            </div>
            <div className="flex flex-wrap gap-1.5">
              {(Object.keys(DEMO_SUGGESTION_SETS) as (keyof typeof DEMO_SUGGESTION_SETS)[]).map(
                (key) => (
                  <button
                    key={key}
                    type="button"
                    onClick={() => {
                      setSuggestionPreset(key);
                      setSuggestionPage(0);
                      if (suggestionPagerRef.current) suggestionPagerRef.current.scrollLeft = 0;
                      setA2fFromAutocomplete(false);
                      setStatusBanner(null);
                      const sample =
                        key === 'kata'
                          ? 'key'
                          : key === 'pwd'
                            ? 'pwda'
                            : key === 'env'
                              ? 'enva'
                              : 'totpg';
                      setText(sample);
                      setCursor(sample.length);
                    }}
                    style={{
                      backgroundColor:
                        suggestionPreset === key ? palette.primaryContainer : palette.surfaceVariant,
                      color:
                        suggestionPreset === key ? palette.onPrimaryContainer : palette.onSurface,
                      borderColor: suggestionPreset === key ? palette.primary : palette.outline,
                    }}
                    className="px-2 py-1 rounded-lg border text-[11px] font-mono transition-colors"
                  >
                    {key}
                  </button>
                )
              )}
            </div>
            {suggestionPages.length > 1 && (
              <div className="flex items-center justify-between gap-2 pt-0.5">
                <span
                  style={{ color: palette.onSurfaceVariant }}
                  className="text-[10px] font-mono tabular-nums"
                >
                  {lang === 'id'
                    ? `Hal ${suggestionPage + 1}/${suggestionPages.length} · ${activeSuggestions.items.length} saran (geser bilah)`
                    : `Page ${suggestionPage + 1}/${suggestionPages.length} · ${activeSuggestions.items.length} suggestions (swipe bar)`}
                </span>
                <div className="flex gap-1">
                  {suggestionPages.map((_, pIdx) => (
                    <button
                      key={pIdx}
                      type="button"
                      onClick={() => jumpToSuggestionPage(pIdx)}
                      style={{
                        backgroundColor: suggestionPage === pIdx ? palette.primary : palette.surfaceVariant,
                        color: suggestionPage === pIdx ? palette.onPrimary : palette.onSurface,
                        borderColor: palette.outline,
                      }}
                      className="px-2 py-0.5 rounded border text-[10px] font-mono font-semibold"
                    >
                      H{pIdx + 1}
                    </button>
                  ))}
                </div>
              </div>
            )}
          </div>
        )}

        {featureId === 'ime-spacebar' && (
          <div
            style={{
              backgroundColor: palette.surfaceVariant,
              color: palette.onSurfaceVariant,
            }}
            className="rounded-lg px-2.5 py-2 text-[11px] leading-snug"
          >
            {lang === 'id'
              ? 'Geser tombol Spasi ke kiri atau kanan untuk menggerakkan kursor per langkah.'
              : 'Drag the Spacebar left or right to move the cursor step by step.'}
          </div>
        )}

        {featureId === 'ime-period-popup' && (
          <div className="space-y-1.5 pt-1">
            <div className="flex items-center justify-between">
              <span style={{ color: palette.onSurfaceVariant }} className="text-[11px] font-medium">
                {lang === 'id'
                  ? 'Grid ringkas 2×6 (koma terkunci di 1,4)'
                  : 'Compact 2×6 grid (comma pinned at 1,4)'}
              </span>
              <button
                type="button"
                onClick={() => {
                  setPeriodSelectedCell([1, 6]);
                  setPeriodPopupOpen((v) => !v);
                }}
                style={{ color: palette.primary }}
                className="text-[11px] font-semibold"
              >
                {periodPopupOpen
                  ? lang === 'id'
                    ? 'Tutup popup'
                    : 'Close popup'
                  : lang === 'id'
                    ? 'Buka popup'
                    : 'Open popup'}
              </button>
            </div>
          </div>
        )}

        {featureId === 'ime-a2f' && (
          <div
            style={{
              backgroundColor: palette.surfaceVariant,
              color: palette.onSurfaceVariant,
            }}
            className="rounded-lg px-2.5 py-2 text-[11px] leading-snug space-y-1.5"
          >
            <div>
              {lang === 'id'
                ? 'Ketik totpa/totpg untuk pelengkapan domain, atau geser bilah OTP (3 kolom/hal) untuk dekripsi lazy halaman sebelah.'
                : 'Type totpa/totpg for domain autocomplete, or swipe the OTP strip (3 cols/page) to lazy-decrypt the next page.'}
            </div>
            <div className="flex items-center justify-between gap-2">
              <span className="text-[10px] font-mono tabular-nums opacity-85">
                {lang === 'id'
                  ? `Halaman ${a2fPage + 1}/${totpPages.length} (${loadedA2fPages.length} dimuat)`
                  : `Page ${a2fPage + 1}/${totpPages.length} (${loadedA2fPages.length} loaded)`}
              </span>
              <div className="flex gap-1">
                {totpPages.map((_, pIdx) => (
                  <button
                    key={pIdx}
                    type="button"
                    onClick={() => activateA2fPage(pIdx, true)}
                    style={{
                      backgroundColor: a2fPage === pIdx ? palette.primary : palette.surface,
                      color: a2fPage === pIdx ? palette.onPrimary : palette.onSurface,
                      borderColor: palette.outline,
                    }}
                    className="px-2 py-0.5 rounded border text-[10px] font-mono font-semibold"
                  >
                    H{pIdx + 1}
                  </button>
                ))}
              </div>
            </div>
          </div>
        )}
      </div>

      {/* Bottom Keyboard Surface */}
      {isFloating ? (
        <div className="p-2 pb-4 flex justify-center">
          <HotspotZone
            id="floating-container"
            tagLabel="floating_keyboard_container"
            showHotspots={showHotspots}
            selectedSubId={selectedSubId}
            onSelectSub={onSelectSub}
            className="w-full flex justify-center"
          >
            {renderKeyboardShell(true)}
          </HotspotZone>
        </div>
      ) : (
        renderKeyboardShell(false)
      )}
    </div>
  );
}
