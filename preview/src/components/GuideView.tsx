import React, { useMemo, useState } from 'react';
import { BatteryFull, CellSignalFull as Signal, WifiHigh as Wifi } from '@phosphor-icons/react';
import { KEYBOARD_FEATURES } from '../data/keyboardCatalog';
import { GUIDE_STEPS, GUIDE_UI_STRINGS } from '../data/guideCatalog';
import { AppScreenPreview } from './AppScreenPreviews';
import { ImePreview } from './ImePreviews';
import { PreviewLang, getAndroidPalette } from './PreviewTheme';

interface GuideViewProps {
  darkTheme: boolean;
  lang: PreviewLang;
}

export const GuideView: React.FC<GuideViewProps> = ({ darkTheme, lang }) => {
  const [activeStepId, setActiveStepId] = useState<string>(GUIDE_STEPS[0].id);
  const [phoneFeatureId, setPhoneFeatureId] = useState<string>(GUIDE_STEPS[0].featureId);

  const activeStep = useMemo(
    () => GUIDE_STEPS.find((s) => s.id === activeStepId) ?? GUIDE_STEPS[0],
    [activeStepId]
  );

  const activePhoneFeature = useMemo(
    () => KEYBOARD_FEATURES.find((f) => f.id === phoneFeatureId) ?? KEYBOARD_FEATURES[0],
    [phoneFeatureId]
  );

  const androidPalette = useMemo(() => getAndroidPalette(darkTheme), [darkTheme]);
  const labels = GUIDE_UI_STRINGS[lang];

  const palette = darkTheme
    ? {
        bg: '#121417',
        surface: '#181B20',
        surfaceVariant: '#22262C',
        border: '#272A30',
        text: '#F3F4F6',
        textMuted: '#9CA3AF',
        primary: '#F3F4F6',
        primarySoft: '#22262C',
      }
    : {
        bg: '#FFFFFF',
        surface: '#FAFAFA',
        surfaceVariant: '#F4F4F5',
        border: '#E5E7EB',
        text: '#111827',
        textMuted: '#52525B',
        primary: '#111827',
        primarySoft: '#F4F4F5',
      };

  const handleSelectStep = (stepId: string) => {
    const step = GUIDE_STEPS.find((s) => s.id === stepId);
    if (!step) return;
    setActiveStepId(step.id);
    setPhoneFeatureId(step.featureId);
  };

  const handlePhoneNavigate = (featureId: string) => {
    setPhoneFeatureId(featureId);
    const match = GUIDE_STEPS.find((s) => s.featureId === featureId);
    if (match) {
      setActiveStepId(match.id);
    }
  };

  return (
    <div
      className="min-h-dvh w-full flex items-center justify-center p-3 sm:p-5"
      style={{
        backgroundColor: palette.bg,
        color: palette.text,
        fontFamily: 'Geist, system-ui, sans-serif',
      }}
    >
      <div className="w-full max-w-[780px] grid grid-cols-1 md:grid-cols-[minmax(0,1fr)_336px] gap-4 md:gap-6 items-center">
        {/* Step selector + plain non-technical copy (borderless flat list) */}
        <div className="min-w-0 space-y-3">
          <div
            className="flex md:flex-col overflow-x-auto no-scrollbar md:divide-y"
            style={{ borderColor: palette.border }}
          >
            {GUIDE_STEPS.map((step, index) => {
              const selected = step.id === activeStep.id;
              return (
                <button
                  key={step.id}
                  type="button"
                  onClick={() => handleSelectStep(step.id)}
                  className="text-left px-3 py-2.5 border-b-2 md:border-b-0 md:border-l-2 transition-colors shrink-0 md:shrink flex items-center gap-2.5"
                  style={{
                    backgroundColor: selected ? palette.surfaceVariant : 'transparent',
                    borderColor: selected ? palette.primary : 'transparent',
                    color: selected ? palette.text : palette.textMuted,
                  }}
                >
                  <span
                    className="w-5 h-5 rounded-full text-[11px] font-medium flex items-center justify-center shrink-0 tabular-nums"
                    style={{
                      backgroundColor: selected ? palette.primary : palette.surfaceVariant,
                      color: selected ? (darkTheme ? '#121417' : '#FFFFFF') : palette.textMuted,
                    }}
                  >
                    {index + 1}
                  </span>
                  <span className="text-[13px] font-medium whitespace-nowrap md:whitespace-normal">
                    {lang === 'id' ? step.titleId : step.titleEn}
                  </span>
                </button>
              );
            })}
          </div>

          <div
            className="pl-3 py-1 border-l-2 space-y-1"
            style={{ borderColor: palette.border }}
          >
            <div className="text-[14px] font-medium" style={{ color: palette.text }}>
              {lang === 'id' ? activeStep.titleId : activeStep.titleEn}
            </div>
            <p className="text-[13px] leading-relaxed" style={{ color: palette.textMuted }}>
              {lang === 'id' ? activeStep.summaryId : activeStep.summaryEn}
            </p>
            <p className="text-[12px]" style={{ color: palette.text }}>
              {lang === 'id' ? activeStep.tipId : activeStep.tipEn}
            </p>
          </div>
        </div>

        {/* Interactive Phone Frame without developer hotspots */}
        <div className="flex flex-col items-center justify-center gap-2">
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

              <div className="flex-1 min-h-0 overflow-hidden">
                {activePhoneFeature.category === 'ime' ? (
                  <ImePreview
                    featureId={activePhoneFeature.id}
                    palette={androidPalette}
                    lang={lang}
                    showHotspots={false}
                    selectedSubId={null}
                    onSelectSub={() => {}}
                  />
                ) : (
                  <AppScreenPreview
                    featureId={activePhoneFeature.id}
                    palette={androidPalette}
                    lang={lang}
                    showHotspots={false}
                    selectedSubId={null}
                    onSelectSub={() => {}}
                    onJumpToFeature={handlePhoneNavigate}
                  />
                )}
              </div>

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

          <div className="text-[11px]" style={{ color: palette.textMuted }}>
            {labels.interactiveHint}
          </div>
        </div>
      </div>
    </div>
  );
};
