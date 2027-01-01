#!/usr/bin/env python3
"""ABBA pair comparison. Keep scenario medians equally weighted, never pool unequal frame tails."""
from pathlib import Path
import json,statistics,sys
root=Path(sys.argv[1]);pairs={}
for order in ('AB','BA'):
    text=(root/order/'profile-comparison.txt').read_text()
    assert 'PROFILE_PASS:' in text
    assert text.count('PROFILE_NATIVE_ROWS ')==2, f'{order}: unavailable native presentation source'
    rows=[json.loads(l.split('PROFILE_COMPARISON ',1)[1]) for l in text.splitlines() if l.startswith('PROFILE_COMPARISON ')]
    pairs[order]={(r['mode'],r['style'],r['direction'],r['stage']):r for r in rows}
assert pairs['AB'].keys()==pairs['BA'].keys()
metrics=('elapsed_p50_ms','callback_gap_p50_ms','callback_gap_p95_ms','draw_gap_p95_ms','native_present_gap_p50_ms','native_present_gap_p95_ms','fixed_window_present_p95_ms','fixed_window_callback_p95_ms','fixed_window_draw_p95_ms','input_duration_p50_ms')
allrows=[]
for key in sorted(pairs['AB']):
    row=dict(zip(('mode','style','direction','stage'),key));result={}
    for metric in metrics:
        vals=[(pairs[order][key]['baseline'].get(metric),pairs[order][key]['candidate'].get(metric)) for order in ('AB','BA')]
        deltas=[round(c-b,2) if b is not None and c is not None else None for b,c in vals]
        result[metric]={'pairs_baseline_candidate':vals,'pair_delta_ms':deltas,'balanced_delta_ms':round(statistics.median(deltas),2) if all(d is not None for d in deltas) else None,'same_direction':all(d is not None and d<0 for d in deltas) or all(d is not None and d>0 for d in deltas)}
    row['metrics']=result;allrows.append(row)
    print('PROFILE_BALANCED '+json.dumps(row,sort_keys=True))
for stage_set in [('open',),('scroll_down','scroll_up'),('launch',),('tab_swipe_to_recent',),('simple_search','simple_clear')]:
    subset=[r for r in allrows if r['stage'] in stage_set];out={'stages':stage_set,'count':len(subset),'metrics':{}}
    for metric in metrics:
        d=[r['metrics'][metric]['balanced_delta_ms'] for r in subset];d=[x for x in d if x is not None]
        out['metrics'][metric]={'paired_scenarios':len(d),'median_of_paired_delta_ms':round(statistics.median(d),2) if d else None,'improved':sum(x<0 for x in d),'regressed':sum(x>0 for x in d),'consistent_improved':sum(all(x is not None and x<0 for x in r['metrics'][metric]['pair_delta_ms']) for r in subset),'consistent_regressed':sum(all(x is not None and x>0 for x in r['metrics'][metric]['pair_delta_ms']) for r in subset)}
    print('PROFILE_BALANCED_AGGREGATE '+json.dumps(out,sort_keys=True))
print('PROFILE_BALANCED_PASS: both AB and BA complete with real compositor capture; paired deltas are diagnostic and do not imply physical-device smoothness.')
