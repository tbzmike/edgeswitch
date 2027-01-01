#!/usr/bin/env python3
"""Use real SurfaceFlinger FrameTimeline records; app draw and VSYNC data are labelled separately."""
import csv, json, math, re, subprocess, sys, statistics
from collections import defaultdict
from pathlib import Path
base=Path(sys.argv[1]); processor=sys.argv[2] if len(sys.argv)>2 else ''
versions=("baseline","candidate")
phases={}
native={}
def load_phases(v):
    s=(base/f"profile-{v}.txt").read_text()
    p=[json.loads(line.split("PROFILE_PHASE ",1)[1]) for line in s.splitlines() if "PROFILE_PHASE {" in line]
    assert all(x["end_ns"]>x["begin_ns"] for x in p),"Invalid marker interval"
    # Actual opening animation, both real scroll directions, and user-visible
    # launch in each mode; tab transitions are supported by Full/Compact only.
    for mode in range(3):
        for style,direction in [(0,2),(0,4),(4,0)]:
            q=[x for x in p if (x["mode"],x["style"],x["direction"],x["stage"])==(mode,style,direction,"open")]
            assert len(q)==3,(v,mode,style,direction,"open count",len(q))
            assert all(x["rows"]>=100 and x["width"]>0 and x["height"]>0 and x["entrance_seen"]
                and x["entrance_completed"] and x["callback_frames"]>=2 for x in q),q
            for stage in ("scroll_down","scroll_up"):
                q=[x for x in p if (x["mode"],x["style"],x["direction"],x["stage"])==(mode,style,direction,stage)]
                assert len(q)==int(p[0].get("repeats",1)),(v,mode,style,direction,stage,len(q))
        q=[x for x in p if x["mode"]==mode and x["stage"]=="launch"]
        assert len(q)==int(p[0].get("repeats",1)),(v,mode,"launch",len(q))
        stages=("tab_swipe_to_recent",) if mode!=2 else ("simple_search","simple_clear")
        for stage in stages:
            assert any(x["mode"]==mode and x["stage"]==stage for x in p),(v,mode,stage)
    return p
def query_native(v):
    path=base/f"profile-{v}.pftrace"
    if not processor or not path.exists() or path.stat().st_size<128:
        print(f"PROFILE_PRESENT_UNAVAILABLE {v}: no usable native capture/trace processor")
        return []
    query=base/f"profile-{v}-query.sql"
    query.write_text("""SELECT ts,dur,COALESCE(layer_name,'') AS layer_name,
                COALESCE(jank_type,'') AS jank_type,
                COALESCE(present_type,'') AS present_type
        FROM actual_frame_timeline_slice
        WHERE dur>0 AND (layer_name LIKE '%EdgeSwitch panel%' OR layer_name LIKE '%FixtureActivity%')
        ORDER BY ts;""")
    # The official shell prints query CSV with -q <file>. Different builds
    # advertise --csv or the normal CSV format by default. Parse only the
    # exact observed header; do not quietly treat missing schema as no jank.
    try:
        help_text=subprocess.run([processor,"--help"],text=True,stdout=subprocess.PIPE,stderr=subprocess.STDOUT,timeout=90).stdout
        flags=["--csv"] if "--csv" in help_text else []
        r=subprocess.run([processor,*flags,"-q",str(query),str(path)],text=True,stdout=subprocess.PIPE,stderr=subprocess.PIPE,timeout=120)
        (base/f"profile-{v}-trace-stdout.txt").write_text(r.stdout)
        (base/f"profile-{v}-trace-stderr.txt").write_text(r.stderr)
        if r.returncode:
            raise RuntimeError(r.stderr[-800:])
        rows=list(csv.reader(r.stdout.splitlines()))
        header=next(i for i,x in enumerate(rows) if [c.strip() for c in x]==["ts","dur","layer_name","jank_type","present_type"])
        out=[]
        for row in rows[header+1:]:
            if len(row)!=5:continue
            ts,dur,layer,jank,present=row
            if re.fullmatch(r"\d+",ts) and re.fullmatch(r"\d+",dur):
                out.append((int(ts),int(dur),layer,jank,present))
        if not out:print(f"PROFILE_PRESENT_UNAVAILABLE {v}: native trace contained no panel/fixture timeline rows")
        else:print(f"PROFILE_NATIVE_ROWS {v} count={len(out)} layers={','.join(sorted({x[2] for x in out}))}")
        return out
    except Exception as e:
        print(f"PROFILE_PRESENT_UNAVAILABLE {v}: {type(e).__name__}: {str(e)[:300]}")
        return []
def percentile(values,p):
    values=sorted(values)
    return values[max(0,math.ceil(p*len(values))-1)] if values else None
def rounded(x):
    return None if x is None else round(x,2)
