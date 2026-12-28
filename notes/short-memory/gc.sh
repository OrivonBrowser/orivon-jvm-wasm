node --trace-gc $NF gc.mjs "$@" 2>&1 | awk '/begin/{on=1;next} /at-end/{on=0;next} on&&/ms:/{sub(/^.*ms: /,"");print "      " substr($0,1,230)} /young/{print}'
