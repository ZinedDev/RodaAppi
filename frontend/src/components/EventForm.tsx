import {type ReactNode, useEffect, useMemo, useState} from "react";
import {useForm} from "react-hook-form";
import type {EventFormValue} from "../types/CapoEvent.ts";
import PictureUpload from "./PictureUpload.tsx";
import type {CityData, CountryData, StateData} from "../types/GeoData.ts";
import {fetchCities, fetchStates} from "../utility/AxiosUtilities.ts";
import {formatDayRange, formatDayShort, parseDay} from "../utility/Helpers.ts";
import CalendarPicker, {type CalendarMode} from "./CalendarPicker.tsx";

type EventFormProps = {
    submitText: string;
    initialValue: EventFormValue;
    // rejects with a message for the user if the server does not accept the event
    submit: (value: EventFormValue) => Promise<void>;
    countries: CountryData[];
    // which kinds of event the user may still publish (2 rodas and 1 workshop at the same time)
    canPublish: { RODA: boolean; WORKSHOP: boolean };
};

const MAX_DATES = 60;

const inputClass = "w-full rounded-lg border border-neutral-700 bg-neutral-800 px-3 py-2 text-sm text-white "
    + "placeholder:text-neutral-500 focus:border-amber-500 focus:outline-none disabled:opacity-50";
const labelClass = "mb-1 block text-xs font-medium text-neutral-400";

function Section({title, children}: Readonly<{ title: string; children: ReactNode }>) {
    return (
        <section className="rounded-xl border border-neutral-800 bg-neutral-900/60 p-4">
            <h3 className="mb-3 text-xs font-semibold uppercase tracking-wider text-amber-500">{title}</h3>
            <div className="flex flex-col gap-3">{children}</div>
        </section>
    );
}

type ToggleOption<T> = { value: T; label: string; disabled?: boolean };

// two big buttons next to each other, one of them is active
function Toggle<T extends string | boolean>({name, value, options, onChange}: Readonly<{
    name: string; value: T; options: ToggleOption<T>[]; onChange: (value: T) => void
}>) {
    return (
        <div role="radiogroup" aria-label={name} className="grid grid-cols-2 gap-1 rounded-xl border border-neutral-700 bg-neutral-800 p-1">
            {options.map(option => {
                const active = option.value === value;
                let look = "cursor-pointer text-neutral-300 hover:bg-neutral-700";
                if (active) look = "bg-amber-500 font-semibold text-black";
                else if (option.disabled) look = "cursor-not-allowed text-neutral-600";
                return (
                    <button
                        key={String(option.value)}
                        type="button"
                        role="radio"
                        aria-checked={active}
                        disabled={option.disabled && !active}
                        data-toggle={name + "-" + String(option.value)}
                        onClick={() => onChange(option.value)}
                        className={"rounded-lg px-3 py-2.5 text-sm transition-colors " + look}
                    >
                        {option.label}
                    </button>
                );
            })}
        </div>
    );
}