def actual_for_phase(phase,rows,fixed=False):
    start,end=phase["begin_ns"],phase.get("fixed_end_ns",phase["end_ns"]) if fixed else phase["end_ns"]
    # Filter actual SurfaceFrames to app overlay layer. Fixture destination
    # presentation during launch is measured separately from EdgeSwitch UI.
    target="FixtureActivity" if phase["stage"]=="launch" else "EdgeSwitch panel"
    # Include frames whose actual end/presentation occurs during action but
    # began in preceding tick; do not include frames after action ended.
    matches=[r for r in rows if target in r[2] and start<=r[0]+r[1]<=end]
    good=[r for r in matches if "drop" not in r[4].lower()]
    drops=len(matches)-len(good)
    stamps=sorted({r[0]+r[1] for r in good})
    gaps=[(b-a)/1e6 for a,b in zip(stamps,stamps[1:]) if b>a]
    # Surface FrameTimeline jank_type is explicit native attribution, not
    # the percentage of Choreographer callbacks exceeding a guessed budget.
    jank=sum(1 for r in good if r[3].lower().strip() not in ("","none","unknown"))
    unknown=sum(1 for r in good if r[3].lower().strip() in ("","unknown"))
    return {"surface":target,"native_rows":len(matches),"presented_frames":len(stamps),
            "dropped_rows":drops,"jank_rows":jank,"unknown_jank_rows":unknown,
            "presentation_gap_p50_ms":rounded(percentile(gaps,.5)),
            "presentation_gap_p95_ms":rounded(percentile(gaps,.95))}
def med(xs):
    xs=[x for x in xs if x is not None]
    return rounded(statistics.median(xs)) if xs else None
for v in versions:
    phases[v]=load_phases(v); native[v]=query_native(v)
    for p in phases[v]:
        d=actual_for_phase(p,native[v])
        p["native"]=d
        if "fixed_end_ns" in p:
            p["fixed_native"]=actual_for_phase(p,native[v],True)
        print("PROFILE_PRESENT "+json.dumps({"version":v,"mode":p["mode"],"style":p["style"],"direction":p["direction"],"trial":p["trial"],"stage":p["stage"],**d},sort_keys=True))
    (base/f"profile-{v}-metrics.json").write_text(json.dumps(phases[v],indent=2))
def grouping(ps):
    out=defaultdict(list)
    for x in ps:out[(x["mode"],x["style"],x["direction"],x["stage"])].append(x)
    return out
g={v:grouping(phases[v]) for v in versions}
assert set(g["baseline"])==set(g["candidate"])
for k in sorted(g["baseline"]):
    result={}
    for v in versions:
        p=g[v][k]
        sample=p[0]
        result[v]={"trials":len(p),"hardware":sample.get("hardware"),"window_px":[sample.get("width"),sample.get("height")],
           "elapsed_p50_ms":med([x.get("elapsed_ms") for x in p]),
           "callback_gap_p50_ms":med([x["callback"].get("p50_ms") for x in p]),
           "callback_gap_p95_ms":med([x["callback"].get("p95_ms") for x in p]),
           "callback_over_budget":sum(x["callback"].get("over_1_5_refresh",0) for x in p),
           "callback_intervals":sum(x["callback"].get("samples",0) for x in p),
           "draw_gap_p95_ms":med([x["draw"].get("p95_ms") for x in p]),
           "draw_frames":sum(x.get("draw_frames",0) for x in p),
           "native_presented_frames":sum(x["native"]["presented_frames"] for x in p),
           "native_jank_rows":sum(x["native"]["jank_rows"] for x in p),
           "native_dropped_rows":sum(x["native"]["dropped_rows"] for x in p),
           "native_present_gap_p50_ms":med([x["native"]["presentation_gap_p50_ms"] for x in p]),
           "native_present_gap_p95_ms":med([x["native"]["presentation_gap_p95_ms"] for x in p]),
           "fixed_window_present_p95_ms":med([x.get("fixed_native",{}).get("presentation_gap_p95_ms") for x in p]),
           "fixed_window_callback_p95_ms":med([x.get("fixed_callback",{}).get("p95_ms") for x in p]),
           "fixed_window_draw_p95_ms":med([x.get("fixed_draw",{}).get("p95_ms") for x in p]),
           "input_duration_p50_ms":med([(x["input_end_ns"]-x["begin_ns"])/1e6 for x in p if x.get("input_end_ns")])}
    print("PROFILE_COMPARISON "+json.dumps({"mode":k[0],"style":k[1],"direction":k[2],"stage":k[3],**result},sort_keys=True))
print("PROFILE_PASS: identical complete real-input scenario coverage on both versions; actual compositor availability is explicitly reported. Timing comparisons are observations, not a physical-device jank or battery guarantee.")
