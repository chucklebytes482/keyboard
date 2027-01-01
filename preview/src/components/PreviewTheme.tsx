import React from 'react';

export type PreviewLang = 'id' | 'en';

export interface AndroidPalette {
  dark: boolean;
  // Token netral monokrom plan/stddev/06-ui.md §2 (preview mendahului migrasi UI Android)
  primary: string;
  onPrimary: string;
  primaryContainer: string;
  onPrimaryContainer: string;
  success: string;
  warning: string;
  error: string;
  background: string;
  onBackground: string;
  surface: string;
  onSurface: string;
  surfaceVariant: string;
  onSurfaceVariant: string;
  outline: string;
  // Palet khusus keyboard IME netral (latar papan/tombol), dipertahankan di luar token §2
  boardBg: string;
  stripBg: string;
  keyBg: string;
  keyPressedBg: string;
  accentBg: string;
  accentContent: string;
  keyText: string;
  keyHintText: string;
  borderColor: string;
  chipBg: string;
  chipHighlightBg: string;
}

export function getAndroidPalette(dark: boolean): AndroidPalette {
  if (dark) {
    return {
      dark: true,
      primary: '#F3F4F6',
      onPrimary: '#121417',
      primaryContainer: '#22262C',
      onPrimaryContainer: '#F3F4F6',
      success: '#4ADE80',
      warning: '#FBBF24',
      error: '#F87171',
      background: '#121417',
      onBackground: '#F3F4F6',
      surface: '#181B20',
      onSurface: '#F3F4F6',
      surfaceVariant: '#22262C',
      onSurfaceVariant: '#9CA3AF',
      outline: '#272A30',
      boardBg: '#121417',
      stripBg: '#181B20',
      keyBg: '#1E2228',
      keyPressedBg: '#4A515E',
      accentBg: '#F3F4F6',
      accentContent: '#121417',
      keyText: '#F3F4F6',
      keyHintText: '#9CA3AF',
      borderColor: '#272A30',
      chipBg: '#1E2228',
      chipHighlightBg: '#4A515E',
    };
  }
  return {
    dark: false,
    primary: '#111827',
    onPrimary: '#FFFFFF',
    primaryContainer: '#F4F4F5',
    onPrimaryContainer: '#111827',
    success: '#15803D',
    warning: '#B45309',
    error: '#DC2626',
    background: '#FFFFFF',
    onBackground: '#111827',
    surface: '#FAFAFA',
    onSurface: '#111827',
    surfaceVariant: '#F4F4F5',
    onSurfaceVariant: '#52525B',
    outline: '#E5E5EA',
    boardBg: '#F2F2F7',
    stripBg: '#F2F2F7',
    keyBg: '#FFFFFF',
    keyPressedBg: '#D1D1D6',
    accentBg: '#111827',
    accentContent: '#FFFFFF',
    keyText: '#111827',
    keyHintText: '#52525B',
    borderColor: '#E5E5EA',
    chipBg: '#F4F4F5',
    chipHighlightBg: '#E4E4E9',
  };
}

interface HotspotZoneProps {
  id: string;
  tagLabel: string;
  showHotspots: boolean;
  selectedSubId: string | null;
  onSelectSub: (id: string) => void;
  className?: string;
  children: React.ReactNode;
}

/**
 * Interactive visual wrapper that lets the user click any UI region inside
 * the Android preview to inspect and copy its exact Kotlin function name.
 */
export function HotspotZone({
  id,
  tagLabel,
  showHotspots,
  selectedSubId,
  onSelectSub,
  className = '',
  children,
}: HotspotZoneProps) {
  const isSelected = showHotspots && selectedSubId === id;
  return (
    <div
      onClick={
        showHotspots
          ? (e) => {
              e.stopPropagation();
              onSelectSub(id);
            }
          : undefined
      }
      title={showHotspots ? tagLabel : undefined}
      className={`relative rounded-lg transition-all ${showHotspots ? 'cursor-pointer' : ''} ${className}`}
      style={{
        outline: isSelected
          ? '2px solid var(--studio-accent)'
          : showHotspots
            ? '1px dashed color-mix(in srgb, var(--studio-accent) 45%, transparent)'
            : 'none',
        outlineOffset: isSelected ? '1px' : '0px',
      }}
    >
      {children}
    </div>
  );
}
