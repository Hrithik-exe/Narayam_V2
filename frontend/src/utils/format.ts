// Money is whole paise. Only string and integer operations are used: no division, no fractions.

/** 12345600 -> "₹1,23,456.00", -15000 -> "-₹150.00". Throws on anything but a safe integer. */
export function formatPaise(paise: number): string {
  if (!Number.isSafeInteger(paise)) {
    throw new RangeError(`Not a safe integer paise amount: ${paise}`);
  }
  const digits = String(Math.abs(paise)).padStart(3, '0');
  const rupees = digits.slice(0, -2);
  // Indian grouping: the last three digits, then pairs.
  const head = rupees.slice(0, -3).replace(/\B(?=(\d{2})+$)/g, ',');
  const grouped = head ? `${head},${rupees.slice(-3)}` : rupees;
  return `${paise < 0 ? '-' : ''}₹${grouped}.${digits.slice(-2)}`;
}

// Plain digits, or correct Indian grouping; optional ₹; at most two decimals.
const RUPEES = /^(?:₹\s*)?(\d+|\d{1,2}(?:,\d{2})*,\d{3})(?:\.(\d{1,2}))?$/;

/** Typed rupees -> paise. Returns null for invalid, negative or too-large input. */
export function parseRupeesToPaise(input: string): number | null {
  const match = RUPEES.exec(input.trim());
  const rupees = match?.[1];
  if (!rupees) {
    return null;
  }
  const paise = Number(rupees.replaceAll(',', '') + (match[2] ?? '').padEnd(2, '0'));
  return Number.isSafeInteger(paise) ? paise : null;
}

const IST_PARTS = new Intl.DateTimeFormat('en-US', {
  timeZone: 'Asia/Kolkata',
  calendar: 'gregory',
  numberingSystem: 'latn',
  year: 'numeric',
  month: '2-digit',
  day: '2-digit',
  hour: '2-digit',
  minute: '2-digit',
  hourCycle: 'h23',
});

function istParts(instant: Date) {
  const parts = new Map(IST_PARTS.formatToParts(instant).map((p) => [p.type, p.value]));
  const get = (type: Intl.DateTimeFormatPartTypes) => parts.get(type) ?? '';
  return {
    date: `${get('year')}-${get('month')}-${get('day')}`,
    time: `${get('hour')}:${get('minute')}`,
  };
}

/** Today's IST business date as yyyy-MM-dd. */
export function todayIst(now: Date = new Date()): string {
  return istParts(now).date;
}

/** True only for a real calendar date written as yyyy-MM-dd (so 2026-02-30 is false). */
export function isValidDate(value: string): boolean {
  const match = /^(\d{4})-(\d{2})-(\d{2})$/.exec(value);
  if (!match) {
    return false;
  }
  const [year, month, day] = [Number(match[1]), Number(match[2]), Number(match[3])];
  const date = new Date(0);
  date.setUTCFullYear(year, month - 1, day);
  return date.getUTCMonth() === month - 1 && date.getUTCDate() === day;
}

/** "2026-12-27T14:30:00Z" -> "2026-12-27 20:00" in IST. Returns null if not a valid UTC instant. */
export function formatInstantIst(iso: string): string | null {
  const match = /^(\d{4}-\d{2}-\d{2})T([01]\d|2[0-3]):[0-5]\d(?::[0-5]\d(?:\.\d+)?)?Z$/.exec(iso);
  if (!match?.[1] || !isValidDate(match[1])) {
    return null;
  }
  const { date, time } = istParts(new Date(iso));
  return `${date} ${time}`;
}
