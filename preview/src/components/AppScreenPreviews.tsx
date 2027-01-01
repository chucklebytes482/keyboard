import React, { useEffect, useMemo, useState } from 'react';
import {
  ArrowCounterClockwise as RotateCcw,
  ArrowLeft,
  ArrowSquareOut as ExternalLink,
  ArrowsLeftRight as ArrowRightLeft,
  BookOpen,
  Bookmark,
  CaretRight as ChevronRight,
  CheckCircle as CheckCircle2,
  CheckSquare as SquareCheck,
  Code,
  Copy,
  Database,
  Folder,
  FolderOpen,
  FolderPlus,
  Gear as Settings,
  Question,
  House as Home,
  Keyboard,
  Lightning as Bolt,
  Lock,
  MagnifyingGlass as Search,
  PencilSimple as Pencil,
  Plus,
  Shield,
  Shuffle,
  Square,
  Trash as Trash2,
  X,
} from '@phosphor-icons/react';
import { AndroidPalette, HotspotZone, PreviewLang } from './PreviewTheme';
import { ENV_DEMO_VALUES, MFA_ACCOUNTS, SNIP_TEXTS, SNIP_URLS, pickOne } from '../data/publicDemoPool';

interface AppScreenPreviewProps {
  featureId: string;
  palette: AndroidPalette;
  lang: PreviewLang;
  showHotspots: boolean;
  selectedSubId: string | null;
  onSelectSub: (id: string) => void;
  onJumpToFeature?: (featureId: string) => void;
}

const MAIN_FOLDERS = [
  { name: 'snip', icon: Bolt, count: 6, canSub: true },
  { name: 'mfa', icon: Shield, count: 4, canSub: false },
  { name: 'pwd', icon: Lock, count: 28, canSub: true },
  { name: 'env', icon: Code, count: 3, canSub: false },
  { name: 'phrs', icon: Bookmark, count: 2, canSub: false },
  { name: 'tmp', icon: Folder, count: 2, canSub: false },
] as const;

