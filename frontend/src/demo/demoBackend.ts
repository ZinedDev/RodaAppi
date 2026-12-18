// Vorschau-Modus (npm run build:demo): Das Frontend läuft ohne Server.
// Alle Anfragen an /api beantwortet dieser nachgebaute Mini-Server im Browser mit Beispiel-Daten.
// Nichts wird gespeichert; nach dem Neuladen ist alles wieder im Ausgangszustand.
// Im normalen Build (npm run build) ist diese Datei nicht enthalten.
import axios, {AxiosError, type AxiosResponse, type InternalAxiosRequestConfig} from "axios";
import type {AppNotification, CapoEvent, CapoEventFilterDto, EventRegDto} from "../types/CapoEvent.ts";
import {addDays, toDay} from "../utility/Helpers.ts";

// wie im Backend: ein Event mit Terminliste; "dates" enthält hier alle Termine, auch schon vergangene
// wie im Backend gespeichert: mit Ersteller; nach außen geht nur ownedByMe
type DemoEvent = Omit<CapoEvent, "nextDate" | "over" | "ownedByMe" | "creatorName" | "hidden"> & { creatorId: string; creatorName: string };
type GeoCountry = { isoCode: string; states: { name: string; isoCode: string; cities: string[] }[] };

const DEMO_USER: {id: string, username: string | null} = {id: "demo-user", username: "Demo"};
const HOUR = 60 * 60 * 1000;
// wie EventSchedule im Backend
const RODA_HOURS_UNTIL_OVER = 6;
const HOURS_UNTIL_REMOVAL = 24;

let loggedIn = false;
let events: DemoEvent[] = [];
let bookmarks: string[] = [];
let notifications: AppNotification[] = [];
let nextId = 1;
let geoPromise: Promise<{ countries: { name: string; isoCode: string }[]; byCode: Map<string, GeoCountry> }> | null = null;

function newId(): string {
    return "demo-" + nextId++;
}

function inDays(days: number): string {
    return addDays(toDay(new Date()), days);
}

function localDateTime(date: Date): string {
    const pad = (n: number) => String(n).padStart(2, "0");
    return `${toDay(date)}T${pad(date.getHours())}:${pad(date.getMinutes())}:00`;
}

// einfaches Farbverlauf-Bild, weil die Vorschau keine Bilder von fremden Adressen laden darf
function picture(from: string, to: string): string {
    const svg = `<svg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 400 300' preserveAspectRatio='none'>`
        + `<defs><linearGradient id='g' x1='0' y1='0' x2='1' y2='1'><stop offset='0' stop-color='${from}'/><stop offset='1' stop-color='${to}'/></linearGradient></defs>`
        + `<rect width='400' height='300' fill='url(#g)'/><circle cx='310' cy='80' r='120' fill='#fff' fill-opacity='.12'/><circle cx='70' cy='260' r='150' fill='#000' fill-opacity='.10'/></svg>`;
    return "data:image/svg+xml," + encodeURIComponent(svg);
}

// --- Regeln für "vorbei" und "wird gelöscht", wie EventSchedule im Backend ---

function overAt(event: DemoEvent, day: string): number {
    if (event.eventType === "RODA" && event.startTime) {
        return new Date(`${day}T${event.startTime.slice(0, 5)}:00`).getTime() + RODA_HOURS_UNTIL_OVER * HOUR;
    }
    const lastDay = event.endDate && event.endDate > day ? event.endDate : day;
    return new Date(`${addDays(lastDay, 1)}T00:00:00`).getTime();
}

function remainingDates(event: DemoEvent, now: number): string[] {
    return event.dates.filter(day => overAt(event, day) + HOURS_UNTIL_REMOVAL * HOUR > now);
}

function toDto(event: DemoEvent): CapoEvent {
    const now = Date.now();
    const last = event.dates[event.dates.length - 1];
    return {
        id: event.id, eventTitle: event.eventTitle, eventDescription: event.eventDescription, thumbnail: event.thumbnail,
        locationData: event.locationData, eventType: event.eventType, startTime: event.startTime, endDate: event.endDate,
        createdAt: event.createdAt,
        ownedByMe: event.creatorId === DEMO_USER.id,
        hidden: false,
        creatorName: event.creatorId === DEMO_USER.id ? DEMO_USER.username : event.creatorName,
        dates: remainingDates(event, now),
        nextDate: event.dates.find(day => overAt(event, day) > now) ?? last,
        over: overAt(event, last) <= now,
    };
}

