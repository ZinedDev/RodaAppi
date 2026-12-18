import {useState} from "react";
import {createPortal} from "react-dom";
import axios from "axios";

type ReportReason = "OFFENSIVE_TEXT" | "OFFENSIVE_PICTURE" | "SPAM" | "NOT_CAPOEIRA" | "OTHER";

const REASONS: { value: ReportReason, label: string }[] = [
    {value: "OFFENSIVE_PICTURE", label: "Offensive picture"},
    {value: "OFFENSIVE_TEXT", label: "Offensive or insulting text"},
    {value: "SPAM", label: "Advertising or spam"},
    {value: "NOT_CAPOEIRA", label: "Not a capoeira event"},
    {value: "OTHER", label: "Something else"},
];

type ReportModalProps = {
    eventId: string;
    onClose: () => void;
};

function errorMessage(error: unknown): string {
    const status = axios.isAxiosError(error) ? error.response?.status : undefined;
    if (status === 401) return "You are not logged in any more. Please log in again.";
    if (status === 404) return "This event does not exist any more.";
    if (status === 429) return "You have reported a lot of events today. Please try again tomorrow.";
    return "Could not send the report. Please try again.";
}

export default function ReportModal({eventId, onClose}: Readonly<ReportModalProps>) {
    const [reason, setReason] = useState<ReportReason | null>(null);
    const [sending, setSending] = useState(false);
    const [sent, setSent] = useState(false);
    const [error, setError] = useState<string | null>(null);

    async function send() {
        if (!reason) return;
        setSending(true);
        setError(null);
        try {
            await axios.post(`/api/capoevent/${encodeURIComponent(eventId)}/report`, {reason});
            setSent(true);
        } catch (err) {
            setError(errorMessage(err));
        } finally {
            setSending(false);
        }
    }

    // über document.body anzeigen, damit der Dialog nicht in einer anderen Ansicht gefangen ist
    return createPortal(
        <div className="fixed inset-0 z-40 grid place-items-center bg-black/80" role="dialog" aria-modal="true" aria-labelledby="report-title"
             onClick={(e) => { e.stopPropagation(); }}>
            <div className="w-[min(460px,92vw)] rounded-xl border border-amber-500 bg-neutral-900 p-5 text-white">
                <h2 id="report-title" className="m-0 mb-2 text-[22px]">Report this event</h2>
                {sent ? (
                    <p className="mb-4 text-sm text-neutral-300">
                        Thank you. When several people report an event, it is hidden until its creator changes it.
                    </p>
                ) : (
                    <>
                        <p className="mb-3 text-sm text-neutral-300">What is wrong with this event?</p>
                        <div className="flex flex-col gap-1">
                            {REASONS.map(option => (
                                <label key={option.value} className="flex cursor-pointer items-center gap-2 rounded-md px-2 py-1.5 hover:bg-neutral-800">
                                    <input type="radio" name="report-reason" value={option.value}
                                           checked={reason === option.value}
                                           onChange={() => setReason(option.value)}/>
                                    {option.label}
                                </label>
                            ))}
                        </div>
                        {error && <p role="alert" className="mt-2 text-sm text-red-400">{error}</p>}
                    </>
                )}
                <div className="mt-5 flex justify-end gap-2">
                    <button type="button" onClick={onClose}
                            className="cursor-pointer rounded-lg border border-neutral-500 bg-neutral-800 px-3 py-1.5">
                        {sent ? "Close" : "Cancel"}
                    </button>
                    {!sent && (
                        <button type="button" onClick={send} disabled={!reason || sending}
                                className="cursor-pointer rounded-lg border border-amber-500 bg-amber-500 px-3 py-1.5 font-semibold text-black disabled:cursor-default disabled:opacity-60">
                            {sending ? "Sending…" : "Report"}
                        </button>
                    )}
                </div>
            </div>
        </div>,
        document.body
    );
}
