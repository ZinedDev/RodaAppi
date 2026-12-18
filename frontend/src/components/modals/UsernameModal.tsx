import {useState, type FormEvent} from "react";
import {createPortal} from "react-dom";
import {useAuth} from "../../context/AuthContext.ts";
import {checkUsername, saveUsername, usernameMessage, UsernameError, USERNAME_MAX} from "../../utility/Username.ts";

type UsernameModalProps = {
    // true: the person has no name yet and must choose one (only "Logout" closes it)
    required: boolean;
    onClose?: () => void;
};

function formatDay(value: string): string {
    return new Date(value).toLocaleDateString(undefined, {day: "numeric", month: "long", year: "numeric"});
}

export default function UsernameModal({required, onClose}: Readonly<UsernameModalProps>) {
    const {user, refreshUser, logout} = useAuth();
    const [name, setName] = useState(user?.username ?? "");
    const [error, setError] = useState<string | null>(null);
    const [saving, setSaving] = useState(false);

    const lockedUntil = !required && user?.usernameChangeAllowedFrom ? user.usernameChangeAllowedFrom : null;

    async function handleSubmit(e: FormEvent) {
        e.preventDefault();
        const problem = checkUsername(name);
        if (problem) {
            setError(usernameMessage(problem));
            return;
        }
        setSaving(true);
        setError(null);
        try {
            await saveUsername(name);
            await refreshUser();
            onClose?.();
        } catch (err) {
            setError(err instanceof UsernameError ? err.message : "Could not save your name. Please try again.");
        } finally {
            setSaving(false);
        }
    }

    // über document.body anzeigen, damit der Dialog nicht in der Kopfzeile (backdrop-blur) gefangen ist
    return createPortal(
        <div className="fixed inset-0 z-40 grid place-items-center bg-black/80" role="dialog" aria-modal="true" aria-labelledby="username-title">
            <form onSubmit={handleSubmit}
                  className="w-[min(460px,92vw)] rounded-xl border border-amber-500 bg-neutral-900 p-5 text-white">
                <h2 id="username-title" className="m-0 mb-2 text-[22px]">
                    {required ? "Choose your name" : "Change your name"}
                </h2>
                <p className="mb-4 text-sm text-neutral-300">
                    This name is shown with the events you create. Nothing from your Google account is shown.
                    You can change it once every 30 days.
                </p>
                {lockedUntil ? (
                    <p className="mb-4 text-sm text-amber-400">You can change your name again from {formatDay(lockedUntil)}.</p>
                ) : (
                    <>
                        <label htmlFor="username-input" className="mb-1 block text-sm text-neutral-300">Name</label>
                        <input
                            id="username-input"
                            autoFocus
                            value={name}
                            maxLength={USERNAME_MAX + 5}
                            onChange={(e) => { setName(e.target.value); setError(null); }}
                            placeholder="e.g. Formiga"
                            className="w-full rounded-lg border border-neutral-600 bg-neutral-800 px-3 py-2 text-white outline-none focus:border-amber-500"
                        />
                        <p className="mt-1 text-xs text-neutral-400">3 to 20 characters: letters, numbers, spaces, dots, dashes.</p>
                        {error && <p role="alert" className="mt-2 text-sm text-red-400">{error}</p>}
                    </>
                )}
                <div className="mt-5 flex justify-end gap-2">
                    {required ? (
                        <button type="button" onClick={logout}
                                className="cursor-pointer rounded-lg border border-neutral-500 bg-neutral-800 px-3 py-1.5">
                            Logout
                        </button>
                    ) : (
                        <button type="button" onClick={onClose}
                                className="cursor-pointer rounded-lg border border-neutral-500 bg-neutral-800 px-3 py-1.5">
                            Cancel
                        </button>
                    )}
                    {!lockedUntil && (
                        <button type="submit" disabled={saving}
                                className="cursor-pointer rounded-lg border border-amber-500 bg-amber-500 px-3 py-1.5 font-semibold text-black disabled:opacity-60">
                            {saving ? "Saving…" : "Save"}
                        </button>
                    )}
                </div>
            </form>
        </div>,
        document.body
    );
}
