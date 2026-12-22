"""Summarize JFR samples without treating sample counts as exact CPU time."""
import collections
import json
import subprocess
import sys

def summarize(path):
    raw = subprocess.check_output(["jfr", "print", "--json", "--events",
        "jdk.ExecutionSample,jdk.ObjectAllocationSample,jdk.GarbageCollection,jdk.GCPhasePause,jdk.JavaMonitorEnter,jdk.ThreadPark", path])
    events = json.loads(raw)["recording"]["events"]
    execution, real_scale, allocation, event_counts = (collections.Counter() for _ in range(4))
    gc, pause = [], []
    for event in events:
        kind, values = event["type"], event["values"]
        event_counts[kind] += 1
        frames = (values.get("stackTrace") or {}).get("frames") or []
        names = []
        for frame in frames:
            method = frame.get("method") or {}
            owner = (method.get("type") or {}).get("name", "").replace("/", ".")
            names.append(owner + "." + method.get("name", ""))
        if kind == "jdk.ExecutionSample":
            if names:
                execution[names[0]] += 1
                real = next((name for name in names if name.startswith("org.realscale.")), None)
                if real:
                    real_scale[real] += 1
        elif kind == "jdk.ObjectAllocationSample":
            owner = (values.get("objectClass") or {}).get("name", "unknown")
            allocation[owner] += values.get("weight") or 0
        elif kind == "jdk.GarbageCollection":
            gc.append(values.get("duration"))
        elif kind == "jdk.GCPhasePause":
            pause.append(values.get("duration"))
    return {"event_counts":dict(event_counts),
            "sampled_cpu_leaf_top30":execution.most_common(30),
            "first_realscale_frame_top30":real_scale.most_common(30),
            "sampled_allocation_weight_top30":allocation.most_common(30),
            "gc_durations":gc, "gc_pause_durations":pause,
            "note":"JFR sample counts/weights are estimates, not exact CPU time or allocation totals."}

if __name__ == "__main__":
    print(json.dumps(summarize(sys.argv[1]), indent=2))