export function AppScreenPreview({
  featureId,
  palette,
  lang,
  showHotspots,
  selectedSubId,
  onSelectSub,
  onJumpToFeature,
}: AppScreenPreviewProps) {
  // SettingsScreen state
  const [imeStatus, setImeStatus] = useState<'ACTIVE_DEFAULT' | 'ENABLED_NOT_DEFAULT' | 'DISABLED'>(
    'ACTIVE_DEFAULT'
  );
  const [testInput, setTestInput] = useState('');

  // DictionaryScreen state
  const [dictFolder, setDictFolder] = useState<string>('');
  const [dictSearch, setDictSearch] = useState('');
  const [pwdGenerated, setPwdGenerated] = useState(false);
  const [selectionMode, setSelectionMode] = useState(false);
  const [selectedIds, setSelectedIds] = useState<string[]>(['e1']);
  const [copiedA2fId, setCopiedA2fId] = useState<string | null>(null);
  const [copiedPwdId, setCopiedPwdId] = useState<string | null>(null);

  // PasskeyAllowlistScreen state
  const [allowlistCustom, setAllowlistCustom] = useState<string[]>(['dev.northwind.browser']);
  const [allowlistPackage, setAllowlistPackage] = useState('');
  const [allowlistFingerprint, setAllowlistFingerprint] = useState('');

  // DeviceBackup state
  const [backupState, setBackupState] = useState<'Locked' | 'Syncing' | 'Unlocked'>('Unlocked');

  // Scaffold preview route
  const [scaffoldRoute, setScaffoldRoute] = useState<'settings' | 'dictionary' | 'passkey_allowlist'>('dictionary');

  // Dialog previews state
  const [entryVariant, setEntryVariant] = useState<'regular' | 'env' | 'totp' | 'phrs'>('totp');
  const [envLockedPreview, setEnvLockedPreview] = useState(false);
  const demoEnv = useMemo(() => pickOne(ENV_DEMO_VALUES), []);
  const demoMfa = useMemo(() => {
    const start = Math.floor(Math.random() * MFA_ACCOUNTS.length);
    return [MFA_ACCOUNTS[start], MFA_ACCOUNTS[(start + 1) % MFA_ACCOUNTS.length]] as const;
  }, []);
  const demoSnipText = useMemo(() => pickOne(SNIP_TEXTS), []);
  const demoSnipUrl = useMemo(() => pickOne(SNIP_URLS), []);
  const [envDemoWord, setEnvDemoWord] = useState<string>(() => demoEnv);
  const [envDemoShortcut, setEnvDemoShortcut] = useState('');
  const [folderDialogTab, setFolderDialogTab] = useState<'name' | 'move' | 'delete'>('move');

  useEffect(() => {
    if (selectedSubId === 'frasa-viewer') {
      setEntryVariant('phrs');
    } else if (selectedSubId === 'entry-fields') {
      setEntryVariant((prev) => (prev === 'phrs' ? 'totp' : prev));
    } else if (selectedSubId === 'dlg-folder-name') {
      setFolderDialogTab('name');
    } else if (selectedSubId === 'dlg-move-sub') {
      setFolderDialogTab('move');
    } else if (selectedSubId === 'dlg-confirm-del') {
      setFolderDialogTab('delete');
    } else if (selectedSubId === 'dict-selection') {
      setSelectionMode(true);
    }
  }, [selectedSubId]);

  // ==================== 1. SETTINGS SCREEN ====================
  if (featureId === 'screen-settings') {
    const statusDotColor =
      imeStatus === 'ACTIVE_DEFAULT'
        ? palette.success
        : imeStatus === 'ENABLED_NOT_DEFAULT'
          ? palette.warning
          : palette.error;
    const statusLabel =
      imeStatus === 'ACTIVE_DEFAULT'
        ? lang === 'id'
          ? 'Keyboard aktif sebagai utama'
          : 'Keyboard is active default'
        : imeStatus === 'ENABLED_NOT_DEFAULT'
          ? lang === 'id'
            ? 'Aktif, pilih sebagai keyboard utama'
            : 'Enabled, choose as default'
          : lang === 'id'
            ? 'Aktifkan Keyboard di setelan sistem'
            : 'Enable Keyboard in system settings';

    return (
      <div
        style={{ backgroundColor: palette.background, color: palette.onBackground }}
        className="h-full flex flex-col overflow-hidden"
      >
        {/* Top App Bar */}
        <div
          style={{ borderColor: palette.outline }}
          className="h-10 px-4 flex items-center justify-start border-b shrink-0"
        >
          <span className="text-sm font-medium tracking-tight">
            {lang === 'id' ? 'Setelan Keyboard' : 'Keyboard Settings'}
          </span>
        </div>

        {/* Settings LazyColumn (borderless flat list, HeliBoard/OpenKeychain style) */}
        <div className="flex-1 overflow-y-auto pb-2">
          {/* 1. Cadangan Perangkat */}
          <HotspotZone
            id="row-backup"
            tagLabel="open_device_backup_sheet_button"
            showHotspots={showHotspots}
            selectedSubId={selectedSubId}
            onSelectSub={onSelectSub}
          >
            <button
              type="button"
              onClick={() => onJumpToFeature?.('screen-backup')}
              className="w-full min-h-[56px] px-4 py-2.5 flex items-center gap-3 text-left transition-colors"
            >
              <Database style={{ color: palette.onSurface }} className="w-6 h-6 shrink-0" />
              <div className="flex-1 min-w-0">
                <div className="text-[13px] font-medium truncate">
                  {lang === 'id' ? 'Cadangan Perangkat' : 'Device Backup'}
                </div>
                <div style={{ color: palette.onSurfaceVariant }} className="text-[11px] truncate">
                  {lang === 'id' ? 'Berkas OpenPGP (.pgp) terenkripsi' : 'Encrypted OpenPGP (.pgp) file'}
                </div>
              </div>
              <ChevronRight style={{ color: palette.onSurfaceVariant }} className="w-4 h-4 shrink-0" />
            </button>
          </HotspotZone>

          {/* 2. Web Panduan */}
          <HotspotZone
            id="row-guide"
            tagLabel="home_guide_card"
            showHotspots={showHotspots}
            selectedSubId={selectedSubId}
            onSelectSub={onSelectSub}
          >
            <div className="w-full min-h-[56px] px-4 py-2.5 flex items-center gap-3">
              <Question style={{ color: palette.onSurface }} className="w-6 h-6 shrink-0" />
              <div className="flex-1 min-w-0">
                <div className="text-[13px] font-medium truncate">
                  {lang === 'id' ? 'Web panduan' : 'Guide website'}
                </div>
                <div style={{ color: palette.onSurfaceVariant }} className="text-[11px] truncate">
                  {lang === 'id' ? 'Panduan & arti ikon · runee.fun' : 'Guide & icon meanings · runee.fun'}
                </div>
              </div>
              <ExternalLink style={{ color: palette.onSurfaceVariant }} className="w-3.5 h-3.5 shrink-0" />
            </div>
          </HotspotZone>

          <div style={{ backgroundColor: palette.outline }} className="h-px mx-4 my-1" />

          {/* 3. ImeStatusSection (flat section without outer card border) */}
          <HotspotZone
            id="section-ime-status"
            tagLabel="ImeStatusSection"
            showHotspots={showHotspots}
            selectedSubId={selectedSubId}
            onSelectSub={onSelectSub}
          >
            <div className="px-4 py-2.5 space-y-2">
              <div className="flex items-center gap-2.5">
                <span
                  style={{ backgroundColor: statusDotColor }}
                  className="w-2 h-2 rounded-full shrink-0"
                />
                <span className="text-[12px] font-medium flex-1 truncate">{statusLabel}</span>
                {imeStatus === 'ACTIVE_DEFAULT' && (
                  <CheckCircle2 style={{ color: palette.success }} className="w-4 h-4 shrink-0" />
                )}
              </div>
              <div className="grid grid-cols-2 gap-2">
                <button
                  type="button"
                  onClick={() =>
                    setImeStatus((s) =>
                      s === 'ACTIVE_DEFAULT'
                        ? 'ENABLED_NOT_DEFAULT'
                        : s === 'ENABLED_NOT_DEFAULT'
                          ? 'DISABLED'
                          : 'ACTIVE_DEFAULT'
                    )
                  }
                  style={{
                    borderColor: palette.outline,
                    backgroundColor: 'transparent',
                    color: palette.onSurface,
                  }}
                  className="h-8 rounded-[10px] border text-[11px] font-medium flex items-center justify-center gap-1.5"
                >
                  <Settings className="w-3.5 h-3.5" />
                  <span>{lang === 'id' ? '1. Aktifkan' : '1. Enable'}</span>
                </button>
                <button
                  type="button"
                  onClick={() => setImeStatus('ACTIVE_DEFAULT')}
                  style={{ backgroundColor: palette.primary, color: palette.onPrimary }}
                  className="h-8 rounded-[10px] text-[11px] font-medium flex items-center justify-center gap-1.5"
                >
                  <Keyboard className="w-3.5 h-3.5" />
                  <span>{lang === 'id' ? '2. Pilih' : '2. Select'}</span>
                </button>
              </div>
            </div>
          </HotspotZone>

          {/* 4. Kolom Uji Ketik (flat surfaceVariant underline) */}
          <HotspotZone
            id="typing-field"
            tagLabel="settings_typing_field"
            showHotspots={showHotspots}
            selectedSubId={selectedSubId}
            onSelectSub={onSelectSub}
          >
            <div className="px-4 pb-2.5 pt-1">
              <div
                style={{
                  backgroundColor: palette.surfaceVariant,
                  borderColor: palette.outline,
                }}
                className="border-b px-3 py-2 space-y-0.5 rounded-t-md"
              >
                <div style={{ color: palette.onSurfaceVariant }} className="text-[10px]">
                  {lang === 'id' ? 'Coba mengetik di sini' : 'Try typing here'}
                </div>
                <textarea
                  rows={1}
                  value={testInput}
                  onChange={(e) => setTestInput(e.target.value)}
                  placeholder={lang === 'id' ? 'Ketik sesuatu...' : 'Type something...'}
                  style={{ color: palette.onSurface }}
                  className="w-full bg-transparent text-xs outline-none resize-none placeholder:opacity-50"
                />
              </div>
            </div>
          </HotspotZone>

          <div style={{ backgroundColor: palette.outline }} className="h-px mx-4 my-1" />

          {/* 5. Kamus Pribadi */}
          <HotspotZone
            id="row-dictionary"
            tagLabel="open_dictionary_menu_button"
            showHotspots={showHotspots}
            selectedSubId={selectedSubId}
            onSelectSub={onSelectSub}
          >
            <button
              type="button"
              onClick={() => onJumpToFeature?.('screen-dictionary')}
              className="w-full min-h-[56px] px-4 py-2.5 flex items-center gap-3 text-left transition-colors"
            >
              <BookOpen style={{ color: palette.onSurface }} className="w-6 h-6 shrink-0" />
              <div className="flex-1 min-w-0">
                <div className="text-[13px] font-medium truncate">
                  {lang === 'id' ? 'Kamus Pribadi' : 'Personal Dictionary'}
                </div>
                <div style={{ color: palette.onSurfaceVariant }} className="text-[11px] tabular-nums">
                  {lang === 'id' ? '50 kata · 35 pintasan' : '50 words · 35 shortcuts'}
                </div>
              </div>
              <ChevronRight style={{ color: palette.onSurfaceVariant }} className="w-4 h-4 shrink-0" />
            </button>
          </HotspotZone>

          {/* 6. Allowlist Passkey */}
          <HotspotZone
            id="row-allowlist"
            tagLabel="open_passkey_allowlist_button"
            showHotspots={showHotspots}
            selectedSubId={selectedSubId}
            onSelectSub={onSelectSub}
          >
            <button
              type="button"
              onClick={() => onJumpToFeature?.('screen-passkey-allowlist')}
              className="w-full min-h-[56px] px-4 py-2.5 flex items-center gap-3 text-left transition-colors"
            >
              <Shield style={{ color: palette.onSurface }} className="w-6 h-6 shrink-0" />
              <div className="flex-1 min-w-0">
                <div className="text-[13px] font-medium truncate">
                  {lang === 'id' ? 'Allowlist Passkey' : 'Passkey Allowlist'}
                </div>
                <div style={{ color: palette.onSurfaceVariant }} className="text-[11px] tabular-nums">
                  {lang === 'id' ? '7 bawaan · 1 kustom' : '7 built-in · 1 custom'}
                </div>
              </div>
              <ChevronRight style={{ color: palette.onSurfaceVariant }} className="w-4 h-4 shrink-0" />
            </button>
          </HotspotZone>

          <div style={{ backgroundColor: palette.outline }} className="h-px mx-4 my-1" />

          {/* 7. Lisensi Sumber Terbuka */}
          <HotspotZone
            id="row-licenses"
            tagLabel="settings_licenses_row"
            showHotspots={showHotspots}
            selectedSubId={selectedSubId}
            onSelectSub={onSelectSub}
          >
            <div className="w-full min-h-[56px] px-4 py-2.5 flex items-center gap-3">
              <Code style={{ color: palette.onSurface }} className="w-6 h-6 shrink-0" />
              <div className="flex-1 min-w-0">
                <div className="text-[13px] font-medium truncate">
                  {lang === 'id' ? 'Lisensi Sumber Terbuka' : 'Open-Source Licenses'}
                </div>
                <div style={{ color: palette.onSurfaceVariant }} className="text-[11px] truncate">
                  Geist (OFL-1.1) • Phosphor Icons (MIT)
                </div>
              </div>
            </div>
          </HotspotZone>

        </div>
      </div>
    );
  }

  // ==================== 2. DICTIONARY SCREEN ====================
  if (featureId === 'screen-dictionary') {
    const inSubfolderParent = dictFolder === 'pwd' || dictFolder === 'snip';
    const inPwd = dictFolder === 'pwd';
    const inTrash = dictFolder === 'tmp';

    const sampleEntries: {
      id: string;
      title: string;
      sub: string;
      shortcut?: string;
      a2f?: string;
    }[] =
      dictFolder === 'mfa'
        ? [
            { id: 'e1', title: demoMfa[0].site, sub: demoMfa[0].email, shortcut: demoMfa[0].shortcut, a2f: demoMfa[0].code },
            { id: 'e2', title: demoMfa[1].site, sub: demoMfa[1].email, shortcut: demoMfa[1].shortcut, a2f: demoMfa[1].code },
          ]
        : dictFolder === 'snip'
          ? [
              { id: 'e1', title: demoSnipUrl, sub: 'snip/kerja' },
              { id: 'e2', title: demoSnipText, sub: 'snip' },
            ]
          : dictFolder === 'pwd'
            ? [
                { id: 'e1', title: 'Akrt728194!', sub: 'pwd/kerja', shortcut: 'pwda' },
                { id: 'e2', title: 'Bmnp402918!', sub: 'pwd/kerja', shortcut: 'pwdb' },
              ]
            : dictFolder === 'env'
              ? [
                  { id: 'e1', title: demoEnv, sub: 'env · terbaru', shortcut: 'apik' },
                  { id: 'e2', title: 'APP_URL=https://runee.fun/keyboard/', sub: 'env' },
                ]
              : [
                  { id: 'e1', title: demoSnipUrl, sub: 'snip' },
                  { id: 'e2', title: demoMfa[0].site, sub: `mfa · ${demoMfa[0].email}`, shortcut: demoMfa[0].shortcut, a2f: demoMfa[0].code },
                ];

    const toggleSelectId = (id: string) => {
      setSelectedIds((prev) => (prev.includes(id) ? prev.filter((x) => x !== id) : [...prev, id]));
    };

    return (
      <div
        style={{ backgroundColor: palette.background, color: palette.onBackground }}
        className="h-full flex flex-col overflow-hidden"
      >
        {/* Top bar */}
        <div
          style={{ borderColor: palette.outline, backgroundColor: palette.background }}
          className="h-10 px-3 flex items-center justify-between border-b shrink-0"
        >
          <button
            type="button"
            onClick={() => setDictFolder('')}
            style={{ color: palette.onSurface }}
            className="w-8 h-8 flex items-center justify-center"
          >
            <ArrowLeft className="w-4 h-4" />
          </button>
          <span className="text-[13px] font-medium tracking-tight">
            {lang === 'id' ? 'Kamus Pribadi' : 'Personal Dictionary'}
          </span>
          <button
            type="button"
            onClick={() => setSelectionMode((v) => !v)}
            style={{
              color: selectionMode ? palette.primary : palette.onSurfaceVariant,
            }}
            className="text-[11px] font-medium px-2 py-1 rounded-[10px] transition-colors"
          >
            {selectionMode ? (lang === 'id' ? 'Batal' : 'Done') : lang === 'id' ? 'Pilih' : 'Select'}
          </button>
        </div>

        <div className="flex-1 overflow-y-auto pb-2">
          {/* Search Input (flat surfaceVariant underline, no 4-sided card border) */}
          <HotspotZone
            id="dict-search"
            tagLabel="dictionary_search_input"
            showHotspots={showHotspots}
            selectedSubId={selectedSubId}
            onSelectSub={onSelectSub}
          >
            <div className="px-4 pt-2.5 pb-1.5">
              <div
                style={{
                  backgroundColor: palette.surfaceVariant,
                  borderColor: dictSearch ? palette.primary : palette.outline,
                }}
                className="flex items-center gap-2 px-3 h-8 border-b rounded-t-md transition-colors"
              >
                <Search style={{ color: palette.onSurfaceVariant }} className="w-3.5 h-3.5 shrink-0" />
                <input
                  type="text"
                  value={dictSearch}
                  onChange={(e) => setDictSearch(e.target.value)}
                  placeholder={lang === 'id' ? 'Cari… coba folder:mfa has:totp' : 'Search… try folder:mfa has:totp'}
                  style={{ color: palette.onSurface }}
                  className="bg-transparent text-xs flex-1 outline-none placeholder:opacity-60"
                />
                {dictSearch && (
                  <button
                    type="button"
                    onClick={() => setDictSearch('')}
                    style={{ color: palette.onSurfaceVariant }}
                  >
                    <X className="w-3.5 h-3.5" />
                  </button>
                )}
              </div>
            </div>
          </HotspotZone>

          {dictSearch && (
            <div
              style={{ color: palette.onSurfaceVariant }}
              className="px-4 pb-1.5 text-[10px]"
              title="dictionary_search_results"
            >
              {lang === 'id'
                ? `${sampleEntries.length} hasil · sesuai posisi folder`
                : `${sampleEntries.length} results · scoped to folder position`}
            </div>
          )}

          {/* SelectionActionBar OR Unified Breadcrumb + Borderless Action Toolbar */}
          {selectionMode ? (
            <HotspotZone
              id="dict-selection"
              tagLabel="SelectionActionBar"
              showHotspots={showHotspots}
              selectedSubId={selectedSubId}
              onSelectSub={onSelectSub}
            >
              <div
                style={{
                  backgroundColor: palette.surfaceVariant,
                  color: palette.onSurface,
                  borderColor: palette.outline,
                }}
                className="border-y px-4 py-2 flex items-center justify-between"
              >
                <div className="flex items-center gap-2">
                  <button type="button" onClick={() => setSelectionMode(false)}>
                    <X className="w-3.5 h-3.5" />
                  </button>
                  <span className="text-xs font-medium tabular-nums">
                    {selectedIds.length} {lang === 'id' ? 'dipilih' : 'selected'}
                  </span>
                </div>
                <div className="flex items-center gap-1.5">
                  {inTrash && (
                    <button type="button" title="restore_selected_button" className="p-1">
                      <RotateCcw className="w-3.5 h-3.5" />
                    </button>
                  )}
                  {inSubfolderParent && (
                    <button type="button" title="move_selected_button" className="p-1">
                      <ArrowRightLeft className="w-3.5 h-3.5" />
                    </button>
                  )}
                  <button
                    type="button"
                    title="delete_selected_button"
                    style={{ color: palette.error }}
                    className="p-1"
                  >
                    <Trash2 className="w-3.5 h-3.5" />
                  </button>
                </div>
              </div>
            </HotspotZone>
          ) : (
            <div
              style={{ borderColor: palette.outline }}
              className="px-4 py-1.5 border-b flex items-center justify-between gap-2"
            >
              <HotspotZone
                id="dict-breadcrumb"
                tagLabel="FolderBreadcrumbBar"
                showHotspots={showHotspots}
                selectedSubId={selectedSubId}
                onSelectSub={onSelectSub}
                className="min-w-0 flex-1"
              >
                <div className="flex items-center gap-1 text-[11px] min-w-0">
                  <button
                    type="button"
                    onClick={() => setDictFolder('')}
                    style={{ color: dictFolder ? palette.onSurfaceVariant : palette.onSurface }}
                    className="flex items-center gap-1 font-medium shrink-0"
                  >
                    <Home className="w-3.5 h-3.5" />
                    <span>{lang === 'id' ? 'Utama' : 'Main'}</span>
                  </button>
                  {dictFolder ? (
                    <>
                      <ChevronRight style={{ color: palette.onSurfaceVariant }} className="w-3 h-3 shrink-0" />
                      <span
                        style={{ color: palette.onSurface }}
                        className="font-medium font-mono text-[11px] truncate"
                      >
                        {dictFolder}
                      </span>
                    </>
                  ) : (
                    <span style={{ color: palette.onSurfaceVariant }} className="text-[11px] tabular-nums ml-1 truncate">
                      · 50 {lang === 'id' ? 'kata' : 'words'}
                    </span>
                  )}
                </div>
              </HotspotZone>

              <HotspotZone
                id="dict-actions"
                tagLabel="add_*_button"
                showHotspots={showHotspots}
                selectedSubId={selectedSubId}
                onSelectSub={onSelectSub}
                className="shrink-0"
              >
                <div className="flex items-center gap-1">
                  {!dictFolder && (
                    <button
                      type="button"
                      title="add_folder_button"
                      style={{ color: palette.onSurfaceVariant }}
                      className="w-7 h-7 flex items-center justify-center"
                    >
                      <FolderPlus className="w-4 h-4" />
                    </button>
                  )}
                  {inPwd && !pwdGenerated && (
                    <button
                      type="button"
                      title="add_generator_button"
                      onClick={() => setPwdGenerated(true)}
                      style={{ color: palette.onSurface }}
                      className="w-7 h-7 flex items-center justify-center"
                    >
                      <Shuffle className="w-4 h-4" />
                    </button>
                  )}
                  {inSubfolderParent && (
                    <button
                      type="button"
                      title="add_subfolder_button"
                      style={{ color: palette.onSurfaceVariant }}
                      className="w-7 h-7 flex items-center justify-center"
                    >
                      <FolderOpen className="w-4 h-4" />
                    </button>
                  )}
                  <button
                    type="button"
                    title="add_dictionary_button"
                    onClick={() => onJumpToFeature?.('dialog-entry')}
                    style={{ backgroundColor: palette.primary, color: palette.onPrimary }}
                    className="w-7 h-7 rounded-full flex items-center justify-center"
                  >
                    <Plus className="w-3.5 h-3.5" />
                  </button>
                </div>
              </HotspotZone>
            </div>
          )}

          {/* Grid ubin folder besar (root): mengisi sekitar 70% tinggi,
              menyisakan sekitar 30% bagian bawah kosong. */}
          {!dictFolder && !dictSearch && (
            <HotspotZone
              id="dict-folder-grid"
              tagLabel="FolderTile"
              showHotspots={showHotspots}
              selectedSubId={selectedSubId}
              onSelectSub={onSelectSub}
            >
              <div className="px-4 pt-2 grid grid-cols-2 gap-2.5" style={{ height: '70%' }}>
                {MAIN_FOLDERS.map((f) => {
                  const Icon = f.icon;
                  return (
                    <button
                      key={f.name}
                      type="button"
                      onClick={() => setDictFolder(f.name)}
                      style={{ backgroundColor: palette.surfaceVariant, color: palette.onSurface }}
                      className="rounded-[10px] px-3.5 py-3 flex flex-col items-start justify-center gap-2 text-left min-h-[112px]"
                    >
                      <Icon style={{ color: palette.onSurface }} className="w-10 h-10 shrink-0" />
                      <span className="min-w-0 w-full">
                        <span className="block text-[15px] font-mono font-semibold leading-tight line-clamp-2 break-words">
                          {f.name}
                        </span>
                        <span
                          style={{ color: palette.onSurfaceVariant }}
                          className="block text-[11px] tabular-nums"
                        >
                          {f.count} {lang === 'id' ? 'kata' : 'words'}
                        </span>
                      </span>
                    </button>
                  );
                })}
              </div>
            </HotspotZone>
          )}

          {/* Inside folder or search: borderless flat subfolders + entries with hairline dividers */}
          {(dictFolder || dictSearch) && (
            <div>
              {inSubfolderParent && (
                <HotspotZone
                  id="dict-folder-grid"
                  tagLabel="FolderTile (Subfolder)"
                  showHotspots={showHotspots}
                  selectedSubId={selectedSubId}
                  onSelectSub={onSelectSub}
                >
                  {/* Ubin subfolder vertikal ringkas: ikon atas, nama selebar
                      ubin, pensil kecil di sudut atas. */}
                  <div className="px-4 pt-2 pb-2.5 grid grid-cols-2 gap-2.5">
                    {dictFolder === 'snip' && (
                      <div
                        style={{ backgroundColor: palette.surfaceVariant, color: palette.onSurface }}
                        className="relative rounded-[10px] px-3.5 py-3 h-[132px] flex flex-col items-start justify-center gap-2"
                      >
                        <Folder style={{ color: palette.onSurface }} className="w-10 h-10 shrink-0" />
                        <span className="min-w-0 w-full">
                          <span className="block text-[15px] font-semibold leading-tight line-clamp-2 break-words">
                            tautan
                          </span>
                          <span
                            style={{ color: palette.onSurfaceVariant }}
                            className="block text-[11px] tabular-nums"
                          >
                            1 {lang === 'id' ? 'kata' : 'word'}
                          </span>
                        </span>
                      </div>
                    )}
                    {dictFolder === 'pwd' &&
                      pwdGenerated &&
                      ['8', '12', '24'].map((len) => (
                        <div
                          key={len}
                          style={{ backgroundColor: palette.surfaceVariant, color: palette.onSurface }}
                          className="relative rounded-[10px] px-3.5 py-3 h-[132px] flex flex-col items-start justify-center gap-2"
                        >
                          <Lock style={{ color: palette.onSurface }} className="w-10 h-10 shrink-0" />
                          <span className="min-w-0 w-full">
                            <span className="block text-[15px] font-mono font-semibold leading-tight line-clamp-2 break-words">
                              {len}
                            </span>
                            <span
                              style={{ color: palette.onSurfaceVariant }}
                              className="block text-[11px] tabular-nums"
                            >
                              26 {lang === 'id' ? 'kata' : 'words'}
                            </span>
                          </span>
                        </div>
                      ))}
                    <div
                      style={{ backgroundColor: palette.surfaceVariant, color: palette.onSurface }}
                      className="relative rounded-[10px] px-3.5 py-3 h-[132px] flex flex-col items-start justify-center gap-2"
                    >
                      <Folder style={{ color: palette.onSurface }} className="w-10 h-10 shrink-0" />
                      <button
                        type="button"
                        title="folder_rename"
                        style={{ color: palette.onSurfaceVariant }}
                        className="absolute top-1.5 right-1.5 w-9 h-9 flex items-center justify-center"
                      >
                        <Pencil className="w-[18px] h-[18px]" />
                      </button>
                      <span className="min-w-0 w-full">
                        <span className="block text-[15px] font-semibold leading-tight line-clamp-2 break-words">
                          {dictFolder === 'pwd' ? 'kerja' : 'tautan-panjang-sekali'}
                        </span>
                        <span
                          style={{ color: palette.onSurfaceVariant }}
                          className="block text-[11px] tabular-nums"
                        >
                          4 {lang === 'id' ? 'kata' : 'words'}
                        </span>
                      </span>
                    </div>
                  </div>
                </HotspotZone>
              )}

              <HotspotZone
                id="dict-item-row"
                tagLabel="DictionaryItemRow"
                showHotspots={showHotspots}
                selectedSubId={selectedSubId}
                onSelectSub={onSelectSub}
              >
                <div>
                  {sampleEntries.map((entry) => {
                    const checked = selectedIds.includes(entry.id);
                    return (
                      <div
                        key={entry.id}
                        onClick={() => selectionMode && toggleSelectId(entry.id)}
                        style={{
                          backgroundColor: checked && selectionMode ? palette.surfaceVariant : 'transparent',
                          borderColor: palette.outline,
                          borderLeftColor: checked && selectionMode ? palette.primary : 'transparent',
                        }}
                        className="border-b border-l-2 px-4 py-2.5 flex items-center gap-2.5 transition-colors"
                      >
                        {selectionMode && (
                          <span style={{ color: palette.primary }} className="shrink-0">
                            {checked ? <SquareCheck className="w-4 h-4" /> : <Square className="w-4 h-4" />}
                          </span>
                        )}
                        <div className="flex-1 min-w-0">
                          <div className="text-[13px] font-medium truncate">{entry.title}</div>
                          <div className="mt-0.5 flex items-center gap-2 min-w-0">
                            <span
                              style={{ color: palette.onSurfaceVariant }}
                              className="text-[11px] truncate"
                            >
                              {entry.sub}
                            </span>
                            {entry.shortcut && (
                              <span
                                style={{ color: palette.onSurfaceVariant }}
                                className="font-mono text-[10px] shrink-0"
                              >
                                · {entry.shortcut}
                              </span>
                            )}
                          </div>
                        </div>
                        {'a2f' in entry && entry.a2f && (
                          <button
                            type="button"
                            onClick={(e) => {
                              if (selectionMode) return;
                              e.stopPropagation();
                              const digits = entry.a2f!.replace(/\s+/g, '');
                              navigator.clipboard?.writeText(digits).catch(() => {});
                              setCopiedA2fId(entry.id);
                              window.setTimeout(() => {
                                setCopiedA2fId((prev) => (prev === entry.id ? null : prev));
                              }, 320);
                            }}
                            style={{
                              color: copiedA2fId === entry.id ? palette.onPrimary : palette.onSurface,
                              backgroundColor:
                                copiedA2fId === entry.id ? palette.primary : palette.surfaceVariant,
                              transform: copiedA2fId === entry.id ? 'scale(0.95)' : 'scale(1)',
                            }}
                            className="font-mono text-[11px] font-semibold tabular-nums shrink-0 rounded-[10px] px-2 py-1 transition-all duration-150"
                          >
                            {entry.a2f}
                          </button>
                        )}
                        {!selectionMode && inPwd && (
                          <button
                            type="button"
                            title="pwd_copy_button"
                            onClick={(e) => {
                              e.stopPropagation();
                              navigator.clipboard?.writeText(entry.title).catch(() => {});
                              setCopiedPwdId(entry.id);
                              window.setTimeout(() => {
                                setCopiedPwdId((prev) => (prev === entry.id ? null : prev));
                              }, 320);
                            }}
                            style={{
                              color: copiedPwdId === entry.id ? palette.onPrimary : palette.onSurfaceVariant,
                              backgroundColor:
                                copiedPwdId === entry.id ? palette.primary : 'transparent',
                              transform: copiedPwdId === entry.id ? 'scale(0.95)' : 'scale(1)',
                            }}
                            className="w-7 h-7 rounded-[10px] flex items-center justify-center shrink-0 transition-all duration-150"
                          >
                            <Copy className="w-3.5 h-3.5" />
                          </button>
                        )}
                      </div>
                    );
                  })}
                </div>
              </HotspotZone>
            </div>
          )}
        </div>
      </div>
    );
  }

  // ==================== 3. PASSKEY ALLOWLIST SCREEN ====================
  if (featureId === 'screen-passkey-allowlist') {
    const builtIn = [
      'com.android.chrome',
      'com.chrome.beta',
      'org.mozilla.firefox',
      'com.microsoft.emmx',
      'com.brave.browser',
      'com.vivaldi.browser',
      'org.cromite.cromite',
    ];
    const fingerprintDemo = 'AA:BB:CC:DD:EE:FF:00:11:22:33:44:55:66:77:88:99:' +
      'AA:BB:CC:DD:EE:FF:00:11:22:33:44:55:66:77:88:99';
    return (
      <div
        style={{ backgroundColor: palette.background, color: palette.onBackground }}
        className="h-full flex flex-col overflow-hidden"
      >
        <div
          style={{ borderColor: palette.outline }}
          className="h-10 px-3 flex items-center gap-2 border-b shrink-0"
        >
          <button
            type="button"
            onClick={() => onJumpToFeature?.('screen-settings')}
            style={{ color: palette.onSurface }}
            className="w-8 h-8 flex items-center justify-center"
          >
            <ArrowLeft className="w-4 h-4" />
          </button>
          <span className="text-[13px] font-medium tracking-tight">
            {lang === 'id' ? 'Allowlist Passkey' : 'Passkey Allowlist'}
          </span>
        </div>

        <div className="flex-1 overflow-y-auto pb-3">
          <HotspotZone
            id="allowlist-warning"
            tagLabel="passkey_allowlist_warning"
            showHotspots={showHotspots}
            selectedSubId={selectedSubId}
            onSelectSub={onSelectSub}
          >
            <div className="px-4 py-2.5 flex items-start gap-3">
              <Shield style={{ color: palette.onSurface }} className="w-6 h-6 shrink-0" />
              <p style={{ color: palette.onSurfaceVariant }} className="text-[11px] leading-snug">
                {lang === 'id'
                  ? 'Hanya tambahkan aplikasi browser yang benar-benar dipercaya. Aplikasi terdaftar dapat meminta passkey untuk situs yang dibukanya.'
                  : 'Only add browser apps you fully trust. A listed app can request passkeys for websites it opens.'}
              </p>
            </div>
          </HotspotZone>

          <div className="px-4 pt-2 pb-1 text-[13px] font-medium">
            {lang === 'id' ? 'Bawaan' : 'Built-in'}
          </div>
          <HotspotZone
            id="allowlist-built-in"
            tagLabel="passkey_allowlist_built_in_<package>"
            showHotspots={showHotspots}
            selectedSubId={selectedSubId}
            onSelectSub={onSelectSub}
          >
            <div>
              {builtIn.map((pkg) => (
                <div key={pkg} className="min-h-[56px] px-4 py-2 flex items-center gap-3">
                  <Lock style={{ color: palette.onSurface }} className="w-6 h-6 shrink-0" />
                  <div className="flex-1 min-w-0">
                    <div className="text-[12px] font-medium truncate">{pkg}</div>
                    <div
                      style={{ color: palette.onSurfaceVariant }}
                      className="text-[9px] font-mono break-all leading-tight"
                    >
                      {fingerprintDemo}
                    </div>
                  </div>
                </div>
              ))}
            </div>
          </HotspotZone>

          <div style={{ backgroundColor: palette.outline }} className="h-px mx-4 my-2" />
          <div className="px-4 pt-1 pb-1 text-[13px] font-medium">
            {lang === 'id' ? 'Kustom' : 'Custom'}
          </div>
          <HotspotZone
            id="allowlist-custom"
            tagLabel="passkey_allowlist_custom_<package>"
            showHotspots={showHotspots}
            selectedSubId={selectedSubId}
            onSelectSub={onSelectSub}
          >
            <div>
              {allowlistCustom.length === 0 ? (
                <div
                  style={{ color: palette.onSurfaceVariant }}
                  className="px-4 py-2.5 text-[11px]"
                >
                  {lang === 'id' ? 'Belum ada aplikasi kustom.' : 'No custom apps yet.'}
                </div>
              ) : (
                allowlistCustom.map((pkg) => (
                  <div key={pkg} className="min-h-[56px] px-4 py-2 flex items-center gap-3">
                    <Lock style={{ color: palette.onSurface }} className="w-6 h-6 shrink-0" />
                    <div className="flex-1 min-w-0">
                      <div className="text-[12px] font-medium truncate">{pkg}</div>
                      <div
                        style={{ color: palette.onSurfaceVariant }}
                        className="text-[9px] font-mono break-all leading-tight"
                      >
                        {fingerprintDemo}
                      </div>
                    </div>
                    <button
                      type="button"
                      title="passkey_allowlist_delete"
                      onClick={() =>
                        setAllowlistCustom((prev) => prev.filter((x) => x !== pkg))
                      }
                      style={{ color: palette.error }}
                      className="w-10 h-10 flex items-center justify-center shrink-0"
                    >
                      <Trash2 className="w-5 h-5" />
                    </button>
                  </div>
                ))
              )}
            </div>
          </HotspotZone>

          <div style={{ backgroundColor: palette.outline }} className="h-px mx-4 my-2" />
          <div className="px-4 pt-1 pb-1 text-[13px] font-medium">
            {lang === 'id' ? 'Tambah aplikasi browser' : 'Add browser app'}
          </div>
          <HotspotZone
            id="allowlist-add-form"
            tagLabel="passkey_allowlist_add_button"
            showHotspots={showHotspots}
            selectedSubId={selectedSubId}
            onSelectSub={onSelectSub}
          >
            <div className="px-4 py-2 space-y-2.5">
              <div
                style={{ backgroundColor: palette.surfaceVariant, borderColor: palette.outline }}
                className="border-b rounded-t-md px-3 py-1.5"
              >
                <div style={{ color: palette.onSurfaceVariant }} className="text-[10px]">
                  {lang === 'id' ? 'Nama paket aplikasi' : 'App package name'}
                </div>
                <input
                  type="text"
                  value={allowlistPackage}
                  onChange={(e) => setAllowlistPackage(e.target.value)}
                  placeholder="dev.northwind.browser"
                  style={{ color: palette.onSurface }}
                  className="w-full bg-transparent text-xs outline-none placeholder:opacity-50"
                />
              </div>
              <div
                style={{ backgroundColor: palette.surfaceVariant, borderColor: palette.outline }}
                className="border-b rounded-t-md px-3 py-1.5"
              >
                <div style={{ color: palette.onSurfaceVariant }} className="text-[10px]">
                  {lang === 'id'
                    ? 'Sidik jari sertifikat SHA-256'
                    : 'SHA-256 certificate fingerprint'}
                </div>
                <textarea
                  rows={2}
                  value={allowlistFingerprint}
                  onChange={(e) => setAllowlistFingerprint(e.target.value)}
                  placeholder="AA:BB:CC:\u2026"
                  style={{ color: palette.onSurface }}
                  className="w-full bg-transparent text-xs font-mono outline-none resize-none placeholder:opacity-50"
                />
              </div>
              <button
                type="button"
                onClick={() => {
                  const pkg = allowlistPackage.trim().toLowerCase();
                  if (pkg && !allowlistCustom.includes(pkg)) {
                    setAllowlistCustom((prev) => [...prev, pkg]);
                    setAllowlistPackage('');
                    setAllowlistFingerprint('');
                  }
                }}
                style={{ backgroundColor: palette.primary, color: palette.onPrimary }}
                className="w-full h-10 rounded-[10px] text-[12px] font-semibold flex items-center justify-center gap-1.5"
              >
                <Plus className="w-4 h-4" />
                <span>{lang === 'id' ? 'Tambah ke allowlist' : 'Add to allowlist'}</span>
              </button>
            </div>
          </HotspotZone>
        </div>
      </div>
    );
  }

  // ==================== 4. DEVICE BACKUP SHEET ====================
  if (featureId === 'screen-backup') {
    const unlocked = backupState === 'Unlocked';
    const syncing = backupState === 'Syncing';

    return (
      <div
        style={{ backgroundColor: palette.dark ? '#090B0E' : '#E5E7EB' }}
        className="h-full flex flex-col justify-end"
      >
        <div
          style={{ backgroundColor: palette.surface, color: palette.onSurface }}
          className="rounded-t-[24px] px-4 py-3.5 space-y-3"
        >
          {/* Sheet handle */}
          <div className="flex justify-center">
            <div style={{ backgroundColor: palette.outline }} className="w-9 h-1 rounded-full" />
          </div>

          <div className="flex items-start justify-between gap-2">
            <div>
              <div className="text-sm font-medium">
                {lang === 'id' ? 'Cadangan Perangkat' : 'Device Backup'}
              </div>
              <p style={{ color: palette.onSurfaceVariant }} className="text-[11px] mt-0.5 leading-snug">
                {lang === 'id'
                  ? 'Satu berkas terenkripsi OpenPGP (.pgp) untuk kamus pribadi dan A2F.'
                  : 'A single OpenPGP (.pgp) encrypted file for your personal dictionary and A2F.'}
              </p>
            </div>
            <div className="flex gap-1 shrink-0">
              {(['Locked', 'Syncing', 'Unlocked'] as const).map((st) => (
                <button
                  key={st}
                  type="button"
                  onClick={() => setBackupState(st)}
                  style={{
                    backgroundColor: backupState === st ? palette.primary : palette.surfaceVariant,
                    color: backupState === st ? palette.onPrimary : palette.onSurfaceVariant,
                  }}
                  className="px-1.5 py-0.5 rounded-[10px] text-[10px] font-medium"
                >
                  {st}
                </button>
              ))}
            </div>
          </div>

          <div style={{ backgroundColor: palette.outline }} className="h-px" />

          {/* Location row (flat, no outer card border) */}
          <HotspotZone
            id="backup-path-row"
            tagLabel="device_backup_path_card"
            showHotspots={showHotspots}
            selectedSubId={selectedSubId}
            onSelectSub={onSelectSub}
          >
            <div className="space-y-1.5 py-0.5">
              <div className="flex items-center justify-between gap-2">
                <span className="text-[12px] font-medium">
                  {lang === 'id' ? 'Lokasi cadangan' : 'Backup location'}
                </span>
                <button
                  type="button"
                  style={{ backgroundColor: palette.surfaceVariant, color: palette.onSurface }}
                  className="px-2.5 h-7 rounded-[10px] text-[11px] font-medium inline-flex items-center gap-1.5"
                >
                  <FolderOpen className="w-3 h-3" />
                  <span>{lang === 'id' ? 'Pilih folder' : 'Choose folder'}</span>
                </button>
              </div>
              <div
                style={{ color: palette.onSurfaceVariant }}
                className="text-[10px] font-mono break-all"
              >
                Documents/keyboard_backup_pgp/keyboard.pgp
              </div>
            </div>
          </HotspotZone>

          <div style={{ backgroundColor: palette.outline }} className="h-px" />

          {/* Status line */}
          <div className="text-[11px] flex items-center justify-between">
            <span style={{ color: palette.onSurfaceVariant }}>
              {lang === 'id' ? 'Status:' : 'Status:'}
            </span>
            <span
              style={{
                color: unlocked ? palette.success : syncing ? palette.warning : palette.onSurface,
              }}
              className="font-medium"
            >
              {unlocked
                ? lang === 'id'
                  ? 'Terbuka · sinkron otomatis aktif'
                  : 'Unlocked · auto-sync active'
                : syncing
                  ? lang === 'id'
                    ? 'Menyinkronkan…'
                    : 'Syncing…'
                  : lang === 'id'
                    ? 'Terkunci'
                    : 'Locked'}
            </span>
          </div>

          {/* Password Field (flat underline input) */}
          <HotspotZone
            id="backup-password"
            tagLabel="device_backup_password"
            showHotspots={showHotspots}
            selectedSubId={selectedSubId}
            onSelectSub={onSelectSub}
          >
            <div className="space-y-1">
              <div
                style={{ backgroundColor: palette.surfaceVariant, borderColor: palette.outline }}
                className="rounded-t-md border-b px-3 py-1.5"
              >
                <div style={{ color: palette.onSurfaceVariant }} className="text-[10px]">
                  {lang === 'id' ? 'Kata sandi cadangan' : 'Backup password'}
                </div>
                <div className="text-xs font-mono tracking-widest mt-0.5">••••••••••••</div>
              </div>
              <div className="flex items-center justify-between">
                <span style={{ color: palette.onSurfaceVariant }} className="text-[10px]">
                  {lang === 'id'
                    ? 'Terisi otomatis dari perangkat.'
                    : 'Autofilled from vault.'}
                </span>
                <button
                  type="button"
                  style={{ color: palette.error }}
                  className="text-[10px] font-medium whitespace-nowrap"
                >
                  {lang === 'id' ? 'Hapus sandi' : 'Forget'}
                </button>
              </div>
            </div>
          </HotspotZone>

          {/* Action Buttons */}
          <HotspotZone
            id="backup-actions"
            tagLabel="device_sync_button / device_lock_button"
            showHotspots={showHotspots}
            selectedSubId={selectedSubId}
            onSelectSub={onSelectSub}
          >
            <div className="flex items-center gap-2">
              <button
                type="button"
                onClick={() => setBackupState(unlocked ? 'Syncing' : 'Unlocked')}
                style={{ backgroundColor: palette.primary, color: palette.onPrimary }}
                className="flex-1 h-9 rounded-[10px] text-xs font-medium"
              >
                {unlocked
                  ? lang === 'id'
                    ? 'Sinkronkan sekarang'
                    : 'Sync now'
                  : lang === 'id'
                    ? 'Buka & sinkronkan'
                    : 'Unlock & sync'}
              </button>
              <button
                type="button"
                disabled={!unlocked}
                onClick={() => setBackupState('Locked')}
                style={{
                  backgroundColor: palette.surfaceVariant,
                  color: unlocked ? palette.onSurface : palette.onSurfaceVariant,
                  opacity: unlocked ? 1 : 0.45,
                }}
                className="w-9 h-9 rounded-[10px] flex items-center justify-center shrink-0"
              >
                <Lock className="w-3.5 h-3.5" />
              </button>
            </div>
          </HotspotZone>

          <div style={{ backgroundColor: palette.outline }} className="h-px" />

          {/* Passkey migration (Android 14+ credential transfer) */}
          <HotspotZone
            id="backup-passkey-migrate"
            tagLabel="passkey_migrate_button"
            showHotspots={showHotspots}
            selectedSubId={selectedSubId}
            onSelectSub={onSelectSub}
          >
            <div className="space-y-1.5 py-0.5">
              <div className="text-[12px] font-medium">Passkey</div>
              <p style={{ color: palette.onSurfaceVariant }} className="text-[10px] leading-snug">
                {lang === 'id'
                  ? 'Pindahkan passkey dari penyedia kredensial lain ke kamus mfa perangkat ini.'
                  : 'Move passkeys from another credential provider into this device mfa dictionary.'}
              </p>
              <button
                type="button"
                disabled={syncing}
                title="passkey_migrate_button"
                style={{
                  borderColor: palette.outline,
                  color: syncing ? palette.onSurfaceVariant : palette.onSurface,
                  opacity: syncing ? 0.45 : 1,
                }}
                className="w-full h-9 rounded-[10px] border text-xs font-medium"
              >
                {lang === 'id' ? 'Migrasi passkey' : 'Migrate passkeys'}
              </button>
            </div>
          </HotspotZone>

          <p style={{ color: palette.onSurfaceVariant }} className="text-[10px] leading-relaxed">
            {lang === 'id'
              ? 'Berkas yang sudah ada digabungkan. Cadangan berjalan otomatis setelah dibuka sampai dikunci.'
              : 'Existing backups are merged safely. Auto-sync runs until locked or session ends.'}
          </p>
        </div>
      </div>
    );
  }

  // ==================== 4. MAIN SCAFFOLD & NAVHOST ====================
  if (featureId === 'screen-scaffold') {
    const routeTitle =
      scaffoldRoute === 'dictionary'
        ? lang === 'id'
          ? 'Kamus Pribadi'
          : 'Personal Dictionary'
        : scaffoldRoute === 'passkey_allowlist'
          ? lang === 'id'
            ? 'Allowlist Passkey'
            : 'Passkey Allowlist'
          : lang === 'id'
          ? 'Setelan Keyboard'
          : 'Keyboard Settings';

    return (
      <div
        style={{ backgroundColor: palette.background, color: palette.onBackground }}
        className="h-full flex flex-col justify-between"
      >
        <div>
          <HotspotZone
            id="scaffold-topbar"
            tagLabel="CenterAlignedTopAppBar"
            showHotspots={showHotspots}
            selectedSubId={selectedSubId}
            onSelectSub={onSelectSub}
          >
            <div
              style={{
                backgroundColor: palette.background,
                borderColor: palette.outline,
              }}
              className="h-11 px-3 border-b flex items-center justify-between"
            >
              {scaffoldRoute !== 'settings' ? (
                <button
                  type="button"
                  onClick={() => setScaffoldRoute('settings')}
                  title="back_to_settings_button"
                  className="w-8 h-8 flex items-center justify-center"
                >
                  <ArrowLeft className="w-4 h-4" />
                </button>
              ) : (
                <span className="w-8" />
              )}
              <span className="text-sm font-medium">{routeTitle}</span>
              <span className="w-8" />
            </div>
          </HotspotZone>

          <HotspotZone
            id="scaffold-navhost"
            tagLabel="KeyboardNavHost"
            showHotspots={showHotspots}
            selectedSubId={selectedSubId}
            onSelectSub={onSelectSub}
          >
            <div>
              <div
                style={{ color: palette.onSurfaceVariant, borderColor: palette.outline }}
                className="px-4 py-2 text-[11px] font-medium border-b"
              >
                {lang === 'id' ? 'Rute NavHost aktif:' : 'Active NavHost route:'}
              </div>
              <div>
                {(
                  [
                    { id: 'settings', constName: 'ROUTE_SETTINGS', composable: 'SettingsScreen' },
                    { id: 'dictionary', constName: 'ROUTE_DICTIONARY', composable: 'DictionaryScreen' },
                    { id: 'passkey_allowlist', constName: 'ROUTE_PASSKEY_ALLOWLIST', composable: 'PasskeyAllowlistScreen' },
                  ] as const
                ).map((r) => (
                  <button
                    key={r.id}
                    type="button"
                    onClick={() => setScaffoldRoute(r.id)}
                    style={{
                      backgroundColor: scaffoldRoute === r.id ? palette.surfaceVariant : 'transparent',
                      borderColor: palette.outline,
                      borderLeftColor: scaffoldRoute === r.id ? palette.primary : 'transparent',
                      color: palette.onSurface,
                    }}
                    className="w-full border-b border-l-2 px-4 py-3 flex items-center justify-between text-left"
                  >
                    <span className="text-xs font-mono font-medium">{r.constName}</span>
                    <span style={{ color: palette.onSurfaceVariant }} className="text-[11px] font-mono">
                      {r.composable}
                    </span>
                  </button>
                ))}
              </div>
            </div>
          </HotspotZone>
        </div>

        <div className="p-3">
          <div
            style={{
              backgroundColor: palette.dark ? '#22262C' : '#111827',
              color: '#FFFFFF',
            }}
            className="rounded-[10px] px-3.5 py-2.5 text-xs"
          >
            SnackbarHost: {lang === 'id' ? 'Cadangan OpenPGP tersinkron.' : 'OpenPGP backup synced.'}
          </div>
        </div>
      </div>
    );
  }

  // ==================== 6. DIALOG ENTRY & FRASA ====================
  if (featureId === 'dialog-entry') {
    return (
      <div
        style={{ backgroundColor: palette.dark ? '#090B0E' : '#E5E7EB' }}
        className="h-full p-3 flex flex-col justify-between overflow-y-auto"
      >
        {/* Variant switcher */}
        <div className="flex gap-1 justify-center">
          {(
            [
              { id: 'regular', label: lang === 'id' ? 'Biasa' : 'Regular' },
              { id: 'env', label: 'env' },
              { id: 'totp', label: 'mfa' },
              { id: 'phrs', label: 'BIP39' },
            ] as const
          ).map((v) => (
            <button
              key={v.id}
              type="button"
              onClick={() => setEntryVariant(v.id)}
              style={{
                backgroundColor: entryVariant === v.id ? palette.primary : palette.surface,
                color: entryVariant === v.id ? palette.onPrimary : palette.onSurface,
              }}
              className="px-2 py-1 rounded-[10px] text-[10px] font-mono font-medium whitespace-nowrap"
            >
              {v.label}
            </button>
          ))}
        </div>

        {entryVariant === 'phrs' ? (
          <HotspotZone
            id="frasa-viewer"
            tagLabel="FrasaPhraseDialog (NoCopyTextToolbar)"
            showHotspots={showHotspots}
            selectedSubId={selectedSubId}
            onSelectSub={onSelectSub}
          >
            <div
              style={{ backgroundColor: palette.surface, color: palette.onSurface }}
              className="rounded-[24px] p-4 space-y-2.5"
            >
              <div className="text-sm font-medium">
                {lang === 'id' ? 'Frasa Pemulihan (BIP39)' : 'Recovery Phrase (BIP39)'}
              </div>
              <div
                style={{ backgroundColor: palette.surfaceVariant }}
                className="rounded-[10px] p-2.5 grid grid-cols-2 gap-1 font-mono text-[11px] tabular-nums"
              >
                {['abandon', 'ability', 'able', 'about', 'above', 'absent', 'absorb', 'abstract', 'absurd', 'abuse', 'access', 'accident'].map(
                  (w, i) => (
                    <div key={w} className="flex gap-1.5">
                      <span style={{ color: palette.onSurfaceVariant }}>{i + 1}.</span>
                      <span>{w}</span>
                    </div>
                  )
                )}
              </div>
              <p style={{ color: palette.onSurfaceVariant }} className="text-[10px]">
                NoCopyTextToolbar:{' '}
                {lang === 'id'
                  ? 'Teks tidak bisa dipilih; hanya tombol Salin semua.'
                  : 'Text unselectable; only Copy all button.'}
              </p>
              <div className="flex justify-end gap-2">
                <button
                  type="button"
                  style={{ color: palette.onSurfaceVariant }}
                  className="px-3 py-1 text-xs font-medium"
                >
                  {lang === 'id' ? 'Tutup' : 'Close'}
                </button>
                <button
                  type="button"
                  title="frasa_copy_all_button"
                  style={{ backgroundColor: palette.primary, color: palette.onPrimary }}
                  className="px-3.5 py-1.5 rounded-[10px] text-xs font-medium"
                >
                  {lang === 'id' ? 'Salin semua' : 'Copy all'}
                </button>
              </div>
            </div>
          </HotspotZone>
        ) : (
          <HotspotZone
            id="entry-fields"
            tagLabel="DictionaryEntryDialog"
            showHotspots={showHotspots}
            selectedSubId={selectedSubId}
            onSelectSub={onSelectSub}
          >
            <div
              style={{ backgroundColor: palette.surface, color: palette.onSurface }}
              className="rounded-[24px] p-4 space-y-2"
            >
              <div className="flex items-center justify-between gap-2">
                <div className="text-sm font-medium">
                  {entryVariant === 'totp'
                    ? lang === 'id'
                      ? 'Tambah Akun A2F (mfa)'
                      : 'Add A2F Account (mfa)'
                    : entryVariant === 'env'
                      ? envLockedPreview
                        ? lang === 'id'
                          ? 'Edit Pintasan (env)'
                          : 'Edit Shortcut (env)'
                        : lang === 'id'
                          ? 'Tambah ke env'
                          : 'Add to env'
                      : lang === 'id'
                        ? 'Tambah Kata Kamus'
                        : 'Add to Dictionary'}
                </div>
                {entryVariant === 'env' && (
                  <div className="flex gap-1 shrink-0">
                    {(
                      [
                        { locked: false, label: lang === 'id' ? 'Baru' : 'New' },
                        { locked: true, label: lang === 'id' ? 'Tersimpan' : 'Saved' },
                      ] as const
                    ).map((m) => (
                      <button
                        key={String(m.locked)}
                        type="button"
                        onClick={() => setEnvLockedPreview(m.locked)}
                        style={{
                          backgroundColor:
                            envLockedPreview === m.locked
                              ? palette.primary
                              : palette.surfaceVariant,
                          color:
                            envLockedPreview === m.locked
                              ? palette.onPrimary
                              : palette.onSurfaceVariant,
                        }}
                        className="px-1.5 py-0.5 rounded text-[10px] font-medium"
                      >
                        {m.label}
                      </button>
                    ))}
                  </div>
                )}
              </div>

              {entryVariant === 'totp' && (
                <>
                  {/* Urutan baku MFA: Email -> Website -> TOTP -> Passkey -> ID */}
                  <div
                    style={{ backgroundColor: palette.surfaceVariant, borderColor: palette.outline }}
                    className="rounded-t-md border-b px-2.5 py-1.5"
                    title="a2f_email_input"
                  >
                    <div style={{ color: palette.onSurfaceVariant }} className="text-[10px]">
                      Email
                    </div>
                    <div className="text-xs font-mono">andi@gmail.com</div>
                  </div>
                  <div
                    style={{ backgroundColor: palette.surfaceVariant, borderColor: palette.outline }}
                    className="rounded-t-md border-b px-2.5 py-1.5"
                    title="a2f_website_input"
                  >
                    <div style={{ color: palette.onSurfaceVariant }} className="text-[10px]">
                      Website
                    </div>
                    <div className="text-xs font-mono">github.com</div>
                  </div>
                </>
              )}

              <div
                style={{
                  backgroundColor: palette.surfaceVariant,
                  borderColor: palette.outline,
                  opacity: entryVariant === 'env' && envLockedPreview ? 0.65 : 1,
                }}
                className="rounded-t-md border-b px-2.5 py-1.5"
              >
                <div style={{ color: palette.onSurfaceVariant }} className="text-[10px]">
                  {entryVariant === 'totp'
                    ? 'TOTP (secret base32)'
                    : lang === 'id'
                      ? 'Kata'
                      : 'Word'}
                </div>
                {entryVariant === 'env' ? (
                  <input
                    type="text"
                    value={envDemoWord}
                    disabled={envLockedPreview}
                    aria-label={lang === 'id' ? 'Kata' : 'Word'}
                    onChange={(e) => setEnvDemoWord(e.target.value)}
                    className="w-full bg-transparent text-xs font-mono outline-none disabled:cursor-not-allowed"
                  />
                ) : (
                  <div className="text-xs font-mono break-all">
                    {entryVariant === 'totp' ? '••••••••' : 'runee.fun'}
                  </div>
                )}
              </div>

              {entryVariant === 'totp' && (
                /* Pasangan terhubung Passkey (atas) + ID (bawah), pembatas 1px,
                   ikon salin transparan (alpha 0.6) di kiri kolom Passkey. */
                <div>
                  <div
                    style={{ backgroundColor: palette.surfaceVariant, borderColor: palette.outline }}
                    className="rounded-t-[10px] px-2.5 py-1.5 flex items-center gap-2"
                    title="a2f_passkey_id_input"
                  >
                    <button
                      type="button"
                      title="a2f_passkey_copy_button"
                      aria-label={lang === 'id' ? 'Salin Semua' : 'Copy All'}
                      style={{ color: palette.onSurfaceVariant, opacity: 0.6 }}
                      className="shrink-0 hover:opacity-90"
                    >
                      <Copy className="w-4 h-4" />
                    </button>
                    <div className="min-w-0 flex-1">
                      <div style={{ color: palette.onSurfaceVariant }} className="text-[10px]">
                        Passkey
                      </div>
                      <div className="text-xs font-mono">a1b2c3d4</div>
                    </div>
                    <RotateCcw
                      style={{ color: palette.onSurfaceVariant }}
                      className="w-3.5 h-3.5 shrink-0"
                    />
                    <X style={{ color: palette.onSurfaceVariant }} className="w-3.5 h-3.5 shrink-0" />
                  </div>
                  <div style={{ backgroundColor: palette.outline }} className="h-px" />
                  <div
                    style={{ backgroundColor: palette.surfaceVariant, borderColor: palette.outline }}
                    className="rounded-b-[10px] px-2.5 py-1.5"
                    title="a2f_username_input"
                  >
                    <div style={{ color: palette.onSurfaceVariant }} className="text-[10px]">
                      ID
                    </div>
                    <div className="text-xs font-mono">andi</div>
                  </div>
                </div>
              )}

              {entryVariant !== 'totp' && (
                <div
                  style={{ backgroundColor: palette.surfaceVariant, borderColor: palette.outline }}
                  className="rounded-t-md border-b px-2.5 py-1.5"
                >
                  <div style={{ color: palette.onSurfaceVariant }} className="text-[10px]">
                    {lang === 'id' ? 'Pintasan' : 'Shortcut'}
                  </div>
                  {entryVariant === 'env' ? (
                    <input
                      type="text"
                      value={envDemoShortcut}
                      aria-label={lang === 'id' ? 'Pintasan' : 'Shortcut'}
                      onChange={(e) => setEnvDemoShortcut(e.target.value)}
                      placeholder={lang === 'id' ? 'Kosong (opsional, ubah kapanpun)' : 'Empty (optional, edit anytime)'}
                      style={{ color: palette.primary }}
                      className="w-full bg-transparent text-xs font-mono font-semibold outline-none placeholder:opacity-50"
                    />
                  ) : (
                    <div style={{ color: palette.primary }} className="text-xs font-mono font-semibold">
                      rn
                    </div>
                  )}
                </div>
              )}

              <div className="flex items-center justify-between pt-0.5">
                <div />
                <div className="flex items-center gap-2">
                  <button
                    type="button"
                    style={{ color: palette.onSurfaceVariant }}
                    className="px-3 py-1 text-xs font-medium"
                  >
                    {lang === 'id' ? 'Tutup' : 'Close'}
                  </button>
                  <button
                    type="button"
                    style={{ backgroundColor: palette.primary, color: palette.onPrimary }}
                    className="px-4 py-1.5 rounded-[10px] text-xs font-medium"
                  >
                    {lang === 'id' ? 'Simpan' : 'Save'}
                  </button>
                </div>
              </div>
            </div>
          </HotspotZone>
        )}
        <div />
      </div>
    );
  }

  // ==================== 7. FOLDER, MOVE & DELETE DIALOGS ====================
  return (
    <div
      style={{ backgroundColor: palette.dark ? '#090B0E' : '#E5E7EB' }}
      className="h-full p-3.5 flex flex-col justify-between"
    >
      <div className="flex gap-1 justify-center">
        {(
          [
            { id: 'name', label: 'FolderNameDialog' },
            { id: 'move', label: 'MoveToSubfolder' },
            { id: 'delete', label: 'ConfirmDelete' },
          ] as const
        ).map((t) => (
          <button
            key={t.id}
            type="button"
            onClick={() => setFolderDialogTab(t.id)}
            style={{
              backgroundColor: folderDialogTab === t.id ? palette.primary : palette.surface,
              color: folderDialogTab === t.id ? palette.onPrimary : palette.onSurface,
            }}
            className="px-2 py-1 rounded-[10px] text-[10px] font-mono font-medium"
          >
            {t.label}
          </button>
        ))}
      </div>

      {folderDialogTab === 'name' && (
        <HotspotZone
          id="dlg-folder-name"
          tagLabel="FolderNameDialog"
          showHotspots={showHotspots}
          selectedSubId={selectedSubId}
          onSelectSub={onSelectSub}
        >
          <div
            style={{ backgroundColor: palette.surface, color: palette.onSurface }}
            className="rounded-[24px] p-4 space-y-3"
          >
            <div className="text-base font-medium">
              {lang === 'id' ? 'Buat subfolder' : 'Create subfolder'}
            </div>
            <div
              style={{ backgroundColor: palette.surfaceVariant, borderColor: palette.outline }}
              className="rounded-t-md border-b px-3 py-2"
            >
              <div style={{ color: palette.onSurfaceVariant }} className="text-[10px]">
                {lang === 'id' ? 'Nama subfolder (di dalam pwd)' : 'Subfolder name (inside pwd)'}
              </div>
              <div className="text-xs font-mono mt-0.5">kerja</div>
            </div>
            <div className="flex justify-end gap-2">
              <span style={{ color: palette.onSurfaceVariant }} className="px-3 py-1.5 text-xs">
                {lang === 'id' ? 'Batal' : 'Cancel'}
              </span>
              <span
                style={{ backgroundColor: palette.primary, color: palette.onPrimary }}
                className="px-4 py-1.5 rounded-[10px] text-xs font-medium"
              >
                {lang === 'id' ? 'Buat' : 'Create'}
              </span>
            </div>
          </div>
        </HotspotZone>
      )}

      {folderDialogTab === 'move' && (
        <HotspotZone
          id="dlg-move-sub"
          tagLabel="MoveToSubfolderDialog"
          showHotspots={showHotspots}
          selectedSubId={selectedSubId}
          onSelectSub={onSelectSub}
        >
          <div
            style={{ backgroundColor: palette.surface, color: palette.onSurface }}
            className="rounded-[24px] p-4 space-y-2.5"
          >
            <div className="text-base font-medium">
              {lang === 'id' ? 'Pindah ke subfolder' : 'Move to subfolder'}
            </div>
            <div>
              {['pwd (Folder utama)', 'pwd / kerja', 'pwd / pribadi'].map((dest, idx) => (
                <div
                  key={dest}
                  style={{
                    backgroundColor: idx === 1 ? palette.surfaceVariant : 'transparent',
                    borderColor: palette.outline,
                    borderLeftColor: idx === 1 ? palette.primary : 'transparent',
                    color: palette.onSurface,
                  }}
                  className="border-b border-l-2 px-3 py-2.5 text-xs font-mono flex items-center gap-2"
                >
                  <Folder className="w-3.5 h-3.5" />
                  <span>{dest}</span>
                </div>
              ))}
            </div>
            <div className="flex justify-end gap-2 pt-1">
              <span style={{ color: palette.onSurfaceVariant }} className="px-3 py-1.5 text-xs">
                {lang === 'id' ? 'Batal' : 'Cancel'}
              </span>
              <span
                style={{ backgroundColor: palette.primary, color: palette.onPrimary }}
                className="px-4 py-1.5 rounded-[10px] text-xs font-medium"
              >
                {lang === 'id' ? 'Pindahkan' : 'Move'}
              </span>
            </div>
          </div>
        </HotspotZone>
      )}

      {folderDialogTab === 'delete' && (
        <HotspotZone
          id="dlg-confirm-del"
          tagLabel="ConfirmDeleteItemsDialog"
          showHotspots={showHotspots}
          selectedSubId={selectedSubId}
          onSelectSub={onSelectSub}
        >
          <div
            style={{ backgroundColor: palette.surface, color: palette.onSurface }}
            className="rounded-[24px] p-4 space-y-3"
          >
            <div className="text-base font-medium">
              {lang === 'id' ? 'Hapus 2 kata kamus?' : 'Delete 2 dictionary words?'}
            </div>
            <p style={{ color: palette.onSurfaceVariant }} className="text-xs leading-relaxed">
              {lang === 'id'
                ? 'Entri dipindahkan ke folder tmp dan dapat dipulihkan dalam 3 hari sebelum dihapus otomatis.'
                : 'Entries move to tmp and can be restored within 3 days before automatic purge.'}
            </p>
            <div className="flex justify-end gap-2">
              <span style={{ color: palette.onSurfaceVariant }} className="px-3 py-1.5 text-xs">
                {lang === 'id' ? 'Batal' : 'Cancel'}
              </span>
              <span style={{ color: palette.error }} className="px-3 py-1.5 text-xs font-medium">
                {lang === 'id' ? 'Hapus' : 'Delete'}
              </span>
            </div>
          </div>
        </HotspotZone>
      )}
      <div />
    </div>
  );
}
