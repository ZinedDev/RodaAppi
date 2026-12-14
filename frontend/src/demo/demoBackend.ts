// Vorschau-Modus (npm run build:demo): Das Frontend läuft ohne Server.
// Alle Anfragen an /api beantwortet dieser nachgebaute Mini-Server im Browser mit Beispiel-Daten.
// Nichts wird gespeichert; nach dem Neuladen ist alles wieder im Ausgangszustand.
// Im normalen Build (npm run build) ist diese Datei nicht enthalten.
import axios, {AxiosError, type AxiosResponse, type InternalAxiosRequestConfig} from "axios";
import type {CapoEventFilterDto, CapoEventType, EditScope, EventRegDto} from "../types/CapoEvent.ts";

type DemoEvent = NonNullable<CapoEventType>;
type GeoCountry = { isoCode: string; states: { name: string; isoCode: string; cities: string[] }[] };

const DEMO_USER = {id: "demo-user", username: "Demo"};
const DAY = 24 * 60 * 60 * 1000;

let loggedIn = false;
let events: DemoEvent[] = [];
let bookmarks: string[] = [];
let nextId = 1;
let geoPromise: Promise<{ countries: { name: string; isoCode: string }[]; byCode: Map<string, GeoCountry> }> | null = null;

function newId(): string {
    return "demo-" + nextId++;
}

// lokale Zeit im Format des Servers, z. B. 2026-12-21T18:00:00
function iso(date: Date): string {
    const pad = (n: number) => String(n).padStart(2, "0");
    return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}T${pad(date.getHours())}:${pad(date.getMinutes())}:00`;
}

function inDays(days: number, hour: number, minute = 0): Date {
    const d = new Date(Date.now() + days * DAY);
    d.setHours(hour, minute, 0, 0);
    return d;
}

// einfaches Farbverlauf-Bild, weil die Vorschau keine Bilder von fremden Adressen laden darf
function picture(from: string, to: string): string {
    const svg = `<svg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 400 300' preserveAspectRatio='none'>`
        + `<defs><linearGradient id='g' x1='0' y1='0' x2='1' y2='1'><stop offset='0' stop-color='${from}'/><stop offset='1' stop-color='${to}'/></linearGradient></defs>`
        + `<rect width='400' height='300' fill='url(#g)'/><circle cx='310' cy='80' r='120' fill='#fff' fill-opacity='.12'/><circle cx='70' cy='260' r='150' fill='#000' fill-opacity='.10'/></svg>`;
    return "data:image/svg+xml," + encodeURIComponent(svg);
}