// abgelaufene Events verschwinden ohne Hinweis, auch aus den Favoriten (im Backend macht das EventExpiryService)
function cleanUp() {
    const now = Date.now();
    const gone = new Set(events.filter(e => remainingDates(e, now).length === 0).map(e => e.id));
    if (gone.size === 0) return;
    events = events.filter(e => !gone.has(e.id));
    bookmarks = bookmarks.filter(id => !gone.has(id));
}

function seed() {
    const make = (
        creatorId: string, creatorName: string, eventTitle: string, eventDescription: string,
        eventType: "RODA" | "WORKSHOP", country: string, state: string, city: string, street: string, streetNumber: string,
        dates: string[], startTime: string | null, endDate: string | null, thumbnail = "", specifics = "",
    ): DemoEvent => ({
        id: newId(), creatorId, creatorName, eventTitle, eventDescription, thumbnail, eventType,
        locationData: {country, state, city, street, streetNumber, specifics},
        dates, startTime, endDate,
        createdAt: localDateTime(new Date(Date.now() - nextId * HOUR)),
    });
    const weekly = (first: number, count: number) => Array.from({length: count}, (_, i) => inDays(first + i * 7));

    events = [
        make("u-1", "Mestre Curió", "Batizado e Troca de Cordas", "Drei Tage Workshops, Rodas und Batizado mit Gästen aus Brasilien und Europa.",
            "WORKSHOP", "Germany", "Hamburg", "Hamburg", "Sternstraße", "2", [inDays(9)], "10:00:00", inDays(11), picture("#e11d48", "#f59e0b")),
        // eine Serie: EIN Event mit sechs Terminen
        make(DEMO_USER.id, DEMO_USER.username ?? "", "Roda im Mauerpark", "Offene Roda, jede Woche. Alle Gruppen und Stile willkommen.",
            "RODA", "Germany", "Berlin", "Berlin", "Gleimstraße", "55", weekly(2, 6), "18:00:00", null, "", "am Amphitheater"),
        make("u-2", "Ana", "Roda de Rua am Rhein", "Straßenroda bei gutem Wetter. Instrumente mitbringen!",
            "RODA", "Germany", "North Rhine-Westphalia", "Köln", "Rheinauhafen", "1", [inDays(3)], "16:00:00", null),
        make("u-9", "Mestra Lia", "Workshop: Musik und Bateria", "Berimbau, Atabaque, Pandeiro. Für alle Stufen, Instrumente sind vorhanden.",
            "WORKSHOP", "Germany", "Berlin", "Berlin", "Oranienstraße", "25", [inDays(12)], "14:00:00", null, picture("#0ea5e9", "#22c55e")),
        make("u-3", "Contramestre Lua", "Roda aberta de Lisboa", "Roda aberta, todos os grupos são bem-vindos.",
            "RODA", "Portugal", "Lisbon", "Lisbon", "Rua da Madalena", "80", weekly(5, 4), "19:00:00", null, picture("#7c3aed", "#ec4899")),
        make("u-4", "Mestra Janja", "Oficina de Angola", "Fundamentos, cantigas e roda de encerramento.",
            "WORKSHOP", "Brazil", "Bahia", "Salvador", "Largo do Pelourinho", "12", [inDays(20)], "09:00:00", inDays(21), picture("#f97316", "#facc15")),
        make("u-5", "Pedro", "Roda du dimanche", "Roda ouverte au parc, apportez vos instruments.",
            "RODA", "France", "Paris", "Paris", "Parc de la Villette", "211", [inDays(6)], "15:00:00", null),
        make("u-6", "Instrutora Sol", "Movimentação für Einsteiger", "Ginga, Esquivas und erste Sequenzen. Ohne Vorkenntnisse.",
            "WORKSHOP", "Austria", "Vienna", "Vienna", "Mariahilfer Straße", "101", [inDays(15)], "11:00:00", null),
        make("u-7", "Marta", "Roda en la playa", "Roda abierta en la Barceloneta, al atardecer.",
            "RODA", "Spain", "Barcelona", "Barcelona", "Passeig Marítim", "32", [inDays(27)], "18:00:00", null, picture("#06b6d4", "#3b82f6")),
        // gestern zu Ende gegangen: bleibt noch einen Tag ausgegraut sichtbar
        make("u-8", "Professor Vento", "Workshop: Floreios", "Akrobatik für die Roda. Dieser Workshop ist schon vorbei.",
            "WORKSHOP", "Germany", "Bavaria", "Munich", "Leopoldstraße", "7", [inDays(-1)], "10:00:00", null, picture("#64748b", "#94a3b8")),
    ];

    bookmarks = [events[0].id, events[4].id];

    // zwei Beispiel-Hinweise, damit die Glocke oben etwas zeigt
    notifications = [
        {id: newId(), type: "EVENT_CHANGED", eventId: events[0].id, eventTitle: events[0].eventTitle,
            createdAt: localDateTime(new Date(Date.now() - 2 * HOUR)), read: false},
        {id: newId(), type: "EVENT_DELETED", eventId: "demo-gone", eventTitle: "Roda na Praça",
            createdAt: localDateTime(new Date(Date.now() - 26 * HOUR)), read: false},
    ];
}

