package com.dfsek.terra.api.config;

/** For addons to tell what is wrong in a pack after it loaded. The platform shows it with the file and the line. */
public final class PackIssues {
    private static volatile Listener listener = (pack, kind, name) -> {
    };

    private PackIssues() {
    }

    /**
     * A script uses a name that does not exist. Safe to call from every chunk: it is told once.
     *
     * @param kind what it should be, such as {@code Structure}
     */
    public static void missing(ConfigPack pack, String kind, String name) {
        listener.missing(pack.getID(), kind, name);
    }

    public static void setListener(Listener listener) {
        PackIssues.listener = listener;
    }

    public interface Listener {
        void missing(String pack, String kind, String name);
    }
}
