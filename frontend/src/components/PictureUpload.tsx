import {type DragEvent, useRef, useState} from "react";
import {PictureError, uploadEventPicture} from "../utility/Images.ts";

type PictureUploadProps = {
    // address of the uploaded picture, "" if there is none
    value: string;
    onChange: (url: string) => void;
    // tells the form to wait with saving while a picture is on its way
    onBusyChange?: (busy: boolean) => void;
};

// Drop a picture here or choose a file. The picture is shrunk in the browser and uploaded right away.
export default function PictureUpload({value, onChange, onBusyChange}: Readonly<PictureUploadProps>) {
    const input = useRef<HTMLInputElement>(null);
    const [busy, setBusy] = useState(false);
    const [dragOver, setDragOver] = useState(false);
    const [error, setError] = useState<string | null>(null);

    async function take(file: File | undefined) {
        if (!file || busy) return;
        if (!file.type.startsWith("image/")) {
            setError("Please choose a picture (JPG or PNG).");
            return;
        }
        setError(null);
        setBusy(true);
        onBusyChange?.(true);
        try {
            onChange(await uploadEventPicture(file));
        } catch (e) {
            setError(e instanceof PictureError ? e.message : "Could not upload the picture. Please try again.");
        } finally {
            setBusy(false);
            onBusyChange?.(false);
            if (input.current) input.current.value = "";
        }
    }

    function onDrop(e: DragEvent<HTMLDivElement>) {
        e.preventDefault();
        setDragOver(false);
        take(e.dataTransfer.files?.[0]).then();
    }

    return (
        <div>
            <input
                ref={input}
                id="ef-picture"
                type="file"
                accept="image/jpeg,image/png,image/webp"
                className="hidden"
                onChange={e => take(e.target.files?.[0])}
            />
            <div
                data-picture-drop={dragOver ? "over" : "idle"}
                onDragOver={e => {
                    e.preventDefault();
                    setDragOver(true);
                }}
                onDragLeave={() => setDragOver(false)}
                onDrop={onDrop}
                className={"flex items-center gap-3 rounded-lg border border-dashed p-3 transition-colors "
                    + (dragOver ? "border-amber-500 bg-amber-500/10" : "border-neutral-600 bg-neutral-800/60")}
            >
                {value ? (
                    <img src={value} alt="Event picture" className="h-20 w-28 shrink-0 rounded-md object-cover"/>
                ) : (
                    <div className="flex h-20 w-28 shrink-0 items-center justify-center rounded-md bg-neutral-800 text-2xl text-neutral-600" aria-hidden="true">
                        ＋
                    </div>
                )}
                <div className="min-w-0 flex-1">
                    <p className="text-sm text-neutral-200">
                        {busy && "Shrinking and uploading ..."}
                        {!busy && value && "Picture added."}
                        {!busy && !value && "Drop a picture here or choose a file."}
                    </p>
                    <p className="text-xs text-neutral-500">JPG or PNG. It is made smaller automatically.</p>
                    <div className="mt-2 flex gap-2">
                        <button
                            type="button"
                            disabled={busy}
                            onClick={() => input.current?.click()}
                            className="cursor-pointer rounded-lg border border-neutral-600 bg-neutral-800 px-3 py-1.5 text-xs text-white hover:bg-neutral-700 disabled:opacity-50"
                        >
                            {value ? "Replace" : "Choose file"}
                        </button>
                        {value && !busy && (
                            <button
                                type="button"
                                onClick={() => {
                                    setError(null);
                                    onChange("");
                                }}
                                className="cursor-pointer rounded-lg px-3 py-1.5 text-xs text-neutral-300 hover:text-red-300"
                            >
                                Remove
                            </button>
                        )}
                    </div>
                </div>
            </div>
            {error && <p role="alert" className="mt-1 text-xs text-red-400">{error}</p>}
        </div>
    );
}
