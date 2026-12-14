import {useMemo, useState} from "react";
import {addDays, parseDay, toDay, today} from "../utility/Helpers.ts";

// single: one day · range: first and last day of a workshop · multi: every day of a series
export type CalendarMode = "single" | "range" | "multi";

type CalendarPickerProps = {
    mode: CalendarMode;
    // chosen days as "2026-12-21"; in range mode only the first day
    dates: string[];
    // last day in range mode, "" if the workshop has one day
    endDate?: string;
    maxDates?: number;
    // longest allowed range in days
    maxRangeDays?: number;
    onChange: (dates: string[], endDate: string) => void;
};

const WEEKDAYS = ["Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"];
const MONTH_NAMES = ["January", "February", "March", "April", "May", "June",
    "July", "August", "September", "October", "November", "December"];

const monthKey = (year: number, month: number) => `${year}-${String(month + 1).padStart(2, "0")}`;

export default function CalendarPicker({mode, dates, endDate = "", maxDates = 60, maxRangeDays = 31, onChange}: Readonly<CalendarPickerProps>) {
    const todayDay = useMemo(() => today(), []);
    const [visible, setVisible] = useState(() => {
        const first = parseDay(dates[0]) ?? new Date();
        return {year: first.getFullYear(), month: first.getMonth()};
    });

    const selected = useMemo(() => new Set(dates), [dates]);
    const rangeStart = mode === "range" ? dates[0] ?? "" : "";
    const rangeEnd = mode === "range" ? endDate : "";

    // empty cells before the 1st, then every day of the month (weeks start on Monday)
    const cells = useMemo(() => {
        const lead = (new Date(visible.year, visible.month, 1).getDay() + 6) % 7;
        const dayCount = new Date(visible.year, visible.month + 1, 0).getDate();
        const list: (string | null)[] = new Array<string | null>(lead).fill(null);
        for (let d = 1; d <= dayCount; d++) {
            list.push(toDay(new Date(visible.year, visible.month, d)));
        }
        return list;
    }, [visible]);

    // going back is only useful down to the current month (or the month of an already chosen day)
    const earliest = [todayDay, ...dates].sort((a, b) => a.localeCompare(b))[0].slice(0, 7);
    const canGoBack = monthKey(visible.year, visible.month) > earliest;

    function move(step: number) {
        setVisible(v => {
            const d = new Date(v.year, v.month + step, 1);
            return {year: d.getFullYear(), month: d.getMonth()};
        });
    }

    function pick(day: string) {
        if (mode === "single") {
            onChange([day], "");
            return;
        }
        if (mode === "range") {
            const startsNewRange = !rangeStart || rangeEnd !== "" || day <= rangeStart || day > addDays(rangeStart, maxRangeDays - 1);
            onChange(startsNewRange ? [day] : [rangeStart], startsNewRange ? "" : day);
            return;
        }
        if (selected.has(day)) {
            onChange(dates.filter(d => d !== day), "");
        } else if (dates.length < maxDates) {
            onChange([...dates, day].sort((a, b) => a.localeCompare(b)), "");
        }
    }

    // series only: a tap on "Mon" marks every Monday of the shown month (or unmarks them if all are marked)
    function pickWeekday(column: number) {
        const days = cells.filter((day, index): day is string => day !== null && index % 7 === column && day >= todayDay);
        if (days.length === 0) return;
        if (days.every(day => selected.has(day))) {
            onChange(dates.filter(d => !days.includes(d)), "");
            return;
        }
        const merged = [...dates];
        for (const day of days) {
            if (!selected.has(day) && merged.length < maxDates) merged.push(day);
        }
        onChange(merged.sort((a, b) => a.localeCompare(b)), "");
    }

    function dayClass(day: string, isSelected: boolean, inRange: boolean, disabled: boolean): string {
        const base = "h-10 w-full rounded-lg text-sm transition-colors ";
        if (isSelected) return base + "bg-amber-500 font-semibold text-black cursor-pointer";
        if (inRange) return base + "bg-amber-500/20 text-amber-100 cursor-pointer";
        if (disabled) return base + "text-neutral-600 cursor-not-allowed";
        const todayRing = day === todayDay ? "ring-1 ring-inset ring-amber-500/70 " : "";
        return base + todayRing + "text-neutral-200 hover:bg-neutral-700 cursor-pointer";
    }

    return (
        <div className="w-full select-none rounded-xl border border-neutral-700 bg-neutral-800/60 p-3" data-calendar-mode={mode}>
            <div className="mb-2 flex items-center justify-between">
                <button
                    type="button"
                    aria-label="Previous month"
                    disabled={!canGoBack}
                    onClick={() => move(-1)}
                    className="h-9 w-9 rounded-lg text-lg text-neutral-200 enabled:cursor-pointer enabled:hover:bg-neutral-700 disabled:text-neutral-600"
                >
                    ‹
                </button>
                <p className="text-sm font-semibold text-white" aria-live="polite">
                    {MONTH_NAMES[visible.month]} {visible.year}
                </p>
                <button
                    type="button"
                    aria-label="Next month"
                    onClick={() => move(1)}
                    className="h-9 w-9 cursor-pointer rounded-lg text-lg text-neutral-200 hover:bg-neutral-700"
                >
                    ›
                </button>
            </div>

            <div className="grid grid-cols-7 gap-1 text-center">
                {WEEKDAYS.map((name, column) => (
                    mode === "multi" ? (
                        <button
                            key={name}
                            type="button"
                            title={`Mark every ${name} of this month`}
                            onClick={() => pickWeekday(column)}
                            className="cursor-pointer rounded-md py-1 text-xs font-medium text-amber-400 hover:bg-neutral-700"
                        >
                            {name}
                        </button>
                    ) : (
                        <span key={name} className="py-1 text-xs font-medium text-neutral-400">{name}</span>
                    )
                ))}

                {cells.map((day, index) => {
                    if (day === null) {
                        return <span key={"empty" + index}/>;
                    }
                    const isSelected = selected.has(day) || (rangeEnd !== "" && day === rangeEnd);
                    const inRange = rangeEnd !== "" && day > rangeStart && day < rangeEnd;
                    // past days cannot be chosen; in a series an already chosen past day can still be removed
                    const disabled = day < todayDay && !(mode === "multi" && isSelected);
                    return (
                        <button
                            key={day}
                            type="button"
                            data-day={day}
                            aria-pressed={isSelected}
                            disabled={disabled}
                            onClick={() => pick(day)}
                            className={dayClass(day, isSelected, inRange, disabled)}
                        >
                            {Number(day.slice(8, 10))}
                        </button>
                    );
                })}
            </div>
        </div>
    );
}
