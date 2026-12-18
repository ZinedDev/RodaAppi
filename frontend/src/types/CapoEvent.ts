export type CapoEventEnumType = "RODA" | "WORKSHOP" | "NONE" ;

export type LocationDataType = {
    country: string;
    state: string;
    city: string;
    street: string;
    streetNumber: string;
    specifics:string;
};

// Dates come from the server as "2026-12-21", times as "19:00:00".
// A series is ONE event with several dates; the server only sends the dates that are not over yet.
export type CapoEvent = {
    id: string,
    // true only for the logged-in person who created the event; the server sends nothing else about the creator
    ownedByMe: boolean,
    // the public name the creator chose (null if they have not chosen one yet)
    creatorName: string | null,
    eventTitle: string,
    eventDescription: string,
    thumbnail: string,
    locationData: LocationDataType,
    eventType: CapoEventEnumType,
    dates: string[],
    // start time; for a workshop it belongs to the first day
    startTime: string | null,
    // only for workshops that last several days
    endDate: string | null,
    // the next date that is not over yet (otherwise the last one)
    nextDate: string | null,
    // true: all dates are over; shown greyed out until the server removes the event
    over: boolean,
    // true: hidden after several reports; only its creator still sees it
    hidden: boolean,
    createdAt: string | null
}

export type CapoEventType = null | undefined | CapoEvent;

export type EventRegDto = {
    eventTitle: string,
    eventDescription: string,
    thumbnail: string,
    locationData: LocationDataType,
    eventType: CapoEventEnumType,
    dates: string[],
    startTime: string | null,
    endDate: string | null
}

export type EventFormValue = {
    eventTitle: string,
    eventDescription: string,
    thumbnail: string,
    locationData: LocationDataType,
    eventType: "RODA" | "WORKSHOP",
    // false: one date (a workshop may last several days), true: several dates picked in the calendar (rodas only)
    isSeries: boolean,
    dates: string[],
    startTime: string,
    endDate: string
}

// how many running events the logged-in user has and may have
export type EventLimits = {
    rodas: number,
    maxRodas: number,
    workshops: number,
    maxWorkshops: number
}

export type NotificationType = "EVENT_CHANGED" | "EVENT_DELETED" | "EVENT_HIDDEN";

export type AppNotification = {
    id: string,
    type: NotificationType,
    eventId: string,
    eventTitle: string,
    createdAt: string,
    read: boolean
}

export type CapoEventFilterDto = {
    country?: string | null;
    state?: string | null;
    city?: string | null;

    eventType?: CapoEventEnumType | null;

    startsAfter?: string | null;
    startsBefore?: string | null;

    upcomingOnly?: boolean | null;

    upcomingDays?: number;
    recentOnly?: boolean;
    limit?: 10 | 20 | 30;

    isDashboardContent?: boolean | null ;
    creatorId?: string | null | undefined;

    bookmarkedOnly?: boolean | null ;
};
