package za.co.edgeswitch.sidebar;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.List;

public final class ReleaseLogTest {
    private static void expect(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    public static void main(String[] args)throws Exception{
        expect(!ReleaseLog.shouldShow(100,100,196,0),"fresh install must retain onboarding");
        expect(ReleaseLog.shouldShow(100,200,196,0),"first actual update announces");
        expect(ReleaseLog.shouldShow(100,200,196,195),"next installed version announces");
        expect(!ReleaseLog.shouldShow(100,200,196,196),"same version does not repeat");
        expect(!ReleaseLog.shouldShow(100,200,195,196),"downgrade is not a new version");
        expect(!ReleaseLog.shouldShow(0,200,196,0),"unknown first install not guessed");
        List<ReleaseLog.Entry> publicNotes=ReleaseLog.parse("# archive\n## v1.0.9 (date)\n## What's new\nNew9\n# Details\nMore9\n## v1.0.11 (date)\nNew11\n",true);
        List<ReleaseLog.Entry> sourceNotes=ReleaseLog.parse("## 1.0.9\nAdded source9\n# Publishing\nDon't display this\n## 0.1.3 (private test)\nOther\n",false);
        List<ReleaseLog.Entry> merged=ReleaseLog.merge(publicNotes,sourceNotes);
        expect(merged.size()==3,"merge without duplicate version cards");
        expect(merged.get(0).version.equals("1.0.11"),"numeric descending sort");
        expect(merged.get(1).body.contains("New9")&&merged.get(1).body.contains("More9")
                &&merged.get(1).body.contains("Added source9"),"preserve published headings and additional source changes");
        expect(!merged.get(1).body.contains("Don't display this"),"exclude publisher instructions");
        if(args.length==2){
            List<ReleaseLog.Entry> published=ReleaseLog.parse(new String(Files.readAllBytes(Paths.get(args[0])),StandardCharsets.UTF_8),true);
            List<ReleaseLog.Entry> source=ReleaseLog.parse(new String(Files.readAllBytes(Paths.get(args[1])),StandardCharsets.UTF_8),false);
            expect(published.size()>=145,"all archived public releases present: "+published.size());
            List<ReleaseLog.Entry> all=ReleaseLog.merge(published,source);
            expect(all.get(0).version.equals(source.get(0).version),"latest source release first");
            expect(all.stream().anyMatch(entry->entry.version.equals("1.0.75")&&entry.body.contains("Corrected installed/running")),
                    "published historical engine fix is searchable");
            expect(all.stream().anyMatch(entry->entry.version.equals("0.1.5")),"earliest documented public release retained");
        }
        System.out.println("Release log merges documented versions numerically; update notice is upgrade-only and once per new version.");
    }
}
