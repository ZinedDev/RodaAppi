import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import './index.css'
import App from './App.tsx'
import {BrowserRouter, MemoryRouter} from "react-router-dom";
import {AuthProvider} from "./context/AuthProvider.tsx";
import {EventProvider} from "./context/EventProvider.tsx";
import {FilterProvider} from "./context/FilterProvider.tsx";
import {isDemo} from "./utility/Auth.ts";

// Vorschau-Modus (npm run build:demo): Beispiel-Daten im Browser statt Server, siehe src/demo/demoBackend.ts
if (isDemo) {
    const {installDemoBackend} = await import("./demo/demoBackend.ts");
    installDemoBackend();
}
// In der Vorschau gibt es keine echten Adressen, deshalb merkt sich der Router die Seite nur intern
const Router = isDemo ? MemoryRouter : BrowserRouter;

createRoot(document.getElementById('root')!).render(
  <StrictMode>
      <Router>
          <AuthProvider>
              <FilterProvider>
                  <EventProvider>
                      <App />
                  </EventProvider>
              </FilterProvider>
          </AuthProvider>
          {isDemo && <div className="fixed bottom-3 left-3 z-50 rounded-full bg-black/70 px-3 py-1 text-xs text-white pointer-events-none">Vorschau mit Beispiel-Daten · nichts wird gespeichert</div>}
      </Router>
  </StrictMode>,
)
