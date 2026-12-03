package fr.neamar.kiss.freeform;

import java.io.File;
import java.io.IOException;

/** Host-side test: denied operations never invoke su. No root required. */
public final class EdgeWindowRootTest {
    public static void main(String[] args) throws Exception {
        EdgeWindowRoot.revoke();
        if (EdgeWindowRoot.authorized()) throw new AssertionError("Initial authorization");
        if (!EdgeWindowRoot.read(new File("."), "exit 1").isEmpty())
            throw new AssertionError("Unauthorized read");
        try {
            EdgeWindowRoot.open("exit 1");
            throw new AssertionError("Unauthorized pipe");
        } catch (IOException expected) {}
        EdgeWindowRoot.authorize();
        if (!EdgeWindowRoot.authorized()) throw new AssertionError("Consent not recorded");
        EdgeWindowRoot.revoke();
        if (EdgeWindowRoot.authorized()) throw new AssertionError("Consent not revoked");
        System.out.println("EdgeWindowRoot consent and rejection PASS");
    }
}
