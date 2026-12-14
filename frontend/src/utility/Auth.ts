import axios from "axios";

export type LoginProvider = {
    id: string;    // z. B. "google" oder "github"
    name: string;  // Anzeigename, z. B. "Google"
};

// Vorschau-Modus ohne Server (npm run build:demo): Login und Logout werden nur nachgespielt
export const isDemo = import.meta.env.VITE_DEMO === "true";

// Lokal laufen Frontend (5173) und Backend (8080) getrennt, online unter derselben Adresse
function backendOrigin(): string {
    return globalThis.location.host === "localhost:5173"
        ? "http://localhost:8080"
        : globalThis.location.origin;
}

// Welche Login-Anbieter auf dem Server eingerichtet sind
export async function fetchLoginProviders(): Promise<LoginProvider[]> {
    try {
        const response = await axios.get<LoginProvider[]>("/api/auth/providers");
        return Array.isArray(response.data) ? response.data : [];
    } catch (error) {
        console.log(error + " could not load login providers");
        return [];
    }
}

export async function login(providerId: string) {
    // nur einfache Anbieter-Kennungen zulassen, damit keine fremde Adresse entstehen kann
    if (!/^[a-z0-9-]+$/.test(providerId)) {
        return;
    }
    if (isDemo) {
        await axios.post("/api/demo/login");
        return;
    }
    globalThis.location.assign(backendOrigin() + "/oauth2/authorization/" + providerId);
}

// Logout per POST mit CSRF-Token (Axios schickt das XSRF-TOKEN-Cookie automatisch als Header mit)
export async function logout() {
    try {
        await axios.post("/api/auth/logout");
    } finally {
        if (!isDemo) {
            globalThis.location.assign("/");
        }
    }
}
