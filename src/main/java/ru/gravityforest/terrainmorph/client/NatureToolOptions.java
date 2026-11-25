package ru.gravityforest.terrainmorph.client;

final class NatureToolOptions {
    private NatureToolOptions() { }

    static boolean environmentRelevant(String tool) {
        return switch (tool) {
            case "nature_forest", "nature_moss", "nature_grass",
                 "nature_shore", "nature_transition" -> true;
            default -> false;
        };
    }

    static boolean geologyRelevant(String tool) {
        return switch (tool) {
            case "nature_cliff", "nature_forest", "nature_moss", "nature_grass",
                 "nature_shore", "nature_talus", "nature_strata",
                 "nature_transition", "nature_weather" -> true;
            default -> false;
        };
    }
}
