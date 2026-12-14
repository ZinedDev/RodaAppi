package org.example.backend.controllers;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

// Online liefert das Backend auch das Frontend aus. Seiten, die es nur im Frontend gibt
// (React Router), müssen deshalb auf index.html zeigen, sonst gäbe es beim Neuladen einen 404.
// Neue Frontend-Seiten hier ergänzen.
@Controller
public class FrontendController {

    @GetMapping({"/loggedin"})
    public String forwardToFrontend() {
        return "forward:/index.html";
    }
}
