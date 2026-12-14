// Small date helpers. A "day" is always a string like "2026-12-21" (what the server sends as LocalDate).
import type {CapoEvent} from "../types/CapoEvent.ts";

const MONTHS = ["Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"];
const WEEKDAYS = ["Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat"];

const pad = (n: number) => String(n).padStart(2, "0");

export function toDay(date: Date): string {
    return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`;
}

export function today(): string {
    return toDay(new Date());
}

// local midnight of that day; undefined if the text is not a day
export function parseDay(day?: string | null): Date | undefined {
    if (!day) return undefined;
    const [y, m, d] = day.slice(0, 10).split("-").map(Number);
    if (![y, m, d].every(Number.isFinite)) return undefined;
    return new Date(y, m - 1, d);
}

export function addDays(day: string, days: number): string {
    const date = parseDay(day) ?? new Date();
    date.setDate(date.getDate() + days);
    return toDay(date);
}

// "21 Dec 2026"
export function formatDay(day?: string | null): string {
    const date = parseDay(day);
    if (!date) return "";
    return `${date.getDate()} ${MONTHS[date.getMonth()]} ${date.getFullYear()}`;
}

// "Mon, 21 Dec"
export function formatDayShort(day?: string | null): string {
    const date = parseDay(day);
    if (!date) return "";
    return `${WEEKDAYS[date.getDay()]}, ${date.getDate()} ${MONTHS[date.getMonth()]}`;
}

// "19:00:00" -> "19:00"
export function formatTime(time?: string | null): string {
    if (!time || time.length < 5) return "";
    return time.slice(0, 5);
}

// "21 Dec 2026" or, for a workshop over several days, "21 – 23 Dec 2026"
export function formatDayRange(start?: string | null, end?: string | null): string {
    const from = parseDay(start);
    const to = parseDay(end);
    if (!from) return "";
    if (!to || to.getTime() <= from.getTime()) return formatDay(start);
    if (from.getFullYear() !== to.getFullYear()) return `${formatDay(start)} – ${formatDay(end)}`;
    if (from.getMonth() !== to.getMonth()) return `${from.getDate()} ${MONTHS[from.getMonth()]} – ${formatDay(end)}`;
    return `${from.getDate()} – ${formatDay(end)}`;
}

// the line shown on cards: next date, plus the time for rodas
export function formatEventWhen(event: CapoEvent): string {
    const day = event.nextDate ?? event.dates[0];
    if (event.eventType === "WORKSHOP") {
        return formatDayRange(day, event.dates.length <= 1 ? event.endDate : null);
    }
    const time = formatTime(event.startTime);
    return time ? `${formatDay(day)} · ${time}` : formatDay(day);
}

// "2 hours ago", "3 days ago"
export function formatAgo(dateTime?: string | null): string {
    if (!dateTime) return "";
    const then = new Date(dateTime).getTime();
    if (!Number.isFinite(then)) return "";
    const minutes = Math.max(0, Math.round((Date.now() - then) / 60000));
    if (minutes < 1) return "just now";
    if (minutes < 60) return `${minutes} min ago`;
    const hours = Math.round(minutes / 60);
    if (hours < 24) return hours === 1 ? "1 hour ago" : `${hours} hours ago`;
    const days = Math.round(hours / 24);
    return days === 1 ? "yesterday" : `${days} days ago`;
}

// --- for the date fields of the filter bar ---

export function nowAsDate(): string {
    return today();
}

// "2026-12-21" -> "2026-12-21T00:00" (the search expects a date with time)
export function dateToStartOfDayLocalDateTime(date: string): string {
    if (!date) return "";
    return `${date}T00:00`;
}

export function addOneDayToDateInput(dateInput?: string): string | undefined {
    if (!parseDay(dateInput)) return undefined;
    return addDays(dateInput as string, 1);
}
