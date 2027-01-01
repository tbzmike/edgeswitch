package za.co.edgeswitch.sidebar;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Map;

public final class SettingsDexXmlTest {
    public static void main(String[] args){
        Map<String,Integer> found=SettingsDexXml.find(Arrays.asList(args[0]),new HashSet<>(Arrays.asList(
                "fixture.Fixture","fixture.Fixture$Ambiguous","fixture.Fixture$WrongSignature",
                "fixture.Fixture$High16","fixture.Fixture$Negative")),()->{});
        require(found.size()==2,"Only unambiguous positive, correct signature result: "+found);
        require(found.get("fixture.Fixture")==0x7f180123,"Full resource identifier");
        require(found.get("fixture.Fixture$High16")==0x7f180000,"const/high16 identifier");
        try{
            SettingsDexXml.find(Arrays.asList(args[0]),new HashSet<>(Arrays.asList("fixture.Fixture")),
                    ()->{throw new IllegalStateException("cancel");});
            throw new AssertionError("Cancellation not propagated");
        }catch(IllegalStateException expected){require("cancel".equals(expected.getMessage()),"Wrong cancellation");}
        System.out.println("Settings DEX static metadata: positive IDs only, ambiguous/wrong-signature/negative excluded; cancellation propagated.");
    }
    private static void require(boolean success,String detail){if(!success)throw new AssertionError(detail);}
}
