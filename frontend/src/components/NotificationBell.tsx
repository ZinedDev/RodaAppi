import {useEffect, useState} from "react";
import {RiNotification3Fill, RiNotification3Line} from "react-icons/ri";
import type {AppNotification} from "../types/CapoEvent.ts";
import {clearNotifications, fetchNotifications, markNotificationsRead} from "../utility/AxiosUtilities.ts";
import {formatAgo} from "../utility/Helpers.ts";
import {useAuth} from "../context/AuthContext.ts";
import {useEvents} from "../context/EventContext.ts";
import IconButton from "./buttons/IconButton.tsx";

// Notes for the logged-in user: a bookmarked event was changed or cancelled.
// They are loaded when the page opens, when the window gets the focus again and when the bell is opened.
export default function NotificationBell() {
    const {user} = useAuth();
    const {showEvent, refreshEvents, refreshBookmarks} = useEvents();
    const [notes, setNotes] = useState<AppNotification[]>([]);
    const [open, setOpen] = useState(false);

    const userId = user?.id ?? null;

    useEffect(() => {
        if (!userId) return;
        let active = true;
        const load = () => {
            fetchNotifications()
                .then(list => {
                    if (active) setNotes(list);
                })
                .catch(error => console.log("could not load notifications: " + String(error)));
        };
        load();
        window.addEventListener("focus", load);
        return () => {
            active = false;
            window.removeEventListener("focus", load);
        };
    }, [userId]);

    if (!userId) {
        return null;
    }

    const unread = notes.filter(n => !n.read).length;

    async function toggle() {
        if (open) {
            // what was just shown now counts as read
            setOpen(false);
            setNotes(list => list.map(n => ({...n, read: true})));
            return;
        }
        setOpen(true);
        try {
            setNotes(await fetchNotifications());
        } catch (error) {
            console.log("could not load notifications: " + String(error));
        }
        markNotificationsRead().catch(error => console.log("could not mark notifications as read: " + String(error)));
        // a cancelled event also left the bookmarks, so the lists are loaded again
        if (unread > 0) {
            refreshBookmarks().then();
            refreshEvents().then();
        }
    }

    async function clearAll() {
        setNotes([]);
        setOpen(false);
        await clearNotifications().catch(error => console.log("could not clear notifications: " + String(error)));
    }

    return (
        <div className="relative">
            <IconButton
                buttonId="tb-notifications-btn"
                title={unread > 0 ? `Notifications (${unread} new)` : "Notifications"}
                icon={unread > 0 ? RiNotification3Fill : RiNotification3Line}
                onClick={toggle}
            />
            {unread > 0 && !open && (
                <span
                    id="tb-notifications-count"
                    className="pointer-events-none absolute -right-1 -top-1 min-w-4.5 rounded-full bg-amber-500 px-1 text-center text-[11px] font-bold leading-4.5 text-black"
                >
                    {unread}
                </span>
            )}
            {open && (
                <div
                    id="tb-notifications-menu"
                    className="absolute right-0 z-10 mt-2 w-80 max-w-[85vw] rounded-lg border border-zinc-500 bg-zinc-800 p-2 text-left text-sm text-zinc-200 shadow-lg"
                >
                    <div className="mb-1 flex items-center justify-between px-2">
                        <p className="font-semibold">Notifications</p>
                        {notes.length > 0 && (
                            <button type="button" onClick={clearAll} className="cursor-pointer text-xs text-amber-400 hover:underline">
                                Clear all
                            </button>
                        )}
                    </div>
                    {notes.length === 0 ? (
                        <p className="px-2 py-3 text-zinc-400">
                            Nothing new. You get a note here when an event you bookmarked is changed or cancelled.
                        </p>
                    ) : (
                        <ul className="max-h-80 overflow-y-auto no-scrollbar">
                            {notes.map(note => {
                                // geändert oder ausgeblendet: das Event gibt es noch, Tippen öffnet es
                                const changed = note.type === "EVENT_CHANGED" || note.type === "EVENT_HIDDEN";
                                const message = note.type === "EVENT_HIDDEN"
                                    ? " was hidden because several people reported it. Edit it to make it visible again."
                                    : note.type === "EVENT_CHANGED"
                                        ? " was changed. Tap to see the event."
                                        : " was cancelled and removed from your bookmarks.";
                                const text = (
                                    <>
                                        <span className={"mr-2 inline-block h-2 w-2 rounded-full " + (note.read ? "bg-transparent" : "bg-amber-500")}/>
                                        <span className="font-semibold text-white">{note.eventTitle}</span>
                                        {message}
                                        <span className="block pl-4 text-xs text-zinc-400">{formatAgo(note.createdAt)}</span>
                                    </>
                                );
                                return (
                                    <li key={note.id} className="border-t border-zinc-700 first:border-t-0">
                                        {changed ? (
                                            <button
                                                type="button"
                                                onClick={() => {
                                                    setOpen(false);
                                                    setNotes(list => list.map(n => ({...n, read: true})));
                                                    showEvent(note.eventId);
                                                }}
                                                className="block w-full cursor-pointer rounded-md px-2 py-2 text-left hover:bg-zinc-700"
                                            >
                                                {text}
                                            </button>
                                        ) : (
                                            <p className="px-2 py-2">{text}</p>
                                        )}
                                    </li>
                                );
                            })}
                        </ul>
                    )}
                </div>
            )}
        </div>
    );
}
