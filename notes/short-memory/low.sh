#!/bin/bash
# low.sh <cpu percent of one core x cores> <data limit GB|-> cmd: 3.5 GB memory with swap, a cpu quota, a limit on what the process commits
echo $$ > /sys/fs/cgroup/memory/rw/tasks; echo $(( $1 * 1000 )) > /sys/fs/cgroup/cpu/rw/cpu.cfs_quota_us; echo 100000 > /sys/fs/cgroup/cpu/rw/cpu.cfs_period_us; echo $$ > /sys/fs/cgroup/cpu/rw/tasks
[ $2 = - ] || ulimit -d $(( $2 * 1048576 )); shift 2; exec "$@"
