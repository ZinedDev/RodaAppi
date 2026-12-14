import axios from "axios";
import type {CapoEvent, CapoEventType, EventFormValue, EventRegDto} from "../../types/CapoEvent.ts";
import EventForm from "../EventForm.tsx";
import FrameModal from "./FrameModal.tsx";
import {useAuth} from "../../context/AuthContext.ts";
import {AnimatePresence} from "framer-motion";
import type {CountryData} from "../../types/GeoData.ts";
import {useNavigate} from "react-router-dom";
import {useEvents} from "../../context/EventContext.ts";
import {formatTime} from "../../utility/Helpers.ts";

type EventModalProps = {
    bOpen: boolean;
    event?: CapoEventType | null;
    setCapoEvent?: (capoEvent: CapoEventType) => void;
    onClose: () => void;
    countries: CountryData[];
};

// what the user reads when the server says no
function errorMessage(error: unknown): string {
    const status = axios.isAxiosError(error) ? error.response?.status : undefined;
    if (status === 400) return "The server did not accept this event. Please check the days, the time and the picture link.";
    if (status === 401) return "You are not logged in any more. Please log in again.";
    if (status === 404) return "This event does not exist any more.";
    if (status === 429) return "You have reached the limit of new events for today. Please try again tomorrow.";
    return "Could not save the event. Please try again.";
}

function toRegDto(value: EventFormValue): EventRegDto {
    const isRoda = value.eventType === "RODA";
    const dates = [...new Set(value.dates)].sort((a, b) => a.localeCompare(b));
    const hasEnd = !isRoda && !value.isSeries && value.endDate !== "" && value.endDate > dates[0];
    return {
        eventTitle: value.eventTitle.trim(),
        eventDescription: value.eventDescription,
        thumbnail: value.thumbnail.trim(),
        locationData: value.locationData,
        eventType: value.eventType,
        dates: value.isSeries ? dates : dates.slice(0, 1),
        startTime: isRoda ? value.startTime : null,
        endDate: hasEnd ? value.endDate : null,
    };
}

export default function EventModal({bOpen, event, setCapoEvent, onClose, countries}: Readonly<EventModalProps>) {
    const { user } = useAuth();
    const { refreshEvents } = useEvents();
    const nav = useNavigate();

    const isEditMode = !!event;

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
        isSeries: event.dates.length > 1,
        dates: event.dates,
        startTime: formatTime(event.startTime),
        endDate: event.endDate ?? "",
    } : {
        eventTitle: "",
        eventDescription: "",
        thumbnail: "",
        locationData: {country: "", state: "", city: "", street: "", streetNumber: "", specifics: ""},
        eventType: "RODA",
        isSeries: false,
        dates: [],
        startTime: "19:00",
        endDate: "",
    };

    return (
        <AnimatePresence>
            {user && bOpen && (
                <FrameModal title={isEditMode ? "Edit event" : "New event"} open={bOpen} onClose={onClose}>
                    <EventForm
                        submitText={isEditMode ? "Save changes" : "Publish event"}
                        initialValue={initialValue}
                        submit={submit}
                        countries={countries}
                    />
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
