import React, { useState } from 'react';
import { Check, Copy } from '@phosphor-icons/react';
import {
  KeyboardFeatureSpec,
  REPO_INFO,
  RelatedLogicRef,
  SubComponentRef,
} from '../data/keyboardCatalog';
import { PreviewLang } from './PreviewTheme';
import { copyToClipboard } from '../utils/clipboard';

interface InspectorPanelProps {
  feature: KeyboardFeatureSpec;
  selectedSub: SubComponentRef | null;
  selectedLogic: RelatedLogicRef | null;
  onSelectSub: (sub: SubComponentRef | null) => void;
  onSelectLogic: (logic: RelatedLogicRef | null) => void;
  note: string;
  onNoteChange: (val: string) => void;
  onCopyPrompt: () => void;
  copiedPrompt: boolean;
  lang: PreviewLang;
}

export function InspectorPanel({
  feature,
  selectedSub,
  selectedLogic,
  onSelectSub,
  onSelectLogic,
  note,
  onNoteChange,
  onCopyPrompt,
  copiedPrompt,
  lang,
}: InspectorPanelProps) {
  const [copiedKey, setCopiedKey] = useState<string | null>(null);

  const activeName =
    selectedLogic?.kotlinName ?? selectedSub?.kotlinName ?? feature.primaryFunction;
  const activeFile = selectedLogic?.filePath ?? selectedSub?.filePath ?? feature.filePath;
  const activeLine = selectedLogic?.line ?? selectedSub?.line ?? feature.line;
  const activeTags = selectedLogic
    ? []
    : selectedSub?.testTag
      ? [selectedSub.testTag]
      : feature.testTags;
  const activeRole = selectedLogic?.note ?? selectedSub?.role ?? feature.shortDesc;

  const targetTitle = selectedLogic
    ? selectedLogic.kotlinName
    : selectedSub
      ? selectedSub.label
      : lang === 'id'
        ? feature.titleId
        : feature.titleEn;

  const copyInline = async (key: string, value: string) => {
    const ok = await copyToClipboard(value);
    if (ok) {
      setCopiedKey(key);
      window.setTimeout(() => setCopiedKey((prev) => (prev === key ? null : prev)), 1400);
    }
  };

  return (
    <aside className="flex flex-col h-full bg-[var(--studio-surface)] border-l border-[var(--studio-border)]">
      <div className="flex-1 overflow-y-auto studio-scroll divide-y divide-[var(--studio-border)]">
        {/* Section 1: Fix Command Builder (Top of Inspector) */}
        <section className="p-4 space-y-2.5">
          <h3 className="text-xs font-semibold text-[var(--studio-text)]">
            {lang === 'id' ? 'Perintah Perbaikan' : 'Fix Prompt'}
          </h3>

          <textarea
            rows={3}
            value={note}
            onChange={(e) => onNoteChange(e.target.value)}
            placeholder={
              lang === 'id'
                ? `Tulis perbaikan untuk ${activeName}…`
                : `Write fix instruction for ${activeName}…`
            }
            className="w-full p-2.5 text-xs rounded-[10px] bg-[var(--studio-surface-muted)] border border-[var(--studio-border)] text-[var(--studio-text)] placeholder:text-[var(--studio-text-muted)] focus:outline-none focus:border-[var(--studio-accent)] resize-none"
          />

          <button
            type="button"
            onClick={onCopyPrompt}
            className="w-full inline-flex items-center justify-center gap-1.5 h-9 px-3 rounded-[10px] text-xs font-medium bg-[var(--studio-accent)] text-[var(--studio-accent-contrast)] hover:opacity-90 whitespace-nowrap"
          >
            {copiedPrompt ? (
              <Check className="w-3.5 h-3.5" />
            ) : (
              <Copy className="w-3.5 h-3.5" />
            )}
            <span>
              {copiedPrompt
                ? lang === 'id'
                  ? 'Tersalin'
                  : 'Copied'
                : lang === 'id'
                  ? 'Salin Perintah'
                  : 'Copy Prompt'}
            </span>
          </button>
        </section>

        {/* Section 2: Selected Target Metadata */}
        <section className="p-4 space-y-3">
          <div className="flex items-start justify-between gap-2">
            <div>
              <div className="text-xs font-medium text-[var(--studio-text-muted)]">
                {selectedLogic
                  ? lang === 'id'
                    ? 'Logika terpilih'
                    : 'Selected logic'
                  : selectedSub
                    ? lang === 'id'
                      ? 'Sub-komponen terpilih'
                      : 'Selected sub-component'
                    : lang === 'id'
                      ? 'Fungsi UI terpilih'
                      : 'Selected UI feature'}
              </div>
              <h2 className="mt-0.5 text-sm font-semibold text-[var(--studio-text)]">
                {targetTitle}
              </h2>
            </div>
            {(selectedSub || selectedLogic) && (
              <button
                type="button"
                onClick={() => {
                  onSelectSub(null);
                  onSelectLogic(null);
                }}
                className="text-xs text-[var(--studio-accent)] hover:underline whitespace-nowrap shrink-0"
              >
                {lang === 'id' ? 'Induk' : 'Parent'}
              </button>
            )}
          </div>

          <p className="text-xs leading-relaxed text-[var(--studio-text-muted)]">
            {activeRole}
          </p>

          <div className="space-y-2 pt-1">
            <div className="flex items-center justify-between gap-2 text-xs">
              <span className="text-[var(--studio-text-muted)] shrink-0">
                @Composable / Simbol
              </span>
              <button
                type="button"
                onClick={() => copyInline('symbol', activeName)}
                className="inline-flex items-center gap-1.5 font-mono text-[11px] text-[var(--studio-text)] hover:text-[var(--studio-accent)] truncate"
                title={activeName}
              >
                <span className="truncate">{activeName}</span>
                {copiedKey === 'symbol' ? (
                  <Check className="w-3 h-3 text-[var(--studio-success)] shrink-0" />
                ) : (
                  <Copy className="w-3 h-3 text-[var(--studio-text-muted)] shrink-0" />
                )}
              </button>
            </div>

            <div className="flex items-center justify-between gap-2 text-xs">
              <span className="text-[var(--studio-text-muted)] shrink-0">
                {lang === 'id' ? 'Berkas' : 'Source'}
              </span>
              <button
                type="button"
                onClick={() =>
                  copyInline('path', `${REPO_INFO.sourcePrefix}${activeFile}:${activeLine}`)
                }
                className="inline-flex items-center gap-1.5 font-mono text-[11px] text-[var(--studio-text)] hover:text-[var(--studio-accent)] truncate text-right"
                title={`${REPO_INFO.sourcePrefix}${activeFile}:${activeLine}`}
              >
                <span className="truncate">
                  {activeFile}:{activeLine}
                </span>
                {copiedKey === 'path' ? (
                  <Check className="w-3 h-3 text-[var(--studio-success)] shrink-0" />
                ) : (
                  <Copy className="w-3 h-3 text-[var(--studio-text-muted)] shrink-0" />
                )}
              </button>
            </div>
          </div>

          <div className="pt-1">
            <div className="text-xs text-[var(--studio-text-muted)] mb-1.5">
              testTag ({activeTags.length})
            </div>
            {activeTags.length === 0 ? (
              <div className="text-xs text-[var(--studio-text-muted)] italic">
                {lang === 'id'
                  ? 'Tidak ada testTag khusus pada bagian ini.'
                  : 'No dedicated testTag on this element.'}
              </div>
            ) : (
              <div className="flex flex-wrap gap-1.5">
                {activeTags.map((tag) => (
                  <button
                    key={tag}
                    type="button"
                    onClick={() => copyInline(`tag-${tag}`, tag)}
                    className="inline-flex items-center gap-1 px-2 py-1 rounded bg-[var(--studio-surface-muted)] border border-[var(--studio-border)] font-mono text-[11px] text-[var(--studio-text)] hover:border-[var(--studio-accent)] transition-colors"
                  >
                    <span>{tag}</span>
                    {copiedKey === `tag-${tag}` && (
                      <Check className="w-3 h-3 text-[var(--studio-success)]" />
                    )}
                  </button>
                ))}
              </div>
            )}
          </div>
        </section>

        {/* Section 3: Sub-Components List */}
        <section className="py-3">
          <div className="px-4 pb-2 flex items-center justify-between">
            <h3 className="text-xs font-semibold text-[var(--studio-text)]">
              {lang === 'id'
                ? `Sub-komponen (${feature.subComponents.length})`
                : `Sub-components (${feature.subComponents.length})`}
            </h3>
            <span className="text-[11px] text-[var(--studio-text-muted)]">
              {lang === 'id' ? 'Ketuk untuk sorot' : 'Click to inspect'}
            </span>
          </div>
          <div className="divide-y divide-[var(--studio-border)]">
            {feature.subComponents.map((sub) => {
              const active = selectedSub?.id === sub.id && !selectedLogic;
              return (
                <button
                  key={sub.id}
                  type="button"
                  onClick={() => {
                    onSelectLogic(null);
                    onSelectSub(active ? null : sub);
                  }}
                  className={`w-full text-left px-4 py-2 border-l-2 text-xs transition-colors ${
                    active
                      ? 'bg-[var(--studio-surface-muted)] border-l-[var(--studio-accent)]'
                      : 'border-l-transparent hover:bg-[var(--studio-surface-muted)]/60'
                  }`}
                >
                  <div className="font-medium text-[var(--studio-text)]">
                    {sub.label}
                  </div>
                  <div className="mt-0.5 font-mono text-[11px] text-[var(--studio-text-muted)] truncate">
                    {sub.kotlinName} · :{sub.line}
                  </div>
                </button>
              );
            })}
          </div>
        </section>

        {/* Section 4: Related Logic */}
        {feature.relatedLogic.length > 0 && (
          <section className="py-3">
            <h3 className="px-4 pb-2 text-xs font-semibold text-[var(--studio-text)]">
              {lang === 'id' ? 'Logika Terkait' : 'Related Logic'}
            </h3>
            <div className="divide-y divide-[var(--studio-border)]">
              {feature.relatedLogic.map((logic) => {
                const active = selectedLogic?.kotlinName === logic.kotlinName;
                return (
                  <button
                    key={`${logic.filePath}:${logic.line}`}
                    type="button"
                    onClick={() => {
                      onSelectSub(null);
                      onSelectLogic(active ? null : logic);
                    }}
                    className={`w-full text-left px-4 py-2 border-l-2 text-xs transition-colors ${
                      active
                        ? 'bg-[var(--studio-surface-muted)] border-l-[var(--studio-accent)]'
                        : 'border-l-transparent hover:bg-[var(--studio-surface-muted)]/60'
                    }`}
                  >
                    <div className="font-mono text-[11px] text-[var(--studio-text)] break-all">
                      {logic.kotlinName}
                    </div>
                    <div className="text-[11px] text-[var(--studio-text-muted)] mt-0.5">
                      {logic.note}
                    </div>
                  </button>
                );
              })}
            </div>
          </section>
        )}
      </div>
    </aside>
  );
}
