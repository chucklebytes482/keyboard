export async function copyToClipboard(text: string): Promise<boolean> {
  if (typeof window !== 'undefined') {
    const bridge = (window as unknown as { AndroidPreviewBridge?: { copyText?: (t: string) => boolean } }).AndroidPreviewBridge;
    if (bridge?.copyText) {
      try {
        if (bridge.copyText(text)) return true;
      } catch {
        // Fallback below
      }
    }
  }

  if (typeof document !== 'undefined') {
    try {
      const textarea = document.createElement('textarea');
      textarea.value = text;
      textarea.setAttribute('readonly', '');
      textarea.style.position = 'fixed';
      textarea.style.top = '0';
      textarea.style.left = '-9999px';
      textarea.style.opacity = '0';
      document.body.appendChild(textarea);
      textarea.focus();
      textarea.select();
      textarea.setSelectionRange(0, text.length);
      const copied = document.execCommand('copy');
      document.body.removeChild(textarea);
      if (copied) return true;
    } catch {
      // Fallback below
    }
  }

  if (typeof navigator !== 'undefined' && navigator.clipboard?.writeText) {
    try {
      await navigator.clipboard.writeText(text);
      return true;
    } catch {
      return false;
    }
  }

  return false;
}
