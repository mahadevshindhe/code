#!/usr/bin/env bash
# Collects a first-response JVM diagnostic bundle from one running JVM.
# Run as the same OS user as the JVM (attach API rule). Needs the JDK's jcmd/jstat on PATH.
#
# Usage: diagnostic-bundle.sh <pid> [out-dir] [--heap]
#   --heap  also writes a heap dump: it pauses the app and may contain secrets/PII.
set -u
pid=${1:?usage: diagnostic-bundle.sh <pid> [out-dir] [--heap]}
out=${2:-jvm-diag-$pid-$(date +%Y%m%d-%H%M%S)}
[ "$out" = "--heap" ] && out=jvm-diag-$pid-$(date +%Y%m%d-%H%M%S)
mkdir -p "$out"
# The JVM writes files relative to ITS working dir, so hand it an absolute path (pwd -W: Windows form in Git Bash).
abs=$(cd "$out" && (pwd -W 2>/dev/null || pwd))

run() {
  local name=$1; shift
  echo "-> $name"
  "$@" > "$out/$name.txt" 2>&1 || echo "   failed (see $out/$name.txt)"
}

run vm-version        jcmd "$pid" VM.version
run vm-uptime         jcmd "$pid" VM.uptime
run vm-command-line   jcmd "$pid" VM.command_line
run vm-flags          jcmd "$pid" VM.flags
run system-properties jcmd "$pid" VM.system_properties
run heap-info         jcmd "$pid" GC.heap_info
run class-histogram   jcmd "$pid" GC.class_histogram
run metaspace         jcmd "$pid" VM.metaspace
run native-memory     jcmd "$pid" VM.native_memory summary   # fails unless started with -XX:NativeMemoryTracking
run gcutil            jstat -gcutil -t "$pid" 1s 10

# Several dumps a few seconds apart: one dump is a photo, three are a movie.
for i in 1 2 3; do
  run "thread-dump-$i" jcmd "$pid" Thread.print -l
  [ "$i" -lt 3 ] && sleep 5
done
run thread-dump-virtual jcmd "$pid" Thread.dump_to_file -overwrite -format=json "$abs/threads-all.json"

run jfr-start jcmd "$pid" JFR.start name=diag duration=60s settings=profile filename="$abs/recording.jfr"
if [ "${3:-${2:-}}" = "--heap" ]; then
  run heap-dump jcmd "$pid" GC.heap_dump "$abs/heap.hprof"
fi

echo "Done: $out  (recording.jfr appears there in ~60s)"
