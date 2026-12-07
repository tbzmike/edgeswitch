package fr.neamar.kiss.freeform;

public final class MiniatureVisibilityPolicyTest {
    public static void main(String[] args) {
        for (int mask = 0; mask < 16; mask++) {
            boolean live = (mask & 1) != 0, explicit = (mask & 2) != 0,
                    global = (mask & 4) != 0, legacy = (mask & 8) != 0;
            boolean hidden = MiniatureVisibilityPolicy.invisible(live,explicit,global,legacy);
            if (hidden != (live ? explicit : (global || legacy)))
                throw new AssertionError("Unexpected miniature visibility for " + mask);
        }
        System.out.println("PASS: 16 live miniature and legacy visibility combinations");
    }
}
