// Pictures for events: the browser shrinks every picture before it is uploaded.
// That keeps storage and traffic small, and it also drops camera data such as the place where a photo was taken.
import axios from "axios";

const LARGE = {maxSide: 1200, maxBytes: 280 * 1024, quality: 0.78};
const SMALL = {maxSide: 600, maxBytes: 90 * 1024, quality: 0.7};

type Target = typeof LARGE;

async function decode(file: Blob): Promise<ImageBitmap | HTMLImageElement> {
    if ("createImageBitmap" in window) {
        try {
            return await createImageBitmap(file, {imageOrientation: "from-image"});
        } catch {
            // fall through to the <img> way below
        }
    }
    const url = URL.createObjectURL(file);
    try {
        const img = new Image();
        img.src = url;
        await img.decode();
        return img;
    } finally {
        URL.revokeObjectURL(url);
    }
}

function draw(source: ImageBitmap | HTMLImageElement, maxSide: number): HTMLCanvasElement {
    const scale = Math.min(1, maxSide / Math.max(source.width, source.height));
    const canvas = document.createElement("canvas");
    canvas.width = Math.max(1, Math.round(source.width * scale));
    canvas.height = Math.max(1, Math.round(source.height * scale));
    const context = canvas.getContext("2d");
    if (!context) throw new Error("no canvas");
    // JPEG has no transparency: see-through parts become white
    context.fillStyle = "#ffffff";
    context.fillRect(0, 0, canvas.width, canvas.height);
    context.drawImage(source, 0, 0, canvas.width, canvas.height);
    return canvas;
}

function toJpeg(canvas: HTMLCanvasElement, quality: number): Promise<Blob> {
    return new Promise((resolve, reject) => {
        canvas.toBlob(blob => blob ? resolve(blob) : reject(new Error("could not encode")), "image/jpeg", quality);
    });
}

// shrinks until the picture fits: first lower quality, then fewer pixels
async function shrink(source: ImageBitmap | HTMLImageElement, target: Target): Promise<Blob> {
    let maxSide = target.maxSide;
    for (let round = 0; round < 4; round++) {
        const canvas = draw(source, maxSide);
        for (const quality of [target.quality, target.quality - 0.15, target.quality - 0.3]) {
            const blob = await toJpeg(canvas, quality);
            if (blob.size <= target.maxBytes) return blob;
        }
        maxSide = Math.round(maxSide * 0.75);
    }
    throw new Error("could not shrink");
}

export class PictureError extends Error {
}

function uploadErrorMessage(error: unknown): string {
    const status = axios.isAxiosError(error) ? error.response?.status : undefined;
    if (status === 401) return "You are not logged in any more. Please log in again.";
    if (status === 415 || status === 413) return "The server did not accept this picture. Please try another one.";
    if (status === 429) return "You have uploaded a lot of pictures. Please use one of them or try again in a few hours.";
    if (status === 507) return "The picture storage is full at the moment. You can publish the event without a picture.";
    return "Could not upload the picture. Please try again.";
}

// Shrinks the chosen file and uploads it. Returns the address that is stored with the event.
export async function uploadEventPicture(file: File): Promise<string> {
    let source: ImageBitmap | HTMLImageElement;
    try {
        source = await decode(file);
    } catch {
        throw new PictureError("This file is not a picture the browser can read. Please use a JPG or PNG.");
    }

    let large: Blob;
    let small: Blob;
    try {
        large = await shrink(source, LARGE);
        small = await shrink(source, SMALL);
    } catch {
        throw new PictureError("Could not prepare this picture. Please try another one.");
    }

    const form = new FormData();
    form.append("image", large, "image.jpg");
    form.append("small", small, "small.jpg");
    try {
        const response = await axios.post<{ url: string }>("/api/images", form);
        return response.data.url;
    } catch (error) {
        throw new PictureError(uploadErrorMessage(error));
    }
}

// the small version for cards; anything that is not an uploaded picture stays as it is
export function smallPictureUrl(thumbnail?: string | null): string {
    if (!thumbnail) return "";
    return thumbnail.startsWith("/api/images/") ? thumbnail + "?size=small" : thumbnail;
}
