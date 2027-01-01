package za.co.edgeswitch.sidebar;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/** Exact release identity, range and corruption handling. */
public final class UpdateTransferPolicyTest {
    public static void main(String[] args)throws Exception{
        String hash="1237eb9433c317f4b6fd0f1f9d32c9f4fc370ea7ff61e68291d19173bcb94727";
        check(UpdateTransferPolicy.sha("sha256:"+hash).equals(hash));
        check(UpdateTransferPolicy.sha("sha256:bad").isEmpty());
        check(UpdateTransferPolicy.exactAsset("v1.0.77","EdgeSwitch-1.0.77.apk"));
        check(!UpdateTransferPolicy.exactAsset("v1.0.77","EdgeSwitch-Compatibility-1.0.77.apk"));
        check(!UpdateTransferPolicy.exactAsset("v1.0.77","EdgeSwitch-1.0.77-debug.apk"));
        check(UpdateTransferPolicy.validSize(88479373));
        check(!UpdateTransferPolicy.validSize(0));
        check(!UpdateTransferPolicy.validSize(600L*1024*1024));
        check(UpdateTransferPolicy.trustedHost("release-assets.githubusercontent.com"));
        check(!UpdateTransferPolicy.trustedHost("github.com.bad.example"));
        check(!UpdateTransferPolicy.trustedHost("totally-unrelated.githubusercontent.com"));
        check(UpdateTransferPolicy.validRange("bytes 200-999/1000",200,1000,800));
        check(!UpdateTransferPolicy.validRange("bytes 0-999/1000",200,1000,1000));
        check(!UpdateTransferPolicy.validRange("bytes 200-999/2000",200,1000,800));
        check(!UpdateTransferPolicy.validRange("bytes 200-997/1000",200,1000,798));
        check(!UpdateTransferPolicy.validRange("bytes 200-999/1000",200,1000,799));
        check(UpdateTransferPolicy.checksumFrom(hash+"  EdgeSwitch-1.0.77.apk\n","EdgeSwitch-1.0.77.apk").equals(hash));
        rejects("not a checksum  EdgeSwitch-1.0.77.apk");
        rejects(hash+"  EdgeSwitch-Compatibility-1.0.77.apk");
        rejects(hash+"  EdgeSwitch-1.0.77.apk\n"+hash.replace('1','2')+"  EdgeSwitch-1.0.77.apk");
        File file=File.createTempFile("update-transfer",".apk");
        try{
            Files.write(file.toPath(),"abc".getBytes(StandardCharsets.UTF_8));
            check(UpdateTransferPolicy.digest(file).equals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"));
            Files.write(file.toPath(),"abd".getBytes(StandardCharsets.UTF_8));
            check(!UpdateTransferPolicy.digest(file).equals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"));
        }finally{file.delete();}
        System.out.println("PASS: exact official update identity, safe HTTPS redirect hosts, strict partial ranges, checksum parsing and corrupt bytes rejected.");
    }
    private static void check(boolean ok){if(!ok)throw new AssertionError();}
    private static void rejects(String s)throws Exception{
        try{UpdateTransferPolicy.checksumFrom(s,"EdgeSwitch-1.0.77.apk");throw new AssertionError("Accepted incorrect digest");}
        catch(IOException expected){}
    }
}