function seed() {
    const make = (
        creatorId: string, creatorName: string, eventTitle: string, eventDescription: string,
        eventType: "RODA" | "WORKSHOP", country: string, state: string, city: string, street: string, streetNumber: string,
        start: Date, hours: number, thumbnail = "",
    ): DemoEvent => ({
        id: newId(), creatorId, creatorName, seriesId: "series-" + nextId, occurrenceIndex: 0,
        eventTitle, eventDescription, thumbnail, eventType, repRhythm: "ONCE",
        locationData: {country, state, city, street, streetNumber, specifics: ""},
        eventStart: iso(start), eventEnd: iso(new Date(start.getTime() + hours * 60 * 60 * 1000)),
    });

    events = [
        make("u-1", "Mestre Curió", "Batizado e Troca de Cordas", "Drei Tage Workshops, Rodas und Batizado mit Gästen aus Brasilien und Europa.",
            "WORKSHOP", "Germany", "Hamburg", "Hamburg", "Sternstraße", "2", inDays(9, 10), 8, picture("#e11d48", "#f59e0b")),
        make("u-2", "Ana", "Roda de Rua am Rhein", "Straßenroda bei gutem Wetter. Instrumente mitbringen!",
            "RODA", "Germany", "North Rhine-Westphalia", "Köln", "Rheinauhafen", "1", inDays(3, 16), 2),
        make(DEMO_USER.id, DEMO_USER.username, "Workshop: Musik und Bateria", "Berimbau, Atabaque, Pandeiro. Für alle Stufen, Instrumente sind vorhanden.",
            "WORKSHOP", "Germany", "Berlin", "Berlin", "Oranienstraße", "25", inDays(12, 14), 3, picture("#0ea5e9", "#22c55e")),
        make("u-3", "Contramestre Lua", "Roda aberta de Lisboa", "Roda aberta, todos os grupos são bem-vindos.",
            "RODA", "Portugal", "Lisbon", "Lisbon", "Rua da Madalena", "80", inDays(5, 19), 2, picture("#7c3aed", "#ec4899")),
        make("u-4", "Mestra Janja", "Oficina de Angola", "Fundamentos, cantigas e roda de encerramento.",
            "WORKSHOP", "Brazil", "Bahia", "Salvador", "Largo do Pelourinho", "12", inDays(20, 9), 6, picture("#f97316", "#facc15")),
        make("u-5", "Pedro", "Roda du dimanche", "Roda ouverte au parc, apportez vos instruments.",
            "RODA", "France", "Paris", "Paris", "Parc de la Villette", "211", inDays(6, 15), 2),
        make("u-6", "Instrutora Sol", "Movimentação für Einsteiger", "Ginga, Esquivas und erste Sequenzen. Ohne Vorkenntnisse.",
            "WORKSHOP", "Austria", "Vienna", "Vienna", "Mariahilfer Straße", "101", inDays(15, 11), 4),
        make("u-7", "Marta", "Roda en la playa", "Roda abierta en la Barceloneta, al atardecer.",
            "RODA", "Spain", "Barcelona", "Barcelona", "Passeig Marítim", "32", inDays(27, 18), 2, picture("#06b6d4", "#3b82f6")),
    ];

    // eine wöchentliche Serie vom Demo-Nutzer, damit sich "nur dieses / alle / davor / danach" ausprobieren lässt
    const seriesId = "series-mauerpark";
    for (let i = 0; i < 6; i++) {
        const start = inDays(2 + i * 7, 18);
        events.push({
            id: newId(), creatorId: DEMO_USER.id, creatorName: DEMO_USER.username, seriesId, occurrenceIndex: i,
            eventTitle: "Roda im Mauerpark", eventDescription: "Offene Roda, jede Woche. Alle Gruppen und Stile willkommen.",
            thumbnail: "", eventType: "RODA", repRhythm: "WEEKLY",
            locationData: {country: "Germany", state: "Berlin", city: "Berlin", street: "Gleimstraße", streetNumber: "55", specifics: "am Amphitheater"},
            eventStart: iso(start), eventEnd: iso(new Date(start.getTime() + 2 * 60 * 60 * 1000)),
        });
    }

    bookmarks = [events[0].id, events[3].id];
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

function startOfDay(d: Date): Date {
    const copy = new Date(d);
    copy.setHours(0, 0, 0, 0);
    return copy;
}

// bildet die Regeln der Suche im Backend nach (CapoEventFilterService)
function search(dto: CapoEventFilterDto): DemoEvent[] {
    if ((dto.isDashboardContent || dto.bookmarkedOnly) && !loggedIn) {
        return [];
    }
    let after = dto.startsAfter ? new Date(dto.startsAfter) : null;
    let before = dto.startsBefore ? new Date(dto.startsBefore) : null;
    if (dto.upcomingDays && dto.upcomingDays > 0) {
        const today = startOfDay(new Date());
        const until = new Date(today.getTime() + (dto.upcomingDays + 1) * DAY);
        if (!after || today > after) after = today;
        if (!before || until < before) before = until;
    }
    if (after) after = startOfDay(after);
    if (before) before.setHours(23, 59, 59, 0);

    const result = events.filter(e =>
        (!dto.isDashboardContent || e.creatorId === DEMO_USER.id)
        && (!dto.bookmarkedOnly || bookmarks.includes(e.id))
        && (!dto.country || e.locationData.country === dto.country)
        && (!dto.state || e.locationData.state === dto.state)
        && (!dto.city || e.locationData.city === dto.city)
        && (!dto.eventType || e.eventType === dto.eventType)
        && (!after || new Date(e.eventStart) >= after)
        && (!before || new Date(e.eventStart) <= before));

    result.sort((a, b) => a.eventStart.localeCompare(b.eventStart));
    const limit = dto.limit === 10 || dto.limit === 30 ? dto.limit : 20;
    return result.slice(0, limit);
}

function addInterval(date: Date, rhythm: string, steps: number): Date {
    const d = new Date(date);
    if (rhythm === "DAILY") d.setDate(d.getDate() + steps);
    else if (rhythm === "WEEKLY") d.setDate(d.getDate() + 7 * steps);
    else if (rhythm === "MONTHLY") d.setMonth(d.getMonth() + steps);
    else if (rhythm === "QUARTERLY") d.setMonth(d.getMonth() + 3 * steps);
    else if (rhythm === "YEARLY") d.setFullYear(d.getFullYear() + steps);
    return d;
}

function create(dto: EventRegDto): DemoEvent[] {
    const start = new Date(dto.eventStart);
    const end = dto.eventEnd ? new Date(dto.eventEnd) : new Date(start.getTime() + 2 * 60 * 60 * 1000);
    const duration = end.getTime() - start.getTime();
    const until = dto.repRhythm !== "ONCE" && dto.repUntil ? new Date(dto.repUntil) : start;
    until.setHours(23, 59, 59, 0);
    const seriesId = "series-" + newId();
    const created: DemoEvent[] = [];
    for (let i = 0; i < 100; i++) {
        const occurrence = addInterval(start, dto.repRhythm, i);
        if (i > 0 && (dto.repRhythm === "ONCE" || occurrence > until)) break;
        created.push({
            id: newId(), creatorId: DEMO_USER.id, creatorName: DEMO_USER.username, seriesId, occurrenceIndex: i,
            eventTitle: dto.eventTitle, eventDescription: dto.eventDescription ?? "", thumbnail: dto.thumbnail ?? "",
            eventType: dto.eventType, repRhythm: dto.repRhythm, locationData: dto.locationData,
            eventStart: iso(occurrence), eventEnd: iso(new Date(occurrence.getTime() + duration)),
        });
    }
    events.push(...created);
    return created;
}

// welche Termine einer Serie von "nur dieses / alle / davor / danach" betroffen sind
function inScope(target: DemoEvent, scope: EditScope): DemoEvent[] {
    return events.filter(e => {
        if (e.id === target.id) return true;
        if (e.seriesId !== target.seriesId || e.creatorId !== target.creatorId) return false;
        if (scope === "ALL_IN_SERIES") return true;
        if (scope === "BEFORE_THIS") return e.occurrenceIndex < target.occurrenceIndex;
        if (scope === "AFTER_THIS") return e.occurrenceIndex > target.occurrenceIndex;
        return false;
    });
}

function update(target: DemoEvent, dto: EventRegDto, scope: EditScope): DemoEvent {
    const dayShift = startOfDay(new Date(dto.eventStart)).getTime() - startOfDay(new Date(target.eventStart)).getTime();
    const newStart = new Date(dto.eventStart);
    const newEnd = dto.eventEnd ? new Date(dto.eventEnd) : new Date(newStart.getTime() + 2 * 60 * 60 * 1000);
    const duration = newEnd.getTime() - newStart.getTime();
    for (const e of inScope(target, scope)) {
        const start = new Date(new Date(e.eventStart).getTime() + dayShift);
        start.setHours(newStart.getHours(), newStart.getMinutes(), 0, 0);
        e.eventTitle = dto.eventTitle;
        e.eventDescription = dto.eventDescription ?? "";
        e.thumbnail = dto.thumbnail ?? "";
        e.locationData = dto.locationData;
        e.eventStart = iso(start);
        e.eventEnd = iso(new Date(start.getTime() + duration));
    }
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
    const [area, a, b, c] = parts;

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
        return [200, DEMO_USER];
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
    if (area === "capoevent") {
        if (a === "filters" && b === "search") return [200, search((body ?? {}) as CapoEventFilterDto)];
        if (method === "get" && !a) return [200, events];
        if (method === "get" && c !== undefined) {
            const index = Number(c);
            return [200, {
                isPartOfSeries: events.some(e => e.seriesId === b && e.id !== a),
                hasBefore: events.some(e => e.seriesId === b && e.occurrenceIndex < index),
                hasAfter: events.some(e => e.seriesId === b && e.occurrenceIndex > index),
            }];
        }
        if (method === "get") {
            const found = events.find(e => e.id === a);
            if (!found) throw new HttpError(404);
            return [200, found];
        }
        if (method === "post") {
            requireLogin();
            return [201, create(body as EventRegDto)];
        }
        const scope = (params.editScope ?? "ONLY_THIS") as EditScope;
        if (method === "put") return [200, update(ownEvent(a), body as EventRegDto, scope)];
        if (method === "delete") {
            const gone = new Set(inScope(ownEvent(a), scope).map(e => e.id));
            events = events.filter(e => !gone.has(e.id));
            bookmarks = bookmarks.filter(id => !gone.has(id));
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
