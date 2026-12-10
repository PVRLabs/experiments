package pvrlabs.experiments.oauth2;

/** Runs the same application with a pass-through filter for the footprint baseline. */
public final class FootprintLauncher {
    public static void main(String[] args) throws Exception {
        switch (args[0]) {
            case "baseline" -> ResourceApplication.run((ctx, chain) -> chain.proceed());
            case "jwt" -> ResourceApplication.main(args);
            default -> throw new IllegalArgumentException("Expected baseline or jwt");
        }
    }
}
