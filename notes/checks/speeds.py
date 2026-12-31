"""speeds.py <log of speeds.sh>...: each number once, `where program | what: the least, the median, the most, how many times`."""
import re
import statistics
import sys

seen = {}
for path in sys.argv[1:]:
    for line in open(path, errors='replace'):
        found = re.match(r'@ (\S+ \S+) \| (?:# )?(.*?):? +([\d.]+) (ms|us)( each)?\b', line)
        if found:
            seen.setdefault((found[1], found[2]), []).append((float(found[3]), found[4]))
for (program, what), times in seen.items():
    values = [value for value, _ in times]
    print(f'{program} | {what}: {min(values):g} / {statistics.median(values):g} / {max(values):g} {times[0][1]} ({len(values)})')