function loadGeo() {
    if (!geoPromise) {
        // eigene Datei neben der Seite; enthält alle Länder mit Regionen und Städten
        geoPromise = fetch("./geodata.json").then(r => r.json()).then((list: (GeoCountry & { name: string })[]) => ({
            countries: list.map(c => ({name: c.name, isoCode: c.isoCode})),
            byCode: new Map(list.map(c => [c.isoCode, c])),
        }));
    }
    return geoPromise;
}

// bildet die Regeln der Suche im Backend nach (CapoEventFilterService)
function search(dto: CapoEventFilterDto): CapoEvent[] {
    if ((dto.isDashboardContent || dto.bookmarkedOnly) && !loggedIn) {
        return [];
    }
    const today = inDays(0);
    let from = dto.startsAfter ? dto.startsAfter.slice(0, 10) : null;
    let to = dto.startsBefore ? dto.startsBefore.slice(0, 10) : null;
    if (dto.upcomingDays && dto.upcomingDays > 0) {
        // ab gestern, damit gerade vergangene Events (ausgegraut) noch zu finden sind
        const windowStart = addDays(today, -1);
        const windowEnd = addDays(today, dto.upcomingDays);
        if (!from || windowStart > from) from = windowStart;
        if (!to || windowEnd < to) to = windowEnd;
    }

    const result = events
        .filter(e =>
            (!dto.isDashboardContent || e.creatorId === DEMO_USER.id)
            && (!dto.bookmarkedOnly || bookmarks.includes(e.id))
            && (!dto.country || e.locationData.country === dto.country)
            && (!dto.state || e.locationData.state === dto.state)
            && (!dto.city || e.locationData.city === dto.city)
            && (!dto.eventType || e.eventType === dto.eventType))
        .map(toDto)
        .filter(e => e.dates.some(day => {
            const lastDay = e.endDate && e.endDate > day ? e.endDate : day;
            return (!to || day <= to) && (!from || lastDay >= from);
        }));

    if (dto.recentOnly) {
        result.sort((a, b) => (b.createdAt ?? "").localeCompare(a.createdAt ?? ""));
    } else {
        // schon beendete (ausgegraute) Events ans Ende, sonst nach dem nächsten Termin
        result.sort((a, b) => Number(a.over) - Number(b.over)
            || (a.nextDate ?? "").localeCompare(b.nextDate ?? "") || (a.startTime ?? "").localeCompare(b.startTime ?? ""));
    }
    const limit = dto.limit === 10 || dto.limit === 30 ? dto.limit : 20;
    return result.slice(0, limit);
}

