import React from 'react';

export type PreviewLang = 'id' | 'en';

export interface AndroidPalette {
  dark: boolean;
  // App Material 3 scheme (exact from ui/theme/Color.kt & Theme.kt)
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
  // Keyboard IME palette (exact from ime/KeyboardView.kt defaultKeyboardPalette)
  boardBg: string;
  stripBg: string;
  keyBg: string;
  keyPressedBg: string;
  specialKeyBg: string;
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
      primary: '#8AB4F8',
      onPrimary: '#062E6F',
      primaryContainer: '#0842A0',
      onPrimaryContainer: '#D3E3FD',
      success: '#81C995',
      warning: '#FBBC05',
      error: '#F28B82',
      background: '#202124',
      onBackground: '#E8EAED',
      surface: '#292A2D',
      onSurface: '#E8EAED',
      surfaceVariant: '#3C4043',
      onSurfaceVariant: '#9AA0A6',
      outline: '#5F6368',
      boardBg: '#202124',
      stripBg: '#292A2D',
      keyBg: '#3C4043',
      keyPressedBg: '#80868B',
      specialKeyBg: '#303134',
      accentBg: '#8AB4F8',
      accentContent: '#062E6F',
      keyText: '#FFFFFF',
      keyHintText: '#9AA0A6',
      borderColor: '#5F6368',
      chipBg: '#3C4043',
      chipHighlightBg: '#0842A0',
    };
  }
  return {
    dark: false,
    primary: '#4285F4',
    onPrimary: '#FFFFFF',
    primaryContainer: '#D3E3FD',
    onPrimaryContainer: '#041E49',
    success: '#34A853',
    warning: '#FBBC05',
    error: '#EA4335',
    background: '#FFFFFF',
    onBackground: '#202124',
    surface: '#FFFFFF',
    onSurface: '#202124',
    surfaceVariant: '#F1F3F4',
    onSurfaceVariant: '#5F6368',
    outline: '#DADCE0',
    boardBg: '#F1F3F4',
    stripBg: '#F8F9FA',
    keyBg: '#FFFFFF',
    keyPressedBg: '#BDC1C6',
    specialKeyBg: '#DADCE0',
    accentBg: '#4285F4',
    accentContent: '#FFFFFF',
    keyText: '#202124',
    keyHintText: '#5F6368',
    borderColor: '#DADCE0',
    chipBg: '#F1F3F4',
    chipHighlightBg: '#D3E3FD',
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
  const isSelected = selectedSubId === id;
  return (
    <div
      onClick={(e) => {
        e.stopPropagation();
        onSelectSub(id);
      }}
      title={tagLabel}
      className={`relative rounded-lg transition-all cursor-pointer ${className}`}
      style={{
        outline: isSelected
          ? '2px solid #1A73E8'
          : showHotspots
            ? '1px dashed rgba(26, 115, 232, 0.55)'
            : 'none',
        outlineOffset: isSelected ? '2px' : '1px',
      }}
    >
      {children}
    </div>
  );
}
