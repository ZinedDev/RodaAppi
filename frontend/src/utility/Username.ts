import axios from "axios";

// same rules as on the server (UsernameRules.java); the server has the final say
export const USERNAME_MIN = 3;
export const USERNAME_MAX = 20;

export type UsernameProblem = "TOO_SHORT" | "TOO_LONG" | "INVALID_CHARACTERS" | "NOT_ALLOWED" | "TAKEN" | "TOO_SOON";

const MESSAGES: Record<UsernameProblem, string> = {
    TOO_SHORT: `Please use at least ${USERNAME_MIN} characters.`,
    TOO_LONG: `Please use at most ${USERNAME_MAX} characters.`,
    INVALID_CHARACTERS: "Please use only letters, numbers, single spaces, dots, dashes and underscores, with at least one letter.",
    NOT_ALLOWED: "This name is not allowed. Names of well-known mestres, official-sounding names and insults cannot be used.",
    TAKEN: "This name is already taken. Please choose another one.",
    TOO_SOON: "You can change your name only once every 30 days.",
};

export function usernameMessage(problem: UsernameProblem): string {
    return MESSAGES[problem] ?? "This name cannot be used.";
}

// quick check while typing; returns null if the name looks fine
export function checkUsername(raw: string): UsernameProblem | null {
    const name = raw.normalize("NFC").trim();
    const length = [...name].length;
    if (length < USERNAME_MIN) return "TOO_SHORT";
    if (length > USERNAME_MAX) return "TOO_LONG";
    if (!/^[\p{Script=Latin}0-9 ._-]+$/u.test(name) || name.includes("  ") || !/\p{L}/u.test(name)) {
        return "INVALID_CHARACTERS";
    }
    return null;
}

export class UsernameError extends Error {
    readonly problem: UsernameProblem | null;

    constructor(problem: UsernameProblem | null, message: string) {
        super(message);
        this.problem = problem;
    }
}

export async function saveUsername(username: string): Promise<void> {
    try {
        await axios.put("/api/auth/username", {username});
    } catch (error) {
        const reason = axios.isAxiosError(error) ? (error.response?.data as { reason?: UsernameProblem } | undefined)?.reason : undefined;
        if (reason) throw new UsernameError(reason, usernameMessage(reason));
        throw new UsernameError(null, "Could not save your name. Please try again.");
    }
}
