import axios from "axios";
import type {AppNotification, CapoEvent, CapoEventFilterDto, CapoEventType, EventLimits} from "../types/CapoEvent.ts";
import type {CityData, CountryData, StateData} from "../types/GeoData.ts";

export async function fetchAllCapoEvents() {
  return await axios.get<CapoEventType[]>("/api/capoevent");
}

const capoApi:string = `/api/capoevent`;

// deletes the whole event (for a series: all its dates). Single dates are removed by editing the event.
export async function deleteCapoEvent(eventId: string) {
  await axios.delete(capoApi + `/${eventId}`);
}

export async function fetchCapoEvent(eventId: string) {
  return (await axios.get<CapoEvent>(capoApi + `/${eventId}`)).data;
}

export async function fetchEventLimits() {
  return (await axios.get<EventLimits>(capoApi + "/limits")).data;
}

export async function fetchNotifications() {
  return (await axios.get<AppNotification[]>("/api/notifications")).data;
}

export async function markNotificationsRead() {
  await axios.put("/api/notifications/read");
}

export async function clearNotifications() {
  await axios.delete("/api/notifications");
}

export async function bookmarkEvent(eventId: string | undefined, isBookmarkedByUser:boolean) {

    if (!isBookmarkedByUser) {
        await axios.put(`/api/bookmarks/${eventId}`)
            .then((response) => {
                console.log("event was added to bookmarks " + response.data);
            })
            .catch((error) => {
                console.log(error)
            });

        return;
    }

    await axios.delete(`/api/bookmarks/${eventId}`)
        .then((response) => {
            console.log("event was removed from bookmarks " + response.data);
        })

}

export async function fetchCountries(setCountries:(countries: CountryData[]) => void) {
  await axios.get("api/geodata/countries")
        .then((r) => {
            setCountries(r.data);
            console.log("countries fetched:");
            console.log(r.data); })
        .catch(err=>
            console.log(err));
}

export async function fetchStates(setStates:(states: StateData[]) => void, countryCode:string) {
    await axios.get(`api/geodata/states`, {params: {countryCode:countryCode},})
        .then((r) => {
            setStates(r.data);
            console.log("states fetched:");
            console.log(r.data); })
        .catch(err=>
            console.log(err));
}

export async function fetchCities(setCities:(cites: CityData[]) => void, countryCode:string, stateCode:string) {
    await axios.get(`api/geodata/cities`, {params: {countryCode:countryCode, stateCode:stateCode},})
        .then((r) => {
            setCities(r.data);
            console.log("cities fetched:");
            console.log(r.data);
        })
        .catch(err=>
            console.log(err)
        );
}

export async function fetchFilteredEvents(filters: CapoEventFilterDto, setEvents: (capoEvents:CapoEventType[]) => void): Promise<void> {

    console.log("fetching filtered events:");

    await axios.post<CapoEventType[]>(`/api/capoevent/filters/search`, filters)
        .then((response) => {
            console.log("fetched filtered events:");
            console.log(response.data);
            setEvents(response.data);})
        .catch((error) => error + ": could not fetch capoEvents");
}