// die wichtigsten Prüfungen des Backends (CapoEventService.validateSchedule)
function checked(dto: EventRegDto, alreadyPlanned: string[]): Pick<DemoEvent, "dates" | "startTime" | "endDate"> {
    const dates = [...new Set(dto.dates ?? [])].sort((a, b) => a.localeCompare(b));
    const today = inDays(0);
    const isWorkshop = dto.eventType === "WORKSHOP";
    const invalid = dates.length === 0 || dates.length > 60
        || dates.some(day => day < today && !alreadyPlanned.includes(day))
        || !dto.startTime
        // ein Workshop ist immer ein Einzel-Event, kann aber über mehrere Tage gehen
        || (isWorkshop && dates.length > 1)
        || (isWorkshop && dto.endDate != null && (dto.endDate < dates[0] || dto.endDate > addDays(dates[0], 31)))
        || !dto.eventTitle?.trim() || !dto.locationData?.country || !dto.locationData?.city
        // in der Vorschau ist ein hochgeladenes Bild eine data:-Adresse, im echten Backend /api/images/...
        || (!!dto.thumbnail && !dto.thumbnail.startsWith("data:image/"));
    if (invalid) throw new HttpError(400);
    return {
        dates,
        startTime: (dto.startTime ?? "").slice(0, 5) + ":00",
        endDate: isWorkshop && dto.endDate && dto.endDate > dates[0] ? dto.endDate : null,
    };
}

// höchstens 2 laufende Rodas und 1 laufender Workshop pro Nutzer
const MAX_ACTIVE = {RODA: 2, WORKSHOP: 1, NONE: 0};

function countActive(type: string, ignoredId?: string): number {
    const now = Date.now();
    return events.filter(e => e.creatorId === DEMO_USER.id && e.eventType === type && e.id !== ignoredId
        && overAt(e, e.dates[e.dates.length - 1]) > now).length;
}

function checkLimit(type: EventRegDto["eventType"], ignoredId?: string) {
    if (countActive(type, ignoredId) >= MAX_ACTIVE[type]) throw new HttpError(409);
}

function readAsDataUrl(blob: Blob): Promise<string> {
    return new Promise((resolve, reject) => {
        const reader = new FileReader();
        reader.onload = () => resolve(String(reader.result));
        reader.onerror = () => reject(new HttpError(415));
        reader.readAsDataURL(blob);
    });
}

function create(dto: EventRegDto): DemoEvent {
    const schedule = checked(dto, []);
    checkLimit(dto.eventType);
    const created: DemoEvent = {
        id: newId(), creatorId: DEMO_USER.id, creatorName: DEMO_USER.username ?? "",
        eventTitle: dto.eventTitle, eventDescription: dto.eventDescription ?? "", thumbnail: dto.thumbnail ?? "",
        eventType: dto.eventType, locationData: dto.locationData,
        ...schedule,
        createdAt: localDateTime(new Date()),
    };
    events.push(created);
    return created;
}

function update(target: DemoEvent, dto: EventRegDto): DemoEvent {
    const schedule = checked(dto, target.dates);
    // wie im Backend: das Limit gilt bei jeder Änderung, nicht nur beim Typ-Wechsel
    checkLimit(dto.eventType, target.id);
    target.eventTitle = dto.eventTitle;
    target.eventDescription = dto.eventDescription ?? "";
    target.thumbnail = dto.thumbnail ?? "";
    target.locationData = dto.locationData;
    target.eventType = dto.eventType;
    target.dates = schedule.dates;
    target.startTime = schedule.startTime;
    target.endDate = schedule.endDate;
    return target;
}

class HttpError extends Error {
    readonly status: number;

    constructor(status: number) {
        super("Request failed with status code " + status);
        this.status = status;
    }
}

function requireLogin() {
    if (!loggedIn) throw new HttpError(401);
}

function ownEvent(id: string): DemoEvent {
    requireLogin();
    const found = events.find(e => e.id === id && e.creatorId === DEMO_USER.id);
    if (!found) throw new HttpError(404);
    return found;
}

