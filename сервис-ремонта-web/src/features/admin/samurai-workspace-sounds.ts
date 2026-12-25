const STORAGE_PREFIX = "samurai-workspace-reminders-v1";
const COMPLETION_SOUND_KEY = `${STORAGE_PREFIX}:completion-sound`;
const QUIET_HOURS_KEY = `${STORAGE_PREFIX}:quiet-hours`;

const readStoredBoolean = (key: string, fallback: boolean) => {
  if (typeof window === "undefined") return fallback;
  try {
    const saved = window.localStorage.getItem(key);
    return saved === null ? fallback : saved === "true";
  } catch {
    return fallback;
  }
};

export const isSamuraiQuietHoursNow = (now = new Date()) => {
  const hour = now.getHours();
  return hour >= 22 || hour < 8;
};

export const playSamuraiSoftChime = () => {
  if (typeof window === "undefined" || !("AudioContext" in window)) return;
  try {
    const audio = new window.AudioContext();
    const startAt = audio.currentTime;
    [660, 880].forEach((frequency, index) => {
      const start = startAt + index * 0.17;
      const oscillator = audio.createOscillator();
      const gain = audio.createGain();
      oscillator.type = "sine";
      oscillator.frequency.value = frequency;
      gain.gain.setValueAtTime(0.001, start);
      gain.gain.exponentialRampToValueAtTime(0.075, start + 0.025);
      gain.gain.exponentialRampToValueAtTime(0.001, start + 0.2);
      oscillator.connect(gain);
      gain.connect(audio.destination);
      oscillator.start(start);
      oscillator.stop(start + 0.21);
    });
    window.setTimeout(() => void audio.close().catch(() => undefined), 650);
  } catch {
    // Browsers may block page audio until the user interacts with the site.
  }
};

export const playSamuraiCompletionChimeIfEnabled = () => {
  if (!readStoredBoolean(COMPLETION_SOUND_KEY, true)) return;
  if (readStoredBoolean(QUIET_HOURS_KEY, true) && isSamuraiQuietHoursNow()) return;
  playSamuraiSoftChime();
};
