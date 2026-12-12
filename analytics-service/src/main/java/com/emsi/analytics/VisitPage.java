package com.emsi.analytics;

import java.util.HashSet;
import java.util.Set;

enum VisitPage {
    HOME, DASHBOARD, PRODUCTS, FACTURES, CLIENTS, ANALYSES;

    private static final Set<String> EVENTS = new HashSet<>();
    static {
        for (VisitPage page : values()) {
            EVENTS.add(page.webEvent());
            EVENTS.add(page.demoEvent());
        }
    }

    String webEvent() { return "web:" + name(); }
    String demoEvent() { return "demo:" + name(); }
    static boolean accepts(String value) { return EVENTS.contains(value); }
}
