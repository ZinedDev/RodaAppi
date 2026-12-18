import axios from "axios";
import {useEffect, useState} from "react";
import type {CapoEvent, CapoEventType, EventFormValue, EventLimits, EventRegDto} from "../../types/CapoEvent.ts";
import EventForm from "../EventForm.tsx";
import FrameModal from "./FrameModal.tsx";
import {useAuth} from "../../context/AuthContext.ts";
import {AnimatePresence} from "framer-motion";
import type {CountryData} from "../../types/GeoData.ts";
import {useNavigate} from "react-router-dom";
import {useEvents} from "../../context/EventContext.ts";
import {formatTime} from "../../utility/Helpers.ts";
import {fetchEventLimits} from "../../utility/AxiosUtilities.ts";

type EventModalProps = {
    bOpen: boolean;
    event?: CapoEventType | null;
    setCapoEvent?: (capoEvent: CapoEventType) => void;
    onClose: () => void;
    countries: CountryData[];
};

// what the user reads when the server says no
const FIELD_NAMES: Record<string, string> = {
    eventTitle: "title",
    eventDescription: "description",
    street: "street",
    streetNumber: "street number",
    specifics: "location specifics",
};

const RULE_MESSAGES: Record<string, string> = {
    WORDS: "contains words that are not allowed on RodaAppi (insults, swear words or advertising)",
    LINKS: "contains too many links (the description may have 2, the address none)",
    CONTACT_IN_TITLE: "must not contain links, e-mail addresses or phone numbers. Please put them in the description",
    SHOUTING: "is written almost only in capital letters",
    REPEATED_CHARACTERS: "repeats the same character too often",
};

function errorMessage(error: unknown): string {
    const status = axios.isAxiosError(error) ? error.response?.status : undefined;
    if (status === 422) {
        const data = axios.isAxiosError(error) ? error.response?.data as { field?: string, rule?: string } | undefined : undefined;
        const field = FIELD_NAMES[data?.field ?? ""] ?? "text";
        const rule = RULE_MESSAGES[data?.rule ?? ""] ?? "is not allowed";
        return `The ${field} ${rule}.`;
    }
    if (status === 403) return "Please choose your name first (account menu at the top right).";
    if (status === 400) return "The server did not accept this event. Please check the days, the time and the picture.";
    if (status === 401) return "You are not logged in any more. Please log in again.";
    if (status === 404) return "This event does not exist any more.";
    if (status === 409) return "You already have the maximum of running events of this kind (2 rodas, 1 workshop). Delete one or wait until it is over.";
    return "Could not save the event. Please try again.";
}

function toRegDto(value: EventFormValue): EventRegDto {
    const isRoda = value.eventType === "RODA";
    const dates = [...new Set(value.dates)].sort((a, b) => a.localeCompare(b));
    const isSeries = isRoda && value.isSeries;
    const hasEnd = !isRoda && value.endDate !== "" && value.endDate > dates[0];
    return {
        eventTitle: value.eventTitle.trim(),
        eventDescription: value.eventDescription,
        thumbnail: value.thumbnail.trim(),
        locationData: value.locationData,
        eventType: value.eventType,
        dates: isSeries ? dates : dates.slice(0, 1),
        startTime: value.startTime,
        endDate: hasEnd ? value.endDate : null,
    };
}

export default function EventModal({bOpen, event, setCapoEvent, onClose, countries}: Readonly<EventModalProps>) {
    const { user } = useAuth();
    const { refreshEvents } = useEvents();
    const nav = useNavigate();

    const isEditMode = !!event;
    const userId = user?.id ?? null;

    // how many rodas and workshops the user already has online; "failed" lets the form open anyway (the server checks again)
    const [limits, setLimits] = useState<EventLimits | "failed" | null>(null);

    useEffect(() => {
        if (!bOpen || !userId) return;
        let active = true;
        fetchEventLimits()
            .then(result => {
                if (active) setLimits(result);
            })
            .catch(() => {
                if (active) setLimits("failed");
            });
        return () => {
            active = false;
        };
    }, [bOpen, userId]);

    const known = limits !== null && limits !== "failed" ? limits : null;
    // the kind an event already has stays possible when editing it
    const canPublish = {
        RODA: event?.eventType === "RODA" || !known || known.rodas < known.maxRodas,
        WORKSHOP: event?.eventType === "WORKSHOP" || !known || known.workshops < known.maxWorkshops,
    };

    async function submit(value: EventFormValue) {
        if (!user?.id) {
            throw new Error("You are not logged in any more. Please log in again.");
        }
        const dto = toRegDto(value);

        try {
            if (event) {
                const response = await axios.put<CapoEvent>(`/api/capoevent/${event.id}`, dto);
                await refreshEvents();
                onClose();
                setCapoEvent?.(response.data);
            } else {
                await axios.post<CapoEvent>("/api/capoevent", dto);
                await refreshEvents();
                onClose();
                nav("/loggedin");
            }
        } catch (error) {
            console.error("Could not save event: ", error);
            throw new Error(errorMessage(error), {cause: error});
        }
    }

    const initialValue: EventFormValue = event ? {
        eventTitle: event.eventTitle ?? "",
        eventDescription: event.eventDescription ?? "",
        thumbnail: event.thumbnail ?? "",
        locationData: {
            country: event.locationData?.country ?? "",
            state: event.locationData?.state ?? "",
            city: event.locationData?.city ?? "",
            street: event.locationData?.street ?? "",
            streetNumber: event.locationData?.streetNumber ?? "",
            specifics: event.locationData?.specifics ?? "",
        },
        eventType: event.eventType === "WORKSHOP" ? "WORKSHOP" : "RODA",
        isSeries: event.eventType !== "WORKSHOP" && event.dates.length > 1,
        dates: event.dates,
        startTime: formatTime(event.startTime) || "10:00",
        endDate: event.endDate ?? "",
    } : {
        eventTitle: "",
        eventDescription: "",
        thumbnail: "",
        locationData: {country: "", state: "", city: "", street: "", streetNumber: "", specifics: ""},
        eventType: canPublish.RODA ? "RODA" : "WORKSHOP",
        isSeries: false,
        dates: [],
        startTime: "19:00",
        endDate: "",
    };

    return (
        <AnimatePresence>
            {user && bOpen && (
                <FrameModal title={isEditMode ? "Edit event" : "New event"} open={bOpen} onClose={onClose}>
                    {limits === null && <p className="py-6 text-center text-sm text-neutral-400">Loading ...</p>}
                    {limits !== null && !canPublish.RODA && !canPublish.WORKSHOP && (
                        <p className="py-6 text-center text-sm text-neutral-200" data-limit-reached>
                            You already have 2 rodas and 1 workshop online. That is the maximum.
                            You can publish a new event when one of them is over or deleted.
                        </p>
                    )}
                    {limits !== null && (canPublish.RODA || canPublish.WORKSHOP) && (
                        <EventForm
                            submitText={isEditMode ? "Save changes" : "Publish event"}
                            initialValue={initialValue}
                            submit={submit}
                            countries={countries}
                            canPublish={canPublish}
                        />
                    )}
                    {isEditMode && (
                        <p className="mt-3 text-center text-xs text-neutral-500">
                            People who bookmarked this event get a note that it was changed.
                        </p>
                    )}
                </FrameModal>
            )}
        </AnimatePresence>
    );
}
