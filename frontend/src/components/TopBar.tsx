import FilterBar from "./FilterBar.tsx";
import type {CountryData} from "../types/GeoData.ts";
import {useAuth} from "../context/AuthContext.ts";
import "../index.css"
import { motion, AnimatePresence } from "framer-motion";
import {useNavigate} from "react-router-dom";
import {useState} from "react";
import {useFilters} from "../context/FilterContext.ts";
import IconButton from "./buttons/IconButton.tsx";
import NotificationBell from "./NotificationBell.tsx";
import UsernameModal from "./modals/UsernameModal.tsx";
import {
    FilterFillIcon,
    FilterLineIcon,
    UserFillIcon,
    UserLineIcon
} from "../assets/Icons.tsx";

type TopBarProps = {
    countries: CountryData[];
};

export default function TopBar({ countries }: Readonly<TopBarProps>) {
    const { login, logout, user, providers } = useAuth();
    const [loginMenuOpen, setLoginMenuOpen] = useState(false);
    const [userMenuOpen, setUserMenuOpen] = useState(false);
    const [renaming, setRenaming] = useState(false);
    const { filtersOpen, setFiltersOpen } = useFilters();
    const nav = useNavigate();

    const bIsLoggedIn = !!user;

    function goTo(path: string) {
        nav(path);
    }

    function handleUserButton() {
        if (bIsLoggedIn) {
            setUserMenuOpen((open) => !open);
            return;
        }
        // genau ein Anbieter: direkt dorthin; sonst Auswahl bzw. Hinweis anzeigen
        if (providers.length === 1) {
            login(providers[0].id);
            return;
        }
        setLoginMenuOpen((open) => !open);
    }

    return (
        <header className={`w-full top-0 left-0 z-5 border-b-2 border-zinc-500 border-solid backdrop-blur-md bg-zinc-900/80`}>
            <div className="px-5 max-sm:px-2 py-2 max-sm:py-1">
                <div className="flex flex-row items-center justify-between px-10 max-sm:px-2 mb-2 mt-2">
                    <div
                        role="button"
                        title="Home"
                        onClick={() => goTo("/")}
                        className={"w-10 font-bold text-zinc-200 hover:cursor-pointer"}
                    >
                        RodaAppi
                    </div>
                    <div className="flex flex-row items-center justify-between gap-x-5 max-sm:gap-x-1">
                        {/*<Navbar />*/}
                        <IconButton buttonId={"tb-filters-btn"} title={"Filters"} icon={filtersOpen ? FilterFillIcon : FilterLineIcon} onClick={() => setFiltersOpen((v) => !v)}/>
                    </div>
                    <div className="flex flex-row items-center gap-x-3 max-sm:gap-x-1">
                    <NotificationBell />
                    <div className="relative">
                        <IconButton buttonId="tb-login-btn" title={bIsLoggedIn ? "Account" : "Login"} icon={bIsLoggedIn ? UserFillIcon : UserLineIcon} onClick={handleUserButton} />
                        {bIsLoggedIn && userMenuOpen && (
                            <div
                                id="tb-user-menu"
                                className="absolute right-0 mt-2 z-10 w-56 rounded-lg border border-zinc-500 bg-zinc-800 p-2 text-sm text-zinc-200 shadow-lg"
                            >
                                {user?.username && <p className="truncate px-2 py-1 font-semibold">{user.username}</p>}
                                <button
                                    type="button"
                                    onClick={() => { setUserMenuOpen(false); setRenaming(true); }}
                                    className="block w-full rounded-md px-2 py-2 text-left hover:cursor-pointer hover:bg-zinc-700"
                                >
                                    Change name
                                </button>
                                <button
                                    type="button"
                                    onClick={() => { setUserMenuOpen(false); logout(); }}
                                    className="block w-full rounded-md px-2 py-2 text-left hover:cursor-pointer hover:bg-zinc-700"
                                >
                                    Logout
                                </button>
                            </div>
                        )}
                        {renaming && user?.username && <UsernameModal required={false} onClose={() => setRenaming(false)}/>}
                        {!bIsLoggedIn && loginMenuOpen && (
                            <div
                                id="tb-login-menu"
                                className="absolute right-0 mt-2 z-10 w-56 rounded-lg border border-zinc-500 bg-zinc-800 p-2 text-sm text-zinc-200 shadow-lg"
                            >
                                {providers.length === 0 ? (
                                    <p className="px-2 py-1">Login is not set up on this server yet.</p>
                                ) : (
                                    providers.map((provider) => (
                                        <button
                                            key={provider.id}
                                            type="button"
                                            onClick={() => login(provider.id)}
                                            className="block w-full rounded-md px-2 py-2 text-left hover:cursor-pointer hover:bg-zinc-700"
                                        >
                                            Continue with {provider.name}
                                        </button>
                                    ))
                                )}
                            </div>
                        )}
                    </div>
                    </div>
                </div>
                <AnimatePresence>
                    {filtersOpen && (
                        <motion.div
                            id="tb-filters"
                            initial={{ height: 0, opacity: 0 }}
                            animate={{ height: "auto", opacity: 1 }}
                            exit={{ height: 0, opacity: 0 }}
                            transition={{ duration: 0.5, ease: "easeInOut" }}
                            className="overflow-hidden w-full"
                        >
                            <motion.div
                                id="tb-filters-content"
                                initial={{ y: 10, opacity: 0}}
                                animate={{ y: 5, opacity: 1}}
                                exit={{ y: 10, opacity: 0}}
                                transition={{ duration: 0.5, ease: "easeInOut"}}
                                className="flex justify-center w-full">
                                <FilterBar
                                    countries={countries}
                                />
                            </motion.div>
                        </motion.div>
                    )}
                </AnimatePresence>
            </div>
        </header>
    );
}