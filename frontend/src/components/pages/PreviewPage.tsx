import EventPreviewCard from "../EventPreviewCard.tsx";
import {useEffect, useState} from "react";
import EventModal from "../modals/EventModal.tsx";
import type {CapoEventType} from "../../types/CapoEvent.ts";
import {DeleteModal} from "../modals/DeleteModal.tsx";
import {fetchCapoEvent} from "../../utility/AxiosUtilities.ts";
import EventDetailsCard from "../EventDetailsCard.tsx";
import FrameModal from "../modals/FrameModal.tsx";
import {useAuth} from "../../context/AuthContext.ts";
import {useEvents} from "../../context/EventContext.ts";
import {useFilters} from "../../context/FilterContext.ts";
import type {CountryData} from "../../types/GeoData.ts";
import {AnimatePresence, motion} from "framer-motion";
import IconButton from "../buttons/IconButton.tsx";
import {AddIcon, DashboardFillIcon, DashboardLineIcon, BookmarkFillIcon, BookmarkLineIcon} from "../../assets/Icons.tsx";
import {useLocation, useNavigate} from "react-router-dom";

type ActiveModal =
    | { type: 'DETAILS'; event: CapoEventType }
    | { type: 'CREATE'; event: CapoEventType }
    | { type: 'EDIT'; event: CapoEventType }
    | { type: 'DELETE'; event: CapoEventType }
    | null;

type PreviewProps = {
    countries: CountryData[],
};

export default function PreviewPage({countries}: PreviewProps) {
    const {user} = useAuth();
    const {events, refreshEvents, loading, requestedEventId, showEvent} = useEvents();
    const {filters, updateFilter} = useFilters();
    const nav = useNavigate();
    const location = useLocation();

    const [activeModal, setActiveModal] = useState<ActiveModal>(null);

    // a note in the bell was clicked: load that event and show it
    useEffect(() => {
        if (!requestedEventId) return;
        fetchCapoEvent(requestedEventId)
            .then(event => {
                if (!event.over) setActiveModal({type: 'DETAILS', event});
            })
            .catch(error => console.log("could not open event: " + String(error)))
            .finally(() => showEvent(null));
    }, [requestedEventId, showEvent]);

    const bIsLoggedIn = Boolean(user);
    const bIsOnDashboard = location.pathname === "/loggedin";

    const closeModal = () => {
        setActiveModal(null);
    };

    return (
        <div className={"relative min-h-screen max-h-full max-w-full mt-10 mb-10 px-20 max-sm:px-5 no-scrollbar"}>
            {bIsLoggedIn && (
                <div
                    className={"absolute scale-130 z-1 left-1/2 -translate-x-1/2 -translate-y-7 h-10 w-10 flex flex-row items-center justify-center text-white cursor-pointer"}>
                    <IconButton buttonId={"dashboardButton"} title={"Dashboard"} icon={bIsOnDashboard ? DashboardFillIcon : DashboardLineIcon} onClick={bIsOnDashboard ? () => nav("/") : () => nav("/loggedin")}/>
                    <IconButton buttonId={"addButton"} title={"Add Event"} icon={AddIcon} onClick={() => setActiveModal({type: 'CREATE', event: null})}/>
                    <IconButton buttonId={"bookMarkButton"} title={"show Bookmarks"} icon={filters.bookmarkedOnly ? BookmarkFillIcon : BookmarkLineIcon} onClick={() => updateFilter("bookmarkedOnly", !filters.bookmarkedOnly)}/>
                </div>
            )}
            <div
                className={`grid grid-cols-3 max-sm:grid-cols-2 gap-2 pt-6 transition-opacity duration-500 ${loading ? "opacity-50 pointer-events-none" : "opacity-100"}`}>
                <AnimatePresence mode="popLayout">
                    {events.map((capoEvent) => (
                        <motion.div
                            layoutId={"event-card" + capoEvent?.id}
                            key={capoEvent?.id}
                            layout={"position"}
                            initial={{opacity: 0, scale: 0.8}}
                            animate={{opacity: 1, scale: 1}}
                            whileHover={{y: 0, scale: 1.01}}
                            exit={{opacity: 0, scale: 0.8}}
                            transition={{
                                position: {duration: 2},
                                opacity: {duration: 0.5,},
                                scale: {duration: 0.5,},
                                layout: {type: "spring", stiffness: 200, damping: 20},
                            }}
                        >
                            <EventPreviewCard
                                capoEvent={capoEvent}
                                onHandleEdit={(e) => setActiveModal({type: 'EDIT', event: e})}
                                onHandleDelete={(e) => setActiveModal({type: 'DELETE', event: e})}
                                openDetailsPage={(e) => setActiveModal({type: 'DETAILS', event: e})}
                            />
                        </motion.div>
                    ))}
                </AnimatePresence>
            </div>

            {/* MODAL CONTROLLER SECTION */}
            <AnimatePresence>
                {activeModal && activeModal.type === 'DETAILS' && activeModal.event && (
                    <FrameModal
                        key="details-modal"
                        title={activeModal.event.eventTitle}
                        open={true}
                        onClose={closeModal}>
                        <EventDetailsCard
                            key={"details" + activeModal.event.id}
                            bOpen={true}
                            capoEvent={activeModal.event}
                            onEdit={() => setActiveModal({type: 'EDIT', event: activeModal.event})}
                            onDelete={() => setActiveModal({type: 'DELETE', event: activeModal.event})}
                        />
                    </FrameModal>
                )}

                {activeModal && activeModal.type === 'CREATE' && user && (
                    <EventModal
                        key={"create"}
                        bOpen={true}
                        onClose={closeModal}
                        countries={countries}
                    />
                )}

                {activeModal && activeModal.type === 'EDIT' && user && activeModal.event && (
                    <EventModal
                        key={"edit" + activeModal.event.id}
                        bOpen={true}
                        event={activeModal.event}
                        setCapoEvent={(updated) => setActiveModal({type: 'DETAILS', event: updated})}
                        onClose={closeModal}
                        countries={countries}
                    />
                )}

                {activeModal && activeModal.type === 'DELETE' && user && activeModal.event && (
                    <DeleteModal
                        key={"delete" + activeModal.event.id}
                        bOpen={true}
                        event={activeModal.event}
                        fetchEvents={refreshEvents}
                        onClose={closeModal}
                    />
                )}
            </AnimatePresence>
        </div>
    )
}