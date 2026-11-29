/**
 * Utility functions for time handling in the Jira Clone UI.
 */

/**
 * Format minutes into a user-friendly time string, e.g. 90 -> "1h 30m", 120 -> "2h", 45 -> "45m"
 */
export function formatMinutes(minutes: number | null | undefined): string {
  if (!minutes || minutes <= 0) return "0m";

  const h = Math.floor(minutes / 60);
  const m = Math.round(minutes % 60);

  if (h > 0 && m > 0) return `${h}h ${m}m`;
  if (h > 0) return `${h}h`;
  return `${m}m`;
}

export interface TimeValidationResult {
  isValid: boolean;
  minutes: number;
  errorMessage?: string;
}

/**
 * Validates a user-entered time duration string.
 *
 * Rules:
 *  - Explicitly rejects any negative sign (e.g. "-5m", "-1h", "-2d", "-1h 30m").
 *  - Enforces positive values (> 0) unless allowZero is true.
 *  - Rejects malformed or partially unparseable strings (e.g. "abc", "1h 30x").
 *  - Supports single-unit and composite formats: "5m", "30m", "2h", "1h 30m", "1.5h", "2d", "120".
 */
export function validateTimeInput(
  input: string,
  options?: {
    fieldName?: string;
    allowZero?: boolean;
    required?: boolean;
  }
): TimeValidationResult {
  const fieldName = options?.fieldName || "Time value";
  const allowZero = options?.allowZero ?? false;
  const required = options?.required ?? true;

  if (!input || !input.trim()) {
    if (!required) {
      return { isValid: true, minutes: 0 };
    }
    return {
      isValid: false,
      minutes: 0,
      errorMessage: `${fieldName} is required.`,
    };
  }

  const trimmed = input.trim();

  // Reject negative inputs
  if (trimmed.includes("-")) {
    return {
      isValid: false,
      minutes: 0,
      errorMessage: `${fieldName} cannot be negative.`,
    };
  }

  const lower = trimmed.toLowerCase();

  // Plain number: e.g. "120"
  if (/^\d+(\.\d+)?$/.test(lower)) {
    const mins = Math.round(parseFloat(lower));
    if (mins === 0 && !allowZero) {
      return {
        isValid: false,
        minutes: 0,
        errorMessage: `${fieldName} must be greater than 0 minutes.`,
      };
    }
    return { isValid: true, minutes: mins };
  }

  // Single-unit patterns: "2d", "1.5h", "30m"
  const dayMatch = lower.match(/^(\d+(\.\d+)?)\s*d$/);
  if (dayMatch) {
    const mins = Math.round(parseFloat(dayMatch[1]) * 8 * 60);
    if (mins === 0 && !allowZero) {
      return {
        isValid: false,
        minutes: 0,
        errorMessage: `${fieldName} must be greater than 0 minutes.`,
      };
    }
    return { isValid: true, minutes: mins };
  }

  const hourMatch = lower.match(/^(\d+(\.\d+)?)\s*h$/);
  if (hourMatch) {
    const mins = Math.round(parseFloat(hourMatch[1]) * 60);
    if (mins === 0 && !allowZero) {
      return {
        isValid: false,
        minutes: 0,
        errorMessage: `${fieldName} must be greater than 0 minutes.`,
      };
    }
    return { isValid: true, minutes: mins };
  }

  const minMatch = lower.match(/^(\d+(\.\d+)?)\s*m$/);
  if (minMatch) {
    const mins = Math.round(parseFloat(minMatch[1]));
    if (mins === 0 && !allowZero) {
      return {
        isValid: false,
        minutes: 0,
        errorMessage: `${fieldName} must be greater than 0 minutes.`,
      };
    }
    return { isValid: true, minutes: mins };
  }

  // Composite strings: "1h 30m", "2d 3h"
  const tokens = lower.split(/\s+/);
  let total = 0;
  let matched = false;

  for (const token of tokens) {
    const d = token.match(/^(\d+(\.\d+)?)d$/);
    const h = token.match(/^(\d+(\.\d+)?)h$/);
    const m = token.match(/^(\d+(\.\d+)?)m$/);
    if (d) {
      total += parseFloat(d[1]) * 8 * 60;
      matched = true;
    } else if (h) {
      total += parseFloat(h[1]) * 60;
      matched = true;
    } else if (m) {
      total += parseFloat(m[1]);
      matched = true;
    } else {
      return {
        isValid: false,
        minutes: 0,
        errorMessage: `Invalid format: "${token}". Use formats like 2h, 30m, 1h 30m, 2d.`,
      };
    }
  }

  if (!matched) {
    return {
      isValid: false,
      minutes: 0,
      errorMessage: `Invalid time format. Use formats like 2h, 30m, 1h 30m, 2d.`,
    };
  }

  const finalMins = Math.round(total);
  if (finalMins === 0 && !allowZero) {
    return {
      isValid: false,
      minutes: 0,
      errorMessage: `${fieldName} must be greater than 0 minutes.`,
    };
  }

  return { isValid: true, minutes: finalMins };
}

/**
 * Parse flexible time strings into minutes.
 * Supported formats (case-insensitive, whitespace optional):
 *   - "5m" -> 5
 *   - "30m" -> 30
 *   - "2h" -> 120
 *   - "1h 30m" -> 90
 *   - "1.5h" -> 90
 *   - "2d" -> 960 (8 hours per day)
 *   - "2d 3h" -> 1140
 *   - "45m" -> 45
 *   - "120" -> 120 (plain numbers interpreted as minutes)
 *
 * Negative values (e.g. "-5m", "-5h", "-1h 30m", "-2d") are invalid and rejected (returns 0).
 * Invalid or malformed inputs return 0 and are never silently converted into valid positive durations.
 */
export function parseTimeToMinutes(input: string): number {
  const result = validateTimeInput(input, { allowZero: true, required: false });
  return result.isValid ? result.minutes : 0;
}

/**
 * Format timestamp into relative time string, e.g. "Just now", "5m ago", "2h ago", "3d ago"
 */
export function formatRelativeTime(
  dateInput: string | number | Date | null | undefined
): string {
  if (!dateInput) return "";
  const date = new Date(dateInput);
  if (isNaN(date.getTime())) return "";

  const now = new Date();
  const diffInSeconds = Math.floor((now.getTime() - date.getTime()) / 1000);

  if (diffInSeconds < 30) return "Just now";
  if (diffInSeconds < 60) return `${diffInSeconds}s ago`;

  const diffInMinutes = Math.floor(diffInSeconds / 60);
  if (diffInMinutes < 60) return `${diffInMinutes}m ago`;

  const diffInHours = Math.floor(diffInMinutes / 60);
  if (diffInHours < 24) return `${diffInHours}h ago`;

  const diffInDays = Math.floor(diffInHours / 24);
  if (diffInDays < 7) return `${diffInDays}d ago`;

  return date.toLocaleDateString(undefined, { month: "short", day: "numeric" });
}
