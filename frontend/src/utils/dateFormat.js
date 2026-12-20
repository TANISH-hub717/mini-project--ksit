const SHORT_MONTHS = [
  'Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun',
  'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec',
];

const ISO_DATE_ONLY_RE = /^(\d{4})-(\d{2})-(\d{2})$/;
const TIME_24_RE = /^([01]?\d|2[0-3]):([0-5]\d)(?::[0-5]\d)?$/;
const TIME_12_RE = /^(0?[1-9]|1[0-2]):([0-5]\d)\s*(AM|PM)$/i;

function formatParts(year, monthIndex, day) {
  if (monthIndex < 0 || monthIndex > 11 || day < 1 || day > 31) {
    return null;
  }
  const check = new Date(year, monthIndex, day);
  if (
    check.getFullYear() !== year ||
    check.getMonth() !== monthIndex ||
    check.getDate() !== day
  ) {
    return null;
  }
  return `${String(day).padStart(2, '0')} ${SHORT_MONTHS[monthIndex]} ${year}`;
}

/**
 * Splits a 24-hour time ("HH:mm" or "HH:mm:ss") into { hour12: 1..12, minute: 0..59, period: 'AM'|'PM' }.
 */
export function to12HourParts(timeValue) {
  if (!timeValue || typeof timeValue !== 'string') return null;
  const match = TIME_24_RE.exec(timeValue.trim());
  if (!match) return null;
  const hour24 = Number(match[1]);
  const minute = Number(match[2]);
  const period = hour24 >= 12 ? 'PM' : 'AM';
  const hour12 = hour24 % 12 === 0 ? 12 : hour24 % 12;
  return { hour12, minute, period };
}

/**
 * Converts 12-hour parts (hour12: 1..12, minute: 0..59, period: 'AM'|'PM') to strict 24-hour "HH:mm".
 */
export function to24HourTime(hour12, minute, period) {
  const h = Number(hour12);
  const m = Number(minute);
  const p = String(period || '').toUpperCase();
  if (!Number.isInteger(h) || h < 1 || h > 12) return null;
  if (!Number.isInteger(m) || m < 0 || m > 59) return null;
  if (p !== 'AM' && p !== 'PM') return null;

  let hour24 = h % 12;
  if (p === 'PM') hour24 += 12;
  return `${String(hour24).padStart(2, '0')}:${String(m).padStart(2, '0')}`;
}

/**
 * Parses a user-entered 12-hour "hh:mm AM/PM" string into backend-compatible 24-hour "HH:mm".
 */
export function parse12HourTo24Hour(inputStr) {
  if (!inputStr || typeof inputStr !== 'string') return null;
  const match = TIME_12_RE.exec(inputStr.trim());
  if (!match) return null;
  return to24HourTime(Number(match[1]), Number(match[2]), match[3].toUpperCase());
}

/**
 * Formats a date-only string (YYYY-MM-DD), ISO timestamp, or Date instance
 * as "DD MMM YYYY" (e.g. "06 Apr 2028").
 * Date-only strings are parsed without timezone conversion to prevent off-by-one shifts.
 */
export function formatDate(value, fallback = 'N/A') {
  if (value === null || value === undefined || value === '') {
    return fallback;
  }

  if (typeof value === 'string') {
    const trimmed = value.trim();
    const match = ISO_DATE_ONLY_RE.exec(trimmed);
    if (match) {
      const year = Number(match[1]);
      const monthIndex = Number(match[2]) - 1;
      const day = Number(match[3]);
      return formatParts(year, monthIndex, day) || fallback;
    }
  }

  const parsed = value instanceof Date ? value : new Date(value);
  if (Number.isNaN(parsed.getTime())) {
    return fallback;
  }

  return formatParts(
    parsed.getFullYear(),
    parsed.getMonth(),
    parsed.getDate()
  ) || fallback;
}

/**
 * Formats a timestamp or Date as "DD MMM YYYY, hh:mm AM/PM" (12-hour time).
 */
export function formatDateTime(value, fallback = 'N/A') {
  if (value === null || value === undefined || value === '') {
    return fallback;
  }

  if (typeof value === 'string' && ISO_DATE_ONLY_RE.test(value.trim())) {
    return formatDate(value, fallback);
  }

  const parsed = value instanceof Date ? value : new Date(value);
  if (Number.isNaN(parsed.getTime())) {
    return fallback;
  }

  const datePart = formatParts(
    parsed.getFullYear(),
    parsed.getMonth(),
    parsed.getDate()
  );
  if (!datePart) {
    return fallback;
  }

  const h24 = parsed.getHours();
  const period = h24 >= 12 ? 'PM' : 'AM';
  const h12 = String(h24 % 12 === 0 ? 12 : h24 % 12).padStart(2, '0');
  const minutes = String(parsed.getMinutes()).padStart(2, '0');
  return `${datePart}, ${h12}:${minutes} ${period}`;
}

/**
 * Formats a 24-hour time string ("HH:MM:SS" or "HH:MM") as "hh:mm AM/PM".
 */
export function formatTime12(timeValue, fallback = '') {
  const parts = to12HourParts(timeValue);
  if (!parts) return fallback;
  return `${String(parts.hour12).padStart(2, '0')}:${String(parts.minute).padStart(2, '0')} ${parts.period}`;
}

/**
 * Extracts raw 24-hour "HH:MM" from a backend time string.
 */
export function formatTime24(timeValue, fallback = '') {
  if (!timeValue || typeof timeValue !== 'string') {
    return fallback;
  }
  return timeValue.slice(0, 5);
}

/**
 * Formats a booking schedule slot as "DD MMM YYYY (Whole Day)" or "DD MMM YYYY (hh:mm AM/PM–hh:mm AM/PM)".
 */
export function formatBookingSlot(eventDate, startTime, endTime, wholeDay) {
  const datePart = formatDate(eventDate);
  if (wholeDay) {
    return `${datePart} (Whole Day)`;
  }
  const start = formatTime12(startTime);
  const end = formatTime12(endTime);
  if (!start || !end) {
    return datePart;
  }
  return `${datePart} (${start}–${end})`;
}
