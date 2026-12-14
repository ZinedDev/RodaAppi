import axios from "axios";

export function login() {
    const host: string =
        globalThis.location.host === "localhost:5173"
            ? "http://localhost:8080"
            : globalThis.location.origin;
    window.open(host + "/oauth2/authorization/github", "_self");
}

// Logout per POST mit CSRF-Token (Axios schickt das XSRF-TOKEN-Cookie automatisch als Header mit)
export async function logout() {
    try {
        await axios.post("/api/auth/logout");
    } finally {
        globalThis.location.assign("/");
    }
}