import React, { useEffect, useState } from 'react';
import {
  ArrowLeft,
  ArrowRightLeft,
  Bolt,
  BookOpen,
  Bookmark,
  CheckCircle2,
  ChevronRight,
  Code,
  Copy,
  ExternalLink,
  FilePlus2,
  Folder,
  FolderOpen,
  FolderPlus,
  Globe,
  Home,
  Keyboard,
  Lock,
  Pencil,
  Phone,
  Plus,
  RotateCcw,
  Search,
  Settings,
  Shield,
  Shuffle,
  Square,
  SquareCheck,
  Trash2,
  X,
} from 'lucide-react';
import { AndroidPalette, HotspotZone, PreviewLang } from './PreviewTheme';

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
  { name: 'pwd', icon: Lock, count: 28, canSub: true },
  { name: 'phrs', icon: Bookmark, count: 2, canSub: false },
  { name: 'num', icon: Phone, count: 5, canSub: false },
  { name: 'totp', icon: Shield, count: 4, canSub: false },
  { name: 'env', icon: Code, count: 3, canSub: false },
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

  // DeviceBackup state
  const [backupState, setBackupState] = useState<'Locked' | 'Syncing' | 'Unlocked'>('Unlocked');

  // Scaffold preview route
  const [scaffoldRoute, setScaffoldRoute] = useState<'settings' | 'dictionary'>('dictionary');

  // Dialog previews state
  const [entryVariant, setEntryVariant] = useState<'regular' | 'env' | 'totp' | 'phrs'>('totp');
  const [envLockedPreview, setEnvLockedPreview] = useState(false);
  const [envDemoWord, setEnvDemoWord] = useState('API_KEY_PROD=demo-secret-01');
  const [envDemoShortcut, setEnvDemoShortcut] = useState('');
  const [entryNoteVisible, setEntryNoteVisible] = useState(false);
  const [entryNote, setEntryNote] = useState('');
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
          className="h-9 px-3 flex items-center justify-center shrink-0"
        >
          <span className="text-sm font-bold">
            {lang === 'id' ? 'Setelan Keyboard' : 'Keyboard Settings'}
          </span>
        </div>

        {/* Settings LazyColumn */}
        <div className="flex-1 overflow-y-auto px-3 pb-2.5 space-y-1.5">
          {/* 1. Cadangan Perangkat */}
          <HotspotZone
            id="card-backup"
            tagLabel="open_device_backup_sheet_button"
            showHotspots={showHotspots}
            selectedSubId={selectedSubId}
            onSelectSub={onSelectSub}
          >
            <button
              type="button"
              onClick={() => onJumpToFeature?.('screen-backup')}
              style={{
                backgroundColor: palette.surface,
                borderColor: palette.outline,
              }}
              className="w-full rounded-xl border px-2.5 py-2 flex items-center gap-2.5 text-left"
            >
              <div
                style={{ backgroundColor: palette.primaryContainer, color: palette.primary }}
                className="w-8 h-8 rounded-lg flex items-center justify-center shrink-0"
              >
                <Lock className="w-4 h-4" />
              </div>
              <div className="flex-1 min-w-0">
                <div className="text-xs font-semibold truncate">
                  {lang === 'id' ? 'Cadangan Perangkat' : 'Device Backup'}
                </div>
                <div style={{ color: palette.onSurfaceVariant }} className="text-[10px] truncate">
                  {lang === 'id' ? 'Berkas OpenPGP (.pgp) terenkripsi' : 'Encrypted OpenPGP (.pgp) file'}
                </div>
              </div>
              <ChevronRight style={{ color: palette.primary }} className="w-4 h-4 shrink-0" />
            </button>
          </HotspotZone>

          {/* 2. Web Panduan */}
          <HotspotZone
            id="card-guide"
            tagLabel="open_website_button"
            showHotspots={showHotspots}
            selectedSubId={selectedSubId}
            onSelectSub={onSelectSub}
          >
            <div
              style={{
                backgroundColor: palette.surface,
                borderColor: palette.outline,
              }}
              className="w-full rounded-xl border px-2.5 py-2 flex items-center gap-2.5"
            >
              <div
                style={{ backgroundColor: palette.primaryContainer, color: palette.primary }}
                className="w-8 h-8 rounded-lg flex items-center justify-center shrink-0"
              >
                <Globe className="w-4 h-4" />
              </div>
              <div className="flex-1 min-w-0">
                <div className="text-xs font-semibold truncate">
                  {lang === 'id' ? 'Web panduan' : 'Guide website'}
                </div>
                <div style={{ color: palette.onSurfaceVariant }} className="text-[10px] truncate">
                  {lang === 'id' ? 'Panduan & arti ikon · runee.fun' : 'Guide & icon meanings · runee.fun'}
                </div>
              </div>
              <ExternalLink style={{ color: palette.primary }} className="w-3.5 h-3.5 shrink-0" />
            </div>
          </HotspotZone>

          {/* 3. ImeStatusCard */}
          <HotspotZone
            id="card-ime-status"
            tagLabel="ImeStatusCard"
            showHotspots={showHotspots}
            selectedSubId={selectedSubId}
            onSelectSub={onSelectSub}
          >
            <div
              style={{
                backgroundColor: palette.surfaceVariant,
                borderColor: palette.outline,
              }}
              className="rounded-xl border p-2 space-y-1.5"
            >
              <div className="flex items-center gap-2">
                <span
                  style={{ backgroundColor: statusDotColor }}
                  className="w-2 h-2 rounded-full shrink-0"
                />
                <span className="text-[11px] font-medium flex-1 truncate">{statusLabel}</span>
                {imeStatus === 'ACTIVE_DEFAULT' && (
                  <CheckCircle2 style={{ color: palette.success }} className="w-3.5 h-3.5 shrink-0" />
                )}
              </div>
              <div className="grid grid-cols-2 gap-1.5">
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
                  style={{ borderColor: palette.outline, color: palette.onSurface }}
                  className="h-8 rounded-full border text-[11px] font-semibold flex items-center justify-center gap-1"
                >
                  <Settings className="w-3 h-3" />
                  <span>{lang === 'id' ? '1. Aktifkan' : '1. Enable'}</span>
                </button>
                <button
                  type="button"
                  onClick={() => setImeStatus('ACTIVE_DEFAULT')}
                  style={{ backgroundColor: palette.primary, color: palette.onPrimary }}
                  className="h-8 rounded-full text-[11px] font-bold flex items-center justify-center gap-1"
                >
                  <Keyboard className="w-3 h-3" />
                  <span>{lang === 'id' ? '2. Pilih' : '2. Select'}</span>
                </button>
              </div>
            </div>
          </HotspotZone>

          {/* 4. Kolom Uji Ketik */}
          <HotspotZone
            id="typing-field"
            tagLabel="settings_typing_field"
            showHotspots={showHotspots}
            selectedSubId={selectedSubId}
            onSelectSub={onSelectSub}
          >
            <div
              style={{ borderColor: palette.outline }}
              className="rounded-xl border px-2.5 py-1.5 space-y-0.5"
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
          </HotspotZone>

          {/* 5. Kamus Pribadi */}
          <HotspotZone
            id="card-dictionary"
            tagLabel="open_dictionary_menu_button"
            showHotspots={showHotspots}
            selectedSubId={selectedSubId}
            onSelectSub={onSelectSub}
          >
            <button
              type="button"
              onClick={() => onJumpToFeature?.('screen-dictionary')}
              style={{
                backgroundColor: palette.surface,
                borderColor: palette.outline,
              }}
              className="w-full rounded-xl border px-2.5 py-2 flex items-center gap-2.5 text-left"
            >
              <div
                style={{ backgroundColor: palette.primaryContainer, color: palette.primary }}
                className="w-8 h-8 rounded-lg flex items-center justify-center shrink-0"
              >
                <BookOpen className="w-4 h-4" />
              </div>
              <div className="flex-1 min-w-0">
                <div className="text-xs font-semibold truncate">
                  {lang === 'id' ? 'Kamus Pribadi' : 'Personal Dictionary'}
                </div>
                <div style={{ color: palette.onSurfaceVariant }} className="text-[10px] tabular-nums">
                  {lang === 'id' ? '50 kata · 35 pintasan' : '50 words · 35 shortcuts'}
                </div>
              </div>
              <ChevronRight style={{ color: palette.primary }} className="w-4 h-4 shrink-0" />
            </button>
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
      url?: string;
    }[] =
      dictFolder === 'totp'
        ? [
            { id: 'e1', title: 'github.com', sub: 'andi@gmail.com', shortcut: 'totpgithuba', a2f: '492 817' },
            { id: 'e2', title: 'google.com', sub: 'work@domain.id', shortcut: 'totpgooglew', a2f: '730 154' },
          ]
        : dictFolder === 'snip'
          ? [
              { id: 'e1', title: 'console.cloud.google.com', sub: 'snip/tautan', url: 'https://console.cloud.google.com' },
              { id: 'e2', title: 'Terima kasih, segera saya cek.', sub: 'snip' },
            ]
          : dictFolder === 'pwd'
            ? [
                { id: 'e1', title: 'Akrt728194!', sub: 'pwd/kerja', shortcut: 'pwda' },
                { id: 'e2', title: 'Bmnp402918!', sub: 'pwd/kerja', shortcut: 'pwdb' },
              ]
            : dictFolder === 'env'
              ? [
                  { id: 'e1', title: 'API_KEY_PROD=demo-secret-01', sub: 'env · terbaru', shortcut: 'apik' },
                  { id: 'e2', title: 'APP_URL=https://runee.fun/keyboard/', sub: 'env' },
                ]
              : [
                  { id: 'e1', title: 'console.cloud.google.com', sub: 'snip', url: 'https://console.cloud.google.com' },
                  { id: 'e2', title: 'github.com', sub: 'totp · andi@gmail.com', shortcut: 'totpgithuba', a2f: '492 817' },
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
        <div className="h-9 px-3 flex items-center justify-between shrink-0">
          <button
            type="button"
            onClick={() => setDictFolder('')}
            className="w-8 h-8 rounded-full flex items-center justify-center"
          >
            <ArrowLeft className="w-4 h-4" />
          </button>
          <span className="text-sm font-bold">
            {lang === 'id' ? 'Kamus Pribadi' : 'Personal Dictionary'}
          </span>
          <button
            type="button"
            onClick={() => setSelectionMode((v) => !v)}
            style={{ color: palette.primary }}
            className="text-[11px] font-medium px-2 py-1"
          >
            {selectionMode ? (lang === 'id' ? 'Batal' : 'Done') : lang === 'id' ? 'Pilih' : 'Select'}
          </button>
        </div>

        <div className="flex-1 overflow-y-auto px-3 pb-2.5 space-y-1.5">
          {/* Search Input */}
          <HotspotZone
            id="dict-search"
            tagLabel="dictionary_search_input"
            showHotspots={showHotspots}
            selectedSubId={selectedSubId}
            onSelectSub={onSelectSub}
          >
            <div
              style={{
                backgroundColor: palette.surfaceVariant,
                borderColor: palette.outline,
              }}
              className="flex items-center gap-2 px-2.5 h-8 rounded-xl border"
            >
              <Search style={{ color: palette.onSurfaceVariant }} className="w-4 h-4 shrink-0" />
              <input
                type="text"
                value={dictSearch}
                onChange={(e) => setDictSearch(e.target.value)}
                placeholder={lang === 'id' ? 'Cari kata atau pintasan...' : 'Search words or shortcuts...'}
                className="bg-transparent text-xs flex-1 outline-none"
              />
              {dictSearch && (
                <button type="button" onClick={() => setDictSearch('')}>
                  <X className="w-3.5 h-3.5" />
                </button>
              )}
            </div>
          </HotspotZone>

          {/* SelectionActionBar OR Breadcrumb + Action Icons */}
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
                  backgroundColor: palette.primaryContainer,
                  color: palette.onPrimaryContainer,
                }}
                className="rounded-xl px-2.5 py-2 flex items-center justify-between"
              >
                <div className="flex items-center gap-2">
                  <button type="button" onClick={() => setSelectionMode(false)}>
                    <X className="w-4 h-4" />
                  </button>
                  <span className="text-xs font-semibold tabular-nums">
                    {selectedIds.length} {lang === 'id' ? 'dipilih' : 'selected'}
                  </span>
                </div>
                <div className="flex items-center gap-1.5">
                  {inTrash && (
                    <button type="button" title="restore_selected_button" className="p-1.5 rounded-lg">
                      <RotateCcw className="w-4 h-4" />
                    </button>
                  )}
                  {inSubfolderParent && (
                    <button type="button" title="move_selected_button" className="p-1.5 rounded-lg">
                      <ArrowRightLeft className="w-4 h-4" />
                    </button>
                  )}
                  <button
                    type="button"
                    title="delete_selected_button"
                    style={{ color: palette.error }}
                    className="p-1.5 rounded-lg"
                  >
                    <Trash2 className="w-4 h-4" />
                  </button>
                </div>
              </div>
            </HotspotZone>
          ) : (
            <>
              <HotspotZone
                id="dict-breadcrumb"
                tagLabel="FolderBreadcrumbBar"
                showHotspots={showHotspots}
                selectedSubId={selectedSubId}
                onSelectSub={onSelectSub}
              >
                <div className="flex items-center gap-1 text-xs">
                  <button
                    type="button"
                    onClick={() => setDictFolder('')}
                    style={{ color: dictFolder ? palette.primary : palette.onSurface }}
                    className="flex items-center gap-1 font-medium"
                  >
                    <Home className="w-3.5 h-3.5" />
                    <span>{lang === 'id' ? 'Folder utama' : 'Main folder'}</span>
                  </button>
                  {dictFolder && (
                    <>
                      <ChevronRight style={{ color: palette.onSurfaceVariant }} className="w-3.5 h-3.5" />
                      <span className="font-semibold font-mono">{dictFolder}</span>
                    </>
                  )}
                </div>
              </HotspotZone>

              <HotspotZone
                id="dict-actions"
                tagLabel="add_*_button"
                showHotspots={showHotspots}
                selectedSubId={selectedSubId}
                onSelectSub={onSelectSub}
              >
                <div className="flex items-center justify-between">
                  <span style={{ color: palette.onSurfaceVariant }} className="text-[11px] tabular-nums">
                    {dictFolder ? `2 ${lang === 'id' ? 'kata' : 'words'}` : '50 kata · 7 folder'}
                  </span>
                  <div className="flex items-center gap-1">
                    {!dictFolder && (
                      <button
                        type="button"
                        title="add_folder_button"
                        style={{ backgroundColor: palette.surfaceVariant }}
                        className="w-8 h-8 rounded-lg flex items-center justify-center"
                      >
                        <FolderPlus className="w-4 h-4" />
                      </button>
                    )}
                    {inPwd && !pwdGenerated && (
                      <button
                        type="button"
                        title="add_generator_button"
                        onClick={() => setPwdGenerated(true)}
                        style={{ backgroundColor: palette.surfaceVariant, color: palette.primary }}
                        className="w-8 h-8 rounded-lg flex items-center justify-center"
                      >
                        <Shuffle className="w-4 h-4" />
                      </button>
                    )}
                    {inSubfolderParent && (
                      <button
                        type="button"
                        title="add_subfolder_button"
                        style={{ backgroundColor: palette.surfaceVariant }}
                        className="w-8 h-8 rounded-lg flex items-center justify-center"
                      >
                        <FolderOpen className="w-4 h-4" />
                      </button>
                    )}
                    <button
                      type="button"
                      title="add_dictionary_button"
                      onClick={() => onJumpToFeature?.('dialog-entry')}
                      style={{ backgroundColor: palette.primary, color: palette.onPrimary }}
                      className="w-8 h-8 rounded-lg flex items-center justify-center"
                    >
                      <Plus className="w-4 h-4" />
                    </button>
                  </div>
                </div>
              </HotspotZone>
            </>
          )}

          {/* FolderRowCards (at root) */}
          {!dictFolder && !dictSearch && (
            <HotspotZone
              id="dict-folder-card"
              tagLabel="FolderRowCard"
              showHotspots={showHotspots}
              selectedSubId={selectedSubId}
              onSelectSub={onSelectSub}
            >
              <div className="space-y-1">
                {MAIN_FOLDERS.map((f) => {
                  const Icon = f.icon;
                  return (
                    <button
                      key={f.name}
                      type="button"
                      onClick={() => setDictFolder(f.name)}
                      style={{
                        backgroundColor: palette.surface,
                        borderColor: palette.outline,
                      }}
                      className="w-full rounded-xl border px-2.5 py-1.5 flex items-center gap-2.5 text-left"
                    >
                      <Icon style={{ color: palette.primary }} className="w-3.5 h-3.5 shrink-0" />
                      <span className="text-xs font-mono font-semibold flex-1">{f.name}</span>
                      <span
                        style={{ color: palette.onSurfaceVariant }}
                        className="text-[10px] tabular-nums"
                      >
                        {f.count} {lang === 'id' ? 'kata' : 'words'}
                      </span>
                      <ChevronRight style={{ color: palette.onSurfaceVariant }} className="w-3.5 h-3.5" />
                    </button>
                  );
                })}
              </div>
            </HotspotZone>
          )}

          {/* Inside folder or search: show subfolder + DictionaryItemCards */}
          {(dictFolder || dictSearch) && (
            <div className="space-y-2">
              {inSubfolderParent && (
                <HotspotZone
                  id="dict-folder-card"
                  tagLabel="FolderRowCard (Subfolder)"
                  showHotspots={showHotspots}
                  selectedSubId={selectedSubId}
                  onSelectSub={onSelectSub}
                >
                  <div className="space-y-1.5">
                    {dictFolder === 'pwd' &&
                      pwdGenerated &&
                      ['8', '12', '24'].map((len) => (
                        <div
                          key={len}
                          style={{
                            backgroundColor: palette.surface,
                            borderColor: palette.outline,
                          }}
                          className="rounded-xl border px-3 py-2 flex items-center gap-2.5"
                        >
                          <Lock style={{ color: palette.primary }} className="w-4 h-4 shrink-0" />
                          <span className="text-xs font-mono font-semibold flex-1">{len}</span>
                          <span
                            style={{ color: palette.onSurfaceVariant }}
                            className="text-[10px] tabular-nums"
                          >
                            26 {lang === 'id' ? 'kata' : 'words'}
                          </span>
                        </div>
                      ))}
                    <div
                      style={{
                        backgroundColor: palette.surface,
                        borderColor: palette.outline,
                      }}
                      className="rounded-xl border px-3 py-2 flex items-center gap-2.5"
                    >
                      <Folder style={{ color: palette.primary }} className="w-4 h-4 shrink-0" />
                      <span className="text-xs font-medium flex-1">
                        {dictFolder === 'pwd' ? 'kerja' : 'tautan'}
                      </span>
                      <button
                        type="button"
                        title="folder_rename"
                        style={{ color: palette.onSurfaceVariant }}
                        className="p-1"
                      >
                        <Pencil className="w-3.5 h-3.5" />
                      </button>
                    </div>
                  </div>
                </HotspotZone>
              )}

              <HotspotZone
                id="dict-item-card"
                tagLabel="DictionaryItemCard"
                showHotspots={showHotspots}
                selectedSubId={selectedSubId}
                onSelectSub={onSelectSub}
              >
                <div className="space-y-1.5">
                  {sampleEntries.map((entry) => {
                    const checked = selectedIds.includes(entry.id);
                    return (
                      <div
                        key={entry.id}
                        onClick={() => selectionMode && toggleSelectId(entry.id)}
                        style={{
                          backgroundColor: palette.surface,
                          borderColor: checked && selectionMode ? palette.primary : palette.outline,
                        }}
                        className="rounded-xl border p-2.5 flex items-start gap-2.5"
                      >
                        {selectionMode && (
                          <span style={{ color: palette.primary }} className="mt-0.5">
                            {checked ? <SquareCheck className="w-4 h-4" /> : <Square className="w-4 h-4" />}
                          </span>
                        )}
                        <div className="flex-1 min-w-0">
                          <div className="text-xs font-medium truncate">{entry.title}</div>
                          <div
                            style={{ color: palette.onSurfaceVariant }}
                            className="text-[11px] truncate"
                          >
                            {entry.sub}
                            {entry.shortcut ? ` · ${entry.shortcut}` : ''}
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
                              color: palette.primary,
                              backgroundColor:
                                copiedA2fId === entry.id ? `${palette.primaryContainer}a6` : 'transparent',
                              transform: copiedA2fId === entry.id ? 'scale(0.94)' : 'scale(1)',
                            }}
                            className="font-mono text-xs font-bold tabular-nums shrink-0 rounded-md px-1 py-0.5 transition-all duration-150"
                          >
                            {entry.a2f}
                          </button>
                        )}
                        {'url' in entry && entry.url && (
                          <span
                            title="dictionary_url_open"
                            style={{ color: palette.primary }}
                            className="p-1 shrink-0"
                          >
                            <ExternalLink className="w-3.5 h-3.5" />
                          </span>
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
                              color: copiedPwdId === entry.id ? palette.primary : palette.onSurfaceVariant,
                              borderColor: `${palette.outline}73`,
                              backgroundColor:
                                copiedPwdId === entry.id ? `${palette.primaryContainer}a6` : 'transparent',
                              transform: copiedPwdId === entry.id ? 'scale(0.94)' : 'scale(1)',
                            }}
                            className="w-7 h-7 rounded-lg border flex items-center justify-center shrink-0 transition-all duration-150"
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

  // ==================== 3. DEVICE BACKUP SHEET ====================
  if (featureId === 'screen-backup') {
    const unlocked = backupState === 'Unlocked';
    const syncing = backupState === 'Syncing';

    return (
      <div
        style={{ backgroundColor: palette.dark ? '#111214' : '#D9DCE0' }}
        className="h-full flex flex-col justify-end"
      >
        <div
          style={{ backgroundColor: palette.surface, color: palette.onSurface }}
          className="rounded-t-[24px] p-3.5 space-y-2 shadow-xl"
        >
          {/* Sheet handle */}
          <div className="flex justify-center">
            <div style={{ backgroundColor: palette.outline }} className="w-9 h-1 rounded-full" />
          </div>

          <div className="flex items-start justify-between gap-2">
            <div>
              <div className="text-sm font-bold">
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
                    backgroundColor: backupState === st ? palette.primaryContainer : palette.surfaceVariant,
                    color: backupState === st ? palette.onPrimaryContainer : palette.onSurfaceVariant,
                  }}
                  className="px-1.5 py-0.5 rounded text-[10px] font-medium"
                >
                  {st}
                </button>
              ))}
            </div>
          </div>

          {/* Location Card */}
          <HotspotZone
            id="backup-path-card"
            tagLabel="device_backup_path_card"
            showHotspots={showHotspots}
            selectedSubId={selectedSubId}
            onSelectSub={onSelectSub}
          >
            <div
              style={{
                backgroundColor: palette.surfaceVariant,
                borderColor: palette.outline,
              }}
              className="rounded-xl border p-2.5 space-y-1.5"
            >
              <div className="text-[11px] font-semibold">
                {lang === 'id' ? 'Lokasi cadangan' : 'Backup location'}
              </div>
              <div
                style={{ color: palette.onSurfaceVariant }}
                className="text-[10px] font-mono break-all"
              >
                Documents/keyboard_backup_pgp/keyboard.pgp
              </div>
              <button
                type="button"
                style={{ borderColor: palette.outline, color: palette.primary }}
                className="px-2.5 h-8 rounded-full border text-[11px] font-semibold inline-flex items-center gap-1.5"
              >
                <FolderOpen className="w-3 h-3" />
                <span>{lang === 'id' ? 'Pilih folder' : 'Choose folder'}</span>
              </button>
            </div>
          </HotspotZone>

          {/* Status line */}
          <div className="text-[11px] flex items-center justify-between">
            <span style={{ color: palette.onSurfaceVariant }}>
              {lang === 'id' ? 'Status:' : 'Status:'}
            </span>
            <span
              style={{
                color: unlocked ? palette.success : syncing ? palette.warning : palette.onSurface,
              }}
              className="font-semibold"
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

          {/* Password Field */}
          <HotspotZone
            id="backup-password"
            tagLabel="device_backup_password"
            showHotspots={showHotspots}
            selectedSubId={selectedSubId}
            onSelectSub={onSelectSub}
          >
            <div className="space-y-1">
              <div
                style={{ borderColor: palette.outline }}
                className="rounded-xl border px-2.5 py-1.5"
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
                className="flex-1 h-9 rounded-full text-xs font-bold"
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
                  borderColor: palette.outline,
                  color: unlocked ? palette.onSurface : palette.onSurfaceVariant,
                  opacity: unlocked ? 1 : 0.45,
                }}
                className="w-9 h-9 rounded-full border flex items-center justify-center shrink-0"
              >
                <Lock className="w-3.5 h-3.5" />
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
        : lang === 'id'
          ? 'Setelan Keyboard'
          : 'Keyboard Settings';

    return (
      <div
        style={{ backgroundColor: palette.background, color: palette.onBackground }}
        className="h-full flex flex-col justify-between p-3.5"
      >
        <div className="space-y-3">
          <HotspotZone
            id="scaffold-topbar"
            tagLabel="CenterAlignedTopAppBar"
            showHotspots={showHotspots}
            selectedSubId={selectedSubId}
            onSelectSub={onSelectSub}
          >
            <div
              style={{
                backgroundColor: palette.surface,
                borderColor: palette.outline,
              }}
              className="h-12 px-2 rounded-xl border flex items-center justify-between"
            >
              {scaffoldRoute !== 'settings' ? (
                <button
                  type="button"
                  onClick={() => setScaffoldRoute('settings')}
                  title="back_to_settings_button"
                  className="w-9 h-9 rounded-full flex items-center justify-center"
                >
                  <ArrowLeft className="w-4 h-4" />
                </button>
              ) : (
                <span className="w-9" />
              )}
              <span className="text-sm font-bold">{routeTitle}</span>
              <span className="w-9" />
            </div>
          </HotspotZone>

          <HotspotZone
            id="scaffold-navhost"
            tagLabel="KeyboardNavHost"
            showHotspots={showHotspots}
            selectedSubId={selectedSubId}
            onSelectSub={onSelectSub}
          >
            <div
              style={{
                backgroundColor: palette.surfaceVariant,
                borderColor: palette.outline,
              }}
              className="rounded-2xl border p-3.5 space-y-2.5"
            >
              <div style={{ color: palette.onSurfaceVariant }} className="text-[11px] font-medium">
                {lang === 'id' ? 'Rute NavHost aktif:' : 'Active NavHost route:'}
              </div>
              <div className="space-y-1.5">
                {(
                  [
                    { id: 'settings', constName: 'ROUTE_SETTINGS', composable: 'SettingsScreen' },
                    { id: 'dictionary', constName: 'ROUTE_DICTIONARY', composable: 'DictionaryScreen' },
                  ] as const
                ).map((r) => (
                  <button
                    key={r.id}
                    type="button"
                    onClick={() => setScaffoldRoute(r.id)}
                    style={{
                      backgroundColor:
                        scaffoldRoute === r.id ? palette.primaryContainer : palette.surface,
                      borderColor: scaffoldRoute === r.id ? palette.primary : palette.outline,
                      color: scaffoldRoute === r.id ? palette.onPrimaryContainer : palette.onSurface,
                    }}
                    className="w-full rounded-xl border px-3 py-2 flex items-center justify-between text-left"
                  >
                    <span className="text-xs font-mono font-semibold">{r.constName}</span>
                    <span className="text-[11px] font-mono opacity-80">{r.composable}</span>
                  </button>
                ))}
              </div>
            </div>
          </HotspotZone>
        </div>

        <div
          style={{
            backgroundColor: palette.dark ? '#3C4043' : '#202124',
            color: '#FFFFFF',
          }}
          className="rounded-xl px-3.5 py-2.5 text-xs"
        >
          SnackbarHost: {lang === 'id' ? 'Cadangan OpenPGP tersinkron.' : 'OpenPGP backup synced.'}
        </div>
      </div>
    );
  }

  // ==================== 6. DIALOG ENTRY & FRASA ====================
  if (featureId === 'dialog-entry') {
    return (
      <div
        style={{ backgroundColor: palette.dark ? '#111214' : '#D9DCE0' }}
        className="h-full p-3 flex flex-col justify-between overflow-y-auto"
      >
        {/* Variant switcher */}
        <div className="flex gap-1 justify-center">
          {(
            [
              { id: 'regular', label: lang === 'id' ? 'Biasa' : 'Regular' },
              { id: 'env', label: 'env' },
              { id: 'totp', label: 'totp' },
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
              className="px-2 py-1 rounded-lg text-[10px] font-mono font-semibold shadow-sm whitespace-nowrap"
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
              className="rounded-[24px] p-3.5 shadow-xl space-y-2"
            >
              <div className="text-sm font-bold">
                {lang === 'id' ? 'Frasa Pemulihan (BIP39)' : 'Recovery Phrase (BIP39)'}
              </div>
              <div
                style={{ backgroundColor: palette.surfaceVariant }}
                className="rounded-xl p-2.5 grid grid-cols-2 gap-1 font-mono text-[11px] tabular-nums"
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
                  className="px-3.5 py-1 rounded-full text-xs font-bold"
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
              className="rounded-[24px] p-3.5 shadow-xl space-y-1.5"
            >
              <div className="flex items-center justify-between gap-2">
                <div className="text-sm font-bold">
                  {entryVariant === 'totp'
                    ? lang === 'id'
                      ? 'Tambah Akun A2F (totp)'
                      : 'Add A2F Account (totp)'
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
                              ? palette.primaryContainer
                              : palette.surfaceVariant,
                          color:
                            envLockedPreview === m.locked
                              ? palette.onPrimaryContainer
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
                  <div style={{ borderColor: palette.outline }} className="rounded-xl border px-2.5 py-1.5">
                    <div style={{ color: palette.onSurfaceVariant }} className="text-[10px]">
                      Website
                    </div>
                    <div className="text-xs font-mono">github.com</div>
                  </div>
                  <div style={{ borderColor: palette.outline }} className="rounded-xl border px-2.5 py-1.5">
                    <div style={{ color: palette.onSurfaceVariant }} className="text-[10px]">
                      Email
                    </div>
                    <div className="text-xs font-mono">andi@gmail.com</div>
                  </div>
                </>
              )}

              <div
                style={{
                  borderColor: palette.outline,
                  opacity: entryVariant === 'env' && envLockedPreview ? 0.65 : 1,
                }}
                className="rounded-xl border px-2.5 py-1.5"
              >
                <div style={{ color: palette.onSurfaceVariant }} className="text-[10px]">
                  {entryVariant === 'totp'
                    ? 'Seed Base32 (terenkripsi SecretVault)'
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
                    {entryVariant === 'totp' ? 'JBSW Y3DP EHPK 3PXP' : 'runee.fun'}
                  </div>
                )}
              </div>

              {entryVariant !== 'totp' && (
                <div
                  style={{ borderColor: palette.outline }}
                  className="rounded-xl border px-2.5 py-1.5"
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

              {entryVariant === 'totp' && entryNoteVisible && (
                <div
                  style={{ borderColor: palette.outline }}
                  className="rounded-xl border px-2.5 py-1.5 space-y-1"
                  title="dictionary_note_input"
                >
                  <div className="flex items-center justify-between">
                    <span style={{ color: palette.onSurfaceVariant }} className="text-[10px]">
                      {lang === 'id' ? 'Catatan' : 'Note'}
                    </span>
                    <button
                      type="button"
                      title="remove_note_button"
                      aria-label={lang === 'id' ? 'Hapus catatan' : 'Remove note'}
                      onClick={() => {
                        setEntryNote('');
                        setEntryNoteVisible(false);
                      }}
                      style={{ color: palette.onSurfaceVariant }}
                      className="p-0.5 rounded hover:opacity-80"
                    >
                      <X className="w-3.5 h-3.5" />
                    </button>
                  </div>
                  <textarea
                    rows={2}
                    value={entryNote}
                    onChange={(e) => setEntryNote(e.target.value)}
                    placeholder={lang === 'id' ? 'Tulis catatan...' : 'Write a note...'}
                    style={{ color: palette.onSurface }}
                    className="w-full bg-transparent text-xs outline-none resize-none"
                  />
                </div>
              )}

              <div className="flex items-center justify-between pt-0.5">
                <div>
                  {entryVariant === 'totp' && !entryNoteVisible && (
                    <button
                      type="button"
                      title="add_note_button"
                      aria-label={lang === 'id' ? 'Tambah catatan' : 'Add note'}
                      onClick={() => setEntryNoteVisible(true)}
                      style={{ color: palette.onSurfaceVariant }}
                      className="p-1.5 rounded-full hover:opacity-80"
                    >
                      <FilePlus2 className="w-4 h-4" />
                    </button>
                  )}
                </div>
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
                    className="px-4 py-1 rounded-full text-xs font-bold"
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
      style={{ backgroundColor: palette.dark ? '#111214' : '#D9DCE0' }}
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
            className="px-2 py-1 rounded-lg text-[10px] font-mono font-semibold shadow-sm"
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
            className="rounded-[28px] p-4 shadow-xl space-y-3"
          >
            <div className="text-base font-bold">
              {lang === 'id' ? 'Buat subfolder' : 'Create subfolder'}
            </div>
            <div style={{ borderColor: palette.outline }} className="rounded-xl border px-3 py-2">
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
                className="px-4 py-1.5 rounded-full text-xs font-bold"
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
            className="rounded-[28px] p-4 shadow-xl space-y-2.5"
          >
            <div className="text-base font-bold">
              {lang === 'id' ? 'Pindah ke subfolder' : 'Move to subfolder'}
            </div>
            <div className="space-y-1.5">
              {['pwd (Folder utama)', 'pwd / kerja', 'pwd / pribadi'].map((dest, idx) => (
                <div
                  key={dest}
                  style={{
                    backgroundColor: idx === 1 ? palette.primaryContainer : palette.surfaceVariant,
                    color: idx === 1 ? palette.onPrimaryContainer : palette.onSurface,
                  }}
                  className="rounded-xl px-3 py-2 text-xs font-mono flex items-center gap-2"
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
                className="px-4 py-1.5 rounded-full text-xs font-bold"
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
            className="rounded-[28px] p-4 shadow-xl space-y-3"
          >
            <div className="text-base font-bold">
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
              <span style={{ color: palette.error }} className="px-3 py-1.5 text-xs font-bold">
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