export default function EventForm({initialValue, submitText, submit, countries, canPublish}: Readonly<EventFormProps>) {
    const {register, handleSubmit, watch, setValue, formState: {errors, isSubmitting}} = useForm<EventFormValue>({
        defaultValues: initialValue
    });

    const [submitError, setSubmitError] = useState<string | null>(null);
    const [dateError, setDateError] = useState<string | null>(null);
    const [pictureBusy, setPictureBusy] = useState(false);

    // lists for the region and city fields, remembered together with what they belong to
    const [statesFor, setStatesFor] = useState<{ key: string; list: StateData[] } | null>(null);
    const [citiesFor, setCitiesFor] = useState<{ key: string; list: CityData[] } | null>(null);

    const eventType = watch("eventType");
    const isSeries = watch("isSeries");
    const dates = watch("dates");
    const endDate = watch("endDate");
    const country = watch("locationData.country");
    const state = watch("locationData.state");
    const city = watch("locationData.city");
    const thumbnail = watch("thumbnail");

    const isRoda = eventType === "RODA";
    let calendarMode: CalendarMode = "single";
    if (isSeries) calendarMode = "multi";
    else if (!isRoda) calendarMode = "range";

    const countryIso = useMemo(() => countries.find(c => c.name === country)?.isoCode ?? null, [countries, country]);
    const statesLoaded = countryIso !== null && statesFor?.key === countryIso;
    const states = statesLoaded && statesFor ? statesFor.list : [];
    const stateIso = states.find(s => s.name === state)?.isoCode ?? null;
    const citiesKey = countryIso && stateIso ? countryIso + "/" + stateIso : null;
    const citiesLoaded = citiesKey !== null && citiesFor?.key === citiesKey;
    const cities = citiesLoaded && citiesFor ? citiesFor.list : [];
    // no list to choose from (small country, unknown region): the city is typed in
    const cityAsText = (statesLoaded && states.length === 0) || (citiesLoaded && cities.length === 0);

    useEffect(() => {
        if (!countryIso) return;
        fetchStates(list => setStatesFor({key: countryIso, list}), countryIso).then();
    }, [countryIso]);

    useEffect(() => {
        if (!countryIso || !stateIso) return;
        const key = countryIso + "/" + stateIso;
        fetchCities(list => setCitiesFor({key, list}), countryIso, stateIso).then();
    }, [countryIso, stateIso]);

    function changeType(type: "RODA" | "WORKSHOP") {
        setValue("eventType", type);
        if (type === "RODA") {
            // a roda never lasts several days
            setValue("endDate", "");
        } else {
            // a workshop is always one event, it can last several days in a row
            setValue("isSeries", false);
            setValue("dates", dates.slice(0, 1));
        }
        setDateError(null);
    }

    function changeSeries(series: boolean) {
        setValue("isSeries", series);
        setValue("endDate", "");
        if (!series) setValue("dates", dates.slice(0, 1));
        setDateError(null);
    }

    function changeDates(nextDates: string[], nextEnd: string) {
        setValue("dates", nextDates);
        setValue("endDate", nextEnd);
        setDateError(null);
    }

    async function onFormSubmit(data: EventFormValue) {
        setSubmitError(null);
        if (data.dates.length === 0) {
            setDateError(data.isSeries ? "Please mark at least one day in the calendar." : "Please choose a day in the calendar.");
            return;
        }
        try {
            await submit(data);
        } catch (error) {
            setSubmitError(error instanceof Error ? error.message : "Could not save the event.");
        }
    }

    const dayCount = (() => {
        const from = parseDay(dates[0]);
        const to = parseDay(endDate);
        if (!from || !to) return 1;
        return Math.round((to.getTime() - from.getTime()) / 86400000) + 1;
    })();

    return (
        <form className="flex flex-col gap-4 text-left" onSubmit={handleSubmit(onFormSubmit)} noValidate>
            <Toggle
                name="type"
                value={eventType}
                onChange={changeType}
                options={[
                    {value: "RODA", label: "Roda", disabled: !canPublish.RODA},
                    {value: "WORKSHOP", label: "Workshop", disabled: !canPublish.WORKSHOP},
                ]}
            />
            {(!canPublish.RODA || !canPublish.WORKSHOP) && (
                <p className="-mt-2 text-xs text-neutral-400" data-limit-note>
                    {!canPublish.RODA && "You already have 2 rodas online. "}
                    {!canPublish.WORKSHOP && "You already have 1 workshop online. "}
                    A new one is possible when one of them is over or deleted.
                </p>
            )}

            <Section title="About">
                <div>
                    <label className={labelClass} htmlFor="ef-title">Title</label>
                    <input
                        id="ef-title"
                        className={inputClass + (errors.eventTitle ? " border-red-500" : "")}
                        maxLength={120}
                        placeholder={isRoda ? "e.g. Open roda in the park" : "e.g. Music and bateria workshop"}
                        {...register("eventTitle", {required: "Please give your event a title."})}
                    />
                    {errors.eventTitle && <p className="mt-1 text-xs text-red-400">{errors.eventTitle.message}</p>}
                </div>
                <div>
                    <label className={labelClass} htmlFor="ef-description">Description <span className="text-neutral-600">(optional)</span></label>
                    <textarea
                        id="ef-description"
                        className={inputClass + " resize-y"}
                        rows={3}
                        maxLength={5000}
                        placeholder="What should people know? Who is invited, what to bring ..."
                        {...register("eventDescription")}
                    />
                </div>
                <div>
                    <label className={labelClass} htmlFor="ef-picture">Picture <span className="text-neutral-600">(optional)</span></label>
                    <PictureUpload
                        value={thumbnail}
                        onChange={url => setValue("thumbnail", url)}
                        onBusyChange={setPictureBusy}
                    />
                </div>
            </Section>

            <Section title="Where">
                <div className="grid grid-cols-3 gap-3 max-sm:grid-cols-1">
                    <div>
                        <label className={labelClass} htmlFor="ef-country">Country</label>
                        <select
                            id="ef-country"
                            className={inputClass + (errors.locationData?.country ? " border-red-500" : "")}
                            {...register("locationData.country", {required: true})}
                            value={country}
                            onChange={e => {
                                setValue("locationData.country", e.target.value, {shouldValidate: true});
                                setValue("locationData.state", "");
                                setValue("locationData.city", "");
                            }}
                        >
                            <option value="">Choose a country</option>
                            {country && !countries.some(c => c.name === country) && <option value={country}>{country}</option>}
                            {countries.map(c => <option key={c.isoCode} value={c.name}>{c.name}</option>)}
                        </select>
                    </div>
                    <div>
                        <label className={labelClass} htmlFor="ef-state">Region</label>
                        <select
                            id="ef-state"
                            className={inputClass + (errors.locationData?.state ? " border-red-500" : "")}
                            disabled={!country || (statesLoaded && states.length === 0)}
                            {...register("locationData.state", {validate: value => states.length === 0 || !!value})}
                            value={state}
                            onChange={e => {
                                setValue("locationData.state", e.target.value, {shouldValidate: true});
                                setValue("locationData.city", "");
                            }}
                        >
                            <option value="">{statesLoaded && states.length === 0 ? "No regions" : "Choose a region"}</option>
                            {state && !states.some(s => s.name === state) && <option value={state}>{state}</option>}
                            {states.map(s => <option key={s.isoCode} value={s.name}>{s.name}</option>)}
                        </select>
                    </div>
                    <div>
                        <label className={labelClass} htmlFor="ef-city">City</label>
                        {cityAsText ? (
                            <input
                                id="ef-city"
                                className={inputClass + (errors.locationData?.city ? " border-red-500" : "")}
                                maxLength={100}
                                placeholder="City or town"
                                {...register("locationData.city", {required: true})}
                            />
                        ) : (
                            <select
                                id="ef-city"
                                className={inputClass + (errors.locationData?.city ? " border-red-500" : "")}
                                disabled={!citiesLoaded}
                                {...register("locationData.city", {required: true})}
                                value={city}
                                onChange={e => setValue("locationData.city", e.target.value, {shouldValidate: true})}
                            >
                                <option value="">Choose a city</option>
                                {city && !cities.some(c => c.name === city) && <option value={city}>{city}</option>}
                                {cities.map(c => <option key={c.name} value={c.name}>{c.name}</option>)}
                            </select>
                        )}
                    </div>
                </div>
                {(errors.locationData?.country || errors.locationData?.state || errors.locationData?.city) && (
                    <p className="text-xs text-red-400">Please choose country, region and city.</p>
                )}

                <div className="flex gap-3">
                    <div className="min-w-0 flex-1">
                        <label className={labelClass} htmlFor="ef-street">Street or place</label>
                        <input
                            id="ef-street"
                            className={inputClass + (errors.locationData?.street ? " border-red-500" : "")}
                            maxLength={150}
                            placeholder="e.g. Gleimstraße or Mauerpark"
                            autoComplete="off"
                            {...register("locationData.street", {required: "Please say where the event takes place."})}
                        />
                    </div>
                    <div className="w-24 shrink-0">
                        <label className={labelClass} htmlFor="ef-street-number">No.</label>
                        <input
                            id="ef-street-number"
                            className={inputClass}
                            maxLength={20}
                            placeholder="55"
                            autoComplete="off"
                            {...register("locationData.streetNumber")}
                        />
                    </div>
                </div>
                {errors.locationData?.street && <p className="text-xs text-red-400">{errors.locationData.street.message}</p>}

                <div>
                    <label className={labelClass} htmlFor="ef-specifics">How to find it <span className="text-neutral-600">(optional)</span></label>
                    <input
                        id="ef-specifics"
                        className={inputClass}
                        maxLength={300}
                        placeholder="e.g. 2nd floor, back yard, at the amphitheatre"
                        {...register("locationData.specifics")}
                    />
                </div>
            </Section>

            <Section title="When">
                {isRoda && (
                    <Toggle
                        name="series"
                        value={isSeries}
                        onChange={changeSeries}
                        options={[
                            {value: false, label: "Single event"},
                            {value: true, label: "Series"},
                        ]}
                    />
                )}

                <div className="grid grid-cols-2 gap-4 max-md:grid-cols-1">
                    <div>
                        <CalendarPicker mode={calendarMode} dates={dates} endDate={endDate} maxDates={MAX_DATES} onChange={changeDates}/>
                        {dateError && <p className="mt-1 text-xs text-red-400">{dateError}</p>}
                    </div>

                    <div className="flex flex-col gap-3">
                        <p className="text-xs text-neutral-400">
                            {calendarMode === "single" && "Tap the day of the roda."}
                            {calendarMode === "range" && "Tap the first day, then the last day. For a one-day workshop tap one day only."}
                            {calendarMode === "multi" && "Tap every day the event takes place. Tap a weekday name (e.g. Mon) to mark that weekday for the whole month."}
                        </p>

                        <div>
                            <label className={labelClass} htmlFor="ef-time">
                                Starts at
                                {isSeries && " (same time for every day)"}
                                {!isRoda && endDate && " (on the first day)"}
                            </label>
                            <input
                                id="ef-time"
                                type="time"
                                className={inputClass + " max-w-40" + (errors.startTime ? " border-red-500" : "")}
                                {...register("startTime", {required: "Please set the start time."})}
                            />
                            {errors.startTime && <p className="mt-1 text-xs text-red-400">{errors.startTime.message}</p>}
                        </div>

                        <div className="rounded-lg border border-neutral-800 bg-neutral-800/40 p-3" data-summary="dates">
                            {dates.length === 0 && <p className="text-sm text-neutral-500">No day chosen yet.</p>}

                            {!isSeries && dates.length > 0 && (
                                <p className="text-sm text-white">
                                    {formatDayRange(dates[0], endDate)}
                                    {!isRoda && <span className="text-neutral-400"> · {dayCount === 1 ? "1 day" : dayCount + " days"}</span>}
                                </p>
                            )}

                            {isSeries && dates.length > 0 && (
                                <>
                                    <div className="mb-2 flex items-center justify-between">
                                        <p className="text-xs text-neutral-400">{dates.length} of {MAX_DATES} days marked</p>
                                        <button type="button" onClick={() => changeDates([], "")} className="cursor-pointer text-xs text-amber-400 hover:underline">
                                            Clear all
                                        </button>
                                    </div>
                                    <ul className="flex max-h-44 flex-wrap gap-1.5 overflow-y-auto no-scrollbar">
                                        {dates.map(day => (
                                            <li key={day}>
                                                <button
                                                    type="button"
                                                    title="Remove this day"
                                                    onClick={() => changeDates(dates.filter(d => d !== day), "")}
                                                    className="cursor-pointer rounded-full border border-neutral-600 bg-neutral-800 px-2.5 py-1 text-xs text-neutral-100 hover:border-red-400 hover:text-red-300"
                                                >
                                                    {formatDayShort(day)} <span aria-hidden="true">×</span>
                                                </button>
                                            </li>
                                        ))}
                                    </ul>
                                </>
                            )}
                        </div>

                        <p className="text-xs text-neutral-500">
                            {isSeries
                                ? "Days that are over disappear on their own. One day after the last one the event is removed."
                                : "One day after it is over, the event is removed automatically."}
                        </p>
                    </div>
                </div>
            </Section>

            {submitError && (
                <p role="alert" className="rounded-lg border border-red-500/50 bg-red-950/40 px-3 py-2 text-sm text-red-200">{submitError}</p>
            )}

            <button
                type="submit"
                disabled={isSubmitting || pictureBusy}
                className="cursor-pointer rounded-xl bg-amber-500 px-4 py-3 text-sm font-semibold text-black transition-colors hover:bg-amber-400 disabled:cursor-wait disabled:opacity-60"
            >
                {isSubmitting ? "Saving ..." : submitText}
            </button>
        </form>
    );
}
