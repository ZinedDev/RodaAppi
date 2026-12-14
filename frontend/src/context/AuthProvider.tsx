import React, { useEffect, useState, type ReactNode } from 'react';
import axios from 'axios';
import type { AppUserType } from '../types/AppUser.ts';
import { fetchLoginProviders, isDemo, login as authLogin, logout as authLogout, type LoginProvider } from '../utility/Auth.ts';
import { AuthContext } from './AuthContext.ts';


export const AuthProvider: React.FC<{ children: ReactNode }> = ({ children }) => {
    const [user, setUser] = useState<AppUserType>(null);
    const [loading, setLoading] = useState(true);
    const [providers, setProviders] = useState<LoginProvider[]>([]);

    const loadUser = async () => {
        try {
            // Check session status with the backend API
            const response = await axios.get("/api/auth");
            setUser(response.data);
        } catch (error) {
            // If the request fails (e.g., 401), the user is not authenticated
            setUser(null);
            console.log(error + " user was set to null, as user is not logged in");
        } finally {
            // Auth check is complete
            setLoading(false);
        }
    };

    // Run the initial auth check once when the provider is mounted.
    useEffect(() => {
        loadUser();
        fetchLoginProviders().then(setProviders);
    }, []);

    // Helper functions mapped to existing utility logic
    // Normal lädt der Browser nach Login/Logout die Seite neu; nur in der Vorschau wird der Nutzer direkt neu abgefragt
    const login = (providerId: string) => {
        authLogin(providerId).then(() => { if (isDemo) loadUser(); });
    };
    const logout = () => {
        authLogout().then(() => { if (isDemo) loadUser(); });
    };

    return (
        <AuthContext.Provider value={{ user, loading, providers, login, logout, refreshUser: loadUser }}>
            {children}
        </AuthContext.Provider>
    );
};
