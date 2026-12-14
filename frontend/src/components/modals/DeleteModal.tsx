import {useState} from "react";
import type {CapoEvent} from "../../types/CapoEvent.ts";
import {deleteCapoEvent} from "../../utility/AxiosUtilities.ts";
import {useAuth} from "../../context/AuthContext.ts";
import FrameModal from "./FrameModal.tsx";

type Props = {
    bOpen: boolean;
    event: CapoEvent;
    fetchEvents: () => Promise<void | string>
    onClose: () => void;
}

export function DeleteModal({bOpen, event, onClose, fetchEvents}: Readonly<Props>) {
    const { user } = useAuth();
    const [busy, setBusy] = useState(false);
    const [failed, setFailed] = useState(false);

    if (!bOpen || !user) {
        return null;
    }

    const isSeries = event.dates.length > 1;

    async function handleDelete() {
        setBusy(true);
        setFailed(false);
        try {
            await deleteCapoEvent(event.id);
            await fetchEvents();
            onClose();
        } catch (error) {
            console.log("could not delete capoEvent: " + String(error));
            setFailed(true);
            setBusy(false);
        }
    }

    return (
        <FrameModal title={"Delete event"} open={bOpen} onClose={onClose}>
            <div className="flex flex-col gap-3 text-left">
                <p className="text-sm text-neutral-200">
                    Delete <span className="font-semibold text-white">{event.eventTitle}</span>
                    {isSeries ? ` with all ${event.dates.length} days?` : "?"} This cannot be undone.
                </p>
                {isSeries && (
                    <p className="text-xs text-neutral-400">
                        To drop only single days, edit the event and unmark them in the calendar.
                    </p>
                )}
                <p className="text-xs text-neutral-400">
                    People who bookmarked this event get a note that it was cancelled.
                </p>
                {failed && <p role="alert" className="text-sm text-red-300">Could not delete the event. Please try again.</p>}
                <div className="flex justify-end gap-2">
                    <button
                        type="button"
                        onClick={onClose}
                        className="cursor-pointer rounded-lg border border-neutral-600 bg-neutral-800 px-4 py-2 text-sm text-white hover:bg-neutral-700"
                    >
                        Keep it
                    </button>
                    <button
                        id="confirmDeleteButton"
                        type="button"
                        disabled={busy}
                        onClick={handleDelete}
                        className="cursor-pointer rounded-lg bg-red-700 px-4 py-2 text-sm font-semibold text-white hover:bg-red-600 disabled:opacity-60"
                    >
                        {busy ? "Deleting ..." : "Delete"}
                    </button>
                </div>
            </div>
        </FrameModal>
    )
}