async function route(method: string, path: string, params: Record<string, string>, body: unknown): Promise<[number, unknown]> {
    const parts = path.split("/").filter(Boolean).slice(1); // ohne "api"
    const [area, a, b] = parts;

    if (area === "demo" && a === "login") {
        loggedIn = true;
        return [204, null];
    }
    if (area === "health") return [200, {status: "ok"}];
    if (area === "auth") {
        if (a === "providers") return [200, [{id: "google", name: "Google"}]];
        if (a === "logout") {
            loggedIn = false;
            return [204, null];
        }
        if (!loggedIn) throw new HttpError(400);
        if (a === "username" && method === "put") {
            // die Vorschau prüft nur die Länge; die echten Regeln stehen im Backend (UsernameRules.java)
            const wanted = String((body as {username?: string} | null)?.username ?? "").trim();
            if (wanted.length < 3) throw new HttpError(400);
            DEMO_USER.username = wanted;
        }
        return [200, {...DEMO_USER, usernameChangeAllowedFrom: null}];
    }
    if (area === "geodata") {
        const geo = await loadGeo();
        if (a === "countries") return [200, geo.countries];
        const country = geo.byCode.get(params.countryCode ?? "");
        if (a === "states") return [200, (country?.states ?? []).map(s => ({name: s.name, isoCode: s.isoCode}))];
        if (a === "cities") {
            const state = country?.states.find(s => s.isoCode === params.stateCode);
            return [200, (state?.cities ?? []).map(name => ({name}))];
        }
    }
    if (area === "bookmarks") {
        requireLogin();
        if (method === "get") return [200, bookmarks];
        if (!events.some(e => e.id === a)) throw new HttpError(404);
        bookmarks = bookmarks.filter(id => id !== a);
        if (method === "put") bookmarks.push(a);
        return [200, bookmarks];
    }
    if (area === "notifications") {
        requireLogin();
        // im echten Backend bekommt man Hinweise, wenn jemand anderes ein gemerktes Event ändert oder absagt
        if (method === "get") return [200, notifications];
        if (method === "put" && a === "read") {
            notifications = notifications.map(n => ({...n, read: true}));
            return [204, null];
        }
        if (method === "delete") {
            notifications = [];
            return [204, null];
        }
    }
    if (area === "images" && method === "post") {
        requireLogin();
        // die Vorschau speichert nichts: das verkleinerte Bild bleibt als data:-Adresse im Browser
        const picture = body instanceof FormData ? body.get("image") : null;
        if (!(picture instanceof Blob)) throw new HttpError(400);
        return [201, {url: await readAsDataUrl(picture)}];
    }
    if (area === "capoevent") {
        cleanUp();
        if (method === "get" && a === "limits") {
            requireLogin();
            return [200, {rodas: countActive("RODA"), maxRodas: MAX_ACTIVE.RODA, workshops: countActive("WORKSHOP"), maxWorkshops: MAX_ACTIVE.WORKSHOP}];
        }
        if (method === "post" && b === "report") {
            // die Vorschau nimmt die Meldung nur entgegen; im echten Backend wird ein Event nach 3 Meldungen ausgeblendet
            requireLogin();
            if (!events.some(e => e.id === a && e.creatorId !== DEMO_USER.id)) throw new HttpError(404);
            return [204, null];
        }
        if (a === "filters" && b === "search") return [200, search((body ?? {}) as CapoEventFilterDto)];
        if (method === "get" && !a) return [200, events.map(toDto)];
        if (method === "get") {
            const found = events.find(e => e.id === a);
            if (!found) throw new HttpError(404);
            return [200, toDto(found)];
        }
        if (method === "post") {
            requireLogin();
            return [201, toDto(create(body as EventRegDto))];
        }
        if (method === "put") return [200, toDto(update(ownEvent(a), body as EventRegDto))];
        if (method === "delete") {
            const gone = ownEvent(a).id;
            events = events.filter(e => e.id !== gone);
            bookmarks = bookmarks.filter(id => id !== gone);
            return [204, null];
        }
    }
    throw new HttpError(404);
}

export function installDemoBackend() {
    seed();
    axios.defaults.adapter = async (config: InternalAxiosRequestConfig): Promise<AxiosResponse> => {
        const path = new URL(config.url ?? "", "http://demo.invalid/").pathname;
        const body = typeof config.data === "string" && config.data ? JSON.parse(config.data) : config.data;
        const respond = (status: number, data: unknown): AxiosResponse =>
            ({data, status, statusText: String(status), headers: {}, config});
        try {
            const [status, data] = await route((config.method ?? "get").toLowerCase(), path, config.params ?? {}, body);
            return respond(status, data);
        } catch (error) {
            const status = error instanceof HttpError ? error.status : 500;
            throw new AxiosError("Request failed with status code " + status, AxiosError.ERR_BAD_REQUEST, config, null, respond(status, null));
        }
    };
}
