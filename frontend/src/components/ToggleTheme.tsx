import { MoonIcon, SunIcon } from "../assets/Icons.tsx";

import {useEffect, useRef, useState} from "react";
import type {ReactNode} from "react";
import {motion} from "framer-motion";

interface ToggleProps {
    children: ReactNode;
}

export default function Toggle({children}: ToggleProps) {
    // Startwert: gespeicherte Wahl, sonst die Einstellung des Geräts
    const [darkTheme, setDarkTheme] = useState<boolean>(() => {
        // localStorage kann gesperrt sein (z. B. privater Modus); dann zählt nur die Einstellung des Geräts
        try {
            const savedTheme = localStorage.getItem("darkTheme");
            if (savedTheme !== null) {
                return JSON.parse(savedTheme) === true;
            }
        } catch {
            // nichts gespeichert oder nicht lesbar
        }
        return globalThis.matchMedia("(prefers-color-scheme: dark)").matches;
    });
    const mainRef = useRef<HTMLElement>(null);

    const toggleTheme = () => {
        setDarkTheme((isDark) => !isDark);
    };

    // Theme auf die Seite anwenden und merken
    useEffect(() => {
        mainRef.current?.classList.toggle("dark", darkTheme);
        try {
            localStorage.setItem("darkTheme", JSON.stringify(darkTheme));
        } catch {
            // Merken ist nicht möglich, das Theme gilt trotzdem für diesen Besuch
        }
    }, [darkTheme]);

    return (
        <main ref={mainRef}>
            {/* look at App.css for theme-mode class */}
            <div className={"theme-mode min-h-screen"}>
                <div
                    className={"max-xl:w-full flex flex-col justify-center no-scrollbar z-0"}>
                    <button
                        title={"Toggle Theme"}
                        onClick={toggleTheme}
                        className={"max-sm:hidden fixed block right-10 top-4 rounded-full hover:cursor-pointer dark:text-yellow-600 dark:hover:text-yellow-500 transition-colors duration-500 z-50"}>
                        <motion.span
                            animate={{scale: darkTheme ? 1 : 0, animationDuration: 0.5}}
                            className={"absolute"}
                        >
                            <MoonIcon />
                        </motion.span>
                        <motion.span
                            animate={{scale: darkTheme ? 0 : 1, animationDuration: 0.5}}
                            className={"absolute"}
                        >
                            <SunIcon />
                        </motion.span>
                    </button>
                    {children}
                </div>
            </div>
        </main>
    )
